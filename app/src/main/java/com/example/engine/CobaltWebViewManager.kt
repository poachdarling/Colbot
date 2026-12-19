package com.example.engine

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.os.Parcel
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.ScriptHandler
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewRenderProcess
import androidx.webkit.WebViewRenderProcessClient
import com.example.data.model.BrowserProfile
import com.example.data.model.ExtensionEntity
import com.example.data.model.ProxyConfigEntity
import com.example.data.model.UserAgentPresets
import com.example.data.repository.BrowserRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

interface WebViewCallbacks {
    fun onTabUpdated(tabId: String, updater: (BrowserTab) -> BrowserTab)
    fun onRendererProcessGone(tabId: String, didCrash: Boolean)
    fun onOpenNewTab(url: String, profileId: Long, inBackground: Boolean = false): String
    fun onCloseTabRequested(tabId: String)
    fun onHistoryVisit(profileId: Long, title: String, url: String)
    fun onConsoleLog(tabId: String, entry: ConsoleEntry)
    fun onNetworkLog(tabId: String, entry: NetworkRequestLog)
    fun onDialogRequest(request: WebDialogRequest)
    fun onFileChooserRequested(callback: ValueCallback<Array<Uri>>, acceptTypes: Array<String>, multiple: Boolean)
    fun onEnterFullscreen(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onExitFullscreen()
    fun onDownloadRequested(
        profileId: Long,
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?
    )
    fun getProfile(profileId: Long): BrowserProfile?
    fun getActiveProxyForProfile(profileId: Long): ProxyConfigEntity?
    fun getExtensions(): List<ExtensionEntity>
    fun isStrictAdBlock(): Boolean
    fun isUltraLowRamMode(): Boolean
    fun isBlockImagesGlobal(): Boolean
    fun isWebNotificationsEnabled(): Boolean
    fun onWebNotificationRequested(title: String, body: String, url: String)
}

class CobaltWebViewManager(
    private val context: Context,
    private val repository: BrowserRepository,
    private val cookieSessionManager: CookieSessionManager,
    private val callbacks: WebViewCallbacks
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val webViews = ConcurrentHashMap<String, WebView>()
    private val contextWrappers = ConcurrentHashMap<String, MutableContextWrapper>()
    private val documentStartHandlers = ConcurrentHashMap<String, MutableList<ScriptHandler>>()
    private val savedTabBundles = ConcurrentHashMap<String, Bundle>()
    private val cleanModeTabs = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var activeActivityContext: Context? = null

    private val stateDir: File by lazy {
        File(context.applicationContext.filesDir, "cobalt_tab_states").apply { mkdirs() }
    }

    fun attachActivityContext(activityContext: Context) {
        activeActivityContext = activityContext
        contextWrappers.values.forEach { wrapper ->
            wrapper.baseContext = activityContext
        }
    }

    fun detachHostViews() {
        activeActivityContext = null
        val appCtx = context.applicationContext
        contextWrappers.values.forEach { wrapper ->
            wrapper.baseContext = appCtx
        }
        webViews.values.forEach { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
        }
    }

    fun liveWebViewCount(): Int = webViews.size

    fun isTabLive(tabId: String): Boolean = webViews.containsKey(tabId)

    fun isWebViewInstanceAlive(view: View): Boolean = webViews.values.any { it === view }

    fun getOrCreateWebView(tab: BrowserTab): WebView {
        webViews[tab.id]?.let { existing ->
            activeActivityContext?.let { act ->
                contextWrappers[tab.id]?.baseContext = act
            }
            return existing
        }

        val base = activeActivityContext ?: context.applicationContext
        val wrapper = MutableContextWrapper(base)
        contextWrappers[tab.id] = wrapper
        val webView = WebView(wrapper).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val profile = callbacks.getProfile(tab.profileId)
        configureWebView(webView, tab, profile)
        webViews[tab.id] = webView

        val restoredBundle = savedTabBundles.remove(tab.id) ?: loadBundleFromDisk(tab.id)
        val isStartPage = tab.url == "cobalt://home" || tab.url == "about:blank"
        val restored = !isStartPage && restoredBundle != null && runCatching { webView.restoreState(restoredBundle) != null }.getOrDefault(false)
        if (!restored && tab.url.isNotBlank() && !isStartPage) {
            loadUrlWithHeaders(webView, tab.url, profile)
        }
        if (tab.isHibernated) {
            scope.launch {
                callbacks.onTabUpdated(tab.id) { it.copy(isHibernated = false) }
            }
        }
        return webView
    }

    fun getWebView(tabId: String): WebView? = webViews[tabId]

    fun loadUrl(tabId: String, url: String) {
        if (url == "cobalt://home" || url == "about:blank") return
        val wv = webViews[tabId] ?: return
        val tabProfile = callbacks.getProfile(
            (wv.tag as? Long) ?: 1L
        )
        loadUrlWithHeaders(wv, url, tabProfile)
    }

    private fun loadUrlWithHeaders(webView: WebView, url: String, profile: BrowserProfile?) {
        val headers = buildExtraHeaders(profile)
        if (headers.isEmpty()) {
            webView.loadUrl(url)
        } else {
            webView.loadUrl(url, headers)
        }
    }

    private fun buildExtraHeaders(profile: BrowserProfile?): Map<String, String> {
        if (profile == null) return emptyMap()
        val map = mutableMapOf<String, String>()
        if (profile.doNotTrack) {
            map["DNT"] = "1"
            map["Sec-GPC"] = "1"
        }
        if (profile.spoofLanguage.isNotBlank()) {
            map["Accept-Language"] = profile.spoofLanguage
        }
        runCatching {
            val obj = JSONObject(profile.customHeadersJson)
            obj.keys().forEach { k ->
                val v = obj.optString(k)
                if (k.isNotBlank() && v.isNotBlank()) {
                    map[k] = v
                }
            }
        }
        return map
    }

    fun applyProfileSettingsToTab(tab: BrowserTab, profile: BrowserProfile?) {
        val webView = webViews[tab.id] ?: return
        val isCleanMode = tab.safeMode || tab.compatibilityMode
        if (isCleanMode) {
            cleanModeTabs.add(tab.id)
            documentStartHandlers.remove(tab.id)?.forEach { runCatching { it.remove() } }
            runCatching { webView.removeJavascriptInterface("__CobaltNative") }
        } else {
            cleanModeTabs.remove(tab.id)
            attachGmBridge(webView, tab)
            installDocumentStartScripts(webView, tab, profile)
        }
        applySettingsOnly(webView, tab, profile)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(webView: WebView, tab: BrowserTab, profile: BrowserProfile?) {
        webView.tag = profile?.id ?: tab.profileId

        // True multi-profile Chromium engine binding
        if (profile != null && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            runCatching {
                WebViewCompat.setProfile(webView, profile.profileKey)
            }
        }

        val isCleanMode = tab.safeMode || tab.compatibilityMode
        if (isCleanMode) {
            cleanModeTabs.add(tab.id)
        } else {
            cleanModeTabs.remove(tab.id)
        }

        applySettingsOnly(webView, tab, profile)
        if (!isCleanMode) {
            attachGmBridge(webView, tab)
            installDocumentStartScripts(webView, tab, profile)
        }

        // Keep GPU acceleration active in compatibilityMode so interactive challenge canvases/WebGL work cleanly.
        if (tab.useSoftwareRendering || tab.safeMode) {
            webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        } else {
            webView.setLayerType(View.LAYER_TYPE_NONE, null)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE)) {
            runCatching {
                WebViewCompat.setWebViewRenderProcessClient(webView, object : WebViewRenderProcessClient() {
                    override fun onRenderProcessUnresponsive(view: WebView, renderer: WebViewRenderProcess?) {
                        callbacks.onTabUpdated(tab.id) { it.copy(isLoading = false) }
                    }

                    override fun onRenderProcessResponsive(view: WebView, renderer: WebViewRenderProcess?) {}
                })
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            callbacks.onDownloadRequested(tab.profileId, url, userAgent, contentDisposition, mimeType)
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString() ?: return null
                val currentProfile = callbacks.getProfile(tab.profileId)
                val shouldBlock = !cleanModeTabs.contains(tab.id) &&
                    !isVerificationUrl(reqUrl) &&
                    isBlockedByExtensionsOrShield(
                        reqUrl = reqUrl,
                        profile = currentProfile,
                        isMainFrame = request.isForMainFrame
                    )
                val isHttpSub = reqUrl.startsWith("http", ignoreCase = true)
                if (shouldBlock || request.isForMainFrame || isHttpSub) {
                    val logEntry = NetworkRequestLog(
                        method = request.method ?: "GET",
                        url = reqUrl,
                        isMainFrame = request.isForMainFrame,
                        wasBlocked = shouldBlock,
                        headersSummary = if (request.isForMainFrame || shouldBlock) {
                            request.requestHeaders?.entries
                                ?.take(6)
                                ?.joinToString("; ") { "${it.key}: ${it.value}" }
                                ?.take(240)
                                .orEmpty()
                        } else {
                            ""
                        }
                    )
                    scope.launch {
                        callbacks.onNetworkLog(tab.id, logEntry)
                        if (shouldBlock) {
                            callbacks.onTabUpdated(tab.id) { it.copy(blockedCount = it.blockedCount + 1) }
                        }
                    }
                }
                if (shouldBlock) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase().orEmpty()
                if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data" || scheme == "javascript") {
                    return false
                }
                return runCatching {
                    val intent = if (scheme == "intent") {
                        Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                    } else {
                        Intent(Intent.ACTION_VIEW, uri)
                    }
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    true
                }.getOrDefault(true)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val safeUrl = url.orEmpty()
                callbacks.onTabUpdated(tab.id) {
                    it.copy(
                        url = safeUrl,
                        isLoading = true,
                        progress = 10,
                        blockedCount = 0,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false,
                        sslInfo = extractSslInfo(safeUrl, view?.certificate)
                    )
                }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                val currentUrl = url ?: return
                if (!cleanModeTabs.contains(tab.id)) {
                    view?.let { injectScriptsForStage(it, tab.profileId, currentUrl, "document-end") }
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val safeUrl = url.orEmpty()
                val title = view?.title?.takeIf { it.isNotBlank() } ?: safeUrl
                callbacks.onTabUpdated(tab.id) {
                    it.copy(
                        url = safeUrl,
                        title = title,
                        isLoading = false,
                        progress = 100,
                        rendererCrashCount = 0,
                        rendererError = null,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false,
                        sslInfo = extractSslInfo(safeUrl, view?.certificate)
                    )
                }
                if (view != null && safeUrl.startsWith("http")) {
                    runCatching {
                        val snapshot = Bundle()
                        if (view.saveState(snapshot) != null && bundleByteSize(snapshot) <= 420_000) {
                            savedTabBundles[tab.id] = snapshot
                        }
                    }
                }
                val prof = callbacks.getProfile(tab.profileId)
                if (prof != null && !prof.isIncognito && safeUrl.startsWith("http")) {
                    callbacks.onHistoryVisit(tab.profileId, title, safeUrl)
                }
                if (!cleanModeTabs.contains(tab.id)) {
                    view?.let { injectScriptsForStage(it, tab.profileId, safeUrl, "document-idle") }
                }
            }

            override fun onReceivedHttpAuthRequest(
                view: WebView?,
                handler: HttpAuthHandler?,
                host: String?,
                realm: String?
            ) {
                if (handler == null) return
                val proxy = callbacks.getActiveProxyForProfile(tab.profileId)
                if (proxy != null && proxy.username.isNotBlank() &&
                    (host.orEmpty().contains(proxy.host, ignoreCase = true) || realm.orEmpty().contains("proxy", ignoreCase = true))
                ) {
                    handler.proceed(proxy.username, proxy.password)
                    return
                }
                callbacks.onDialogRequest(
                    WebDialogRequest.HttpAuth(
                        tabId = tab.id,
                        host = host.orEmpty(),
                        realm = realm.orEmpty(),
                        handler = handler
                    )
                )
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                documentStartHandlers.remove(tab.id)?.forEach { runCatching { it.remove() } }
                val cached = webViews.remove(tab.id)
                val target = view ?: cached
                if (target != null) {
                    runCatching {
                        (target.parent as? ViewGroup)?.removeView(target)
                        target.destroy()
                    }
                }
                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    detail?.didCrash() == true
                } else {
                    true
                }
                callbacks.onRendererProcessGone(tab.id, didCrash)
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                callbacks.onTabUpdated(tab.id) {
                    it.copy(progress = newProgress, isLoading = newProgress < 100)
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    callbacks.onTabUpdated(tab.id) { it.copy(title = title) }
                }
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                if (icon != null) {
                    callbacks.onTabUpdated(tab.id) { it.copy(favicon = icon) }
                }
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage != null) {
                    callbacks.onConsoleLog(
                        tab.id,
                        ConsoleEntry(
                            level = consoleMessage.messageLevel(),
                            message = consoleMessage.message(),
                            sourceId = consoleMessage.sourceId().orEmpty(),
                            lineNumber = consoleMessage.lineNumber()
                        )
                    )
                }
                return true
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val newTabId = callbacks.onOpenNewTab("about:blank", tab.profileId, inBackground = false)
                val targetWebView = getOrCreateWebView(
                    BrowserTab(
                        id = newTabId,
                        profileId = tab.profileId,
                        url = "",
                        isDesktopMode = tab.isDesktopMode,
                        isIncognito = tab.isIncognito
                    )
                )
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                transport.webView = targetWebView
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                callbacks.onCloseTabRequested(tab.id)
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view != null && callback != null) {
                    callbacks.onEnterFullscreen(view, callback)
                }
            }

            override fun onHideCustomView() {
                callbacks.onExitFullscreen()
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (filePathCallback == null) return false
                val accept = fileChooserParams?.acceptTypes ?: emptyArray()
                val multiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                callbacks.onFileChooserRequested(filePathCallback, accept, multiple)
                return true
            }

            override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                if (result == null) return false
                callbacks.onDialogRequest(WebDialogRequest.JsAlert(tab.id, url.orEmpty(), message.orEmpty(), result))
                return true
            }

            override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                if (result == null) return false
                callbacks.onDialogRequest(WebDialogRequest.JsConfirm(tab.id, url.orEmpty(), message.orEmpty(), result))
                return true
            }

            override fun onJsPrompt(
                view: WebView?,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult?
            ): Boolean {
                if (result == null) return false
                callbacks.onDialogRequest(
                    WebDialogRequest.JsPrompt(tab.id, url.orEmpty(), message.orEmpty(), defaultValue.orEmpty(), result)
                )
                return true
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin, true, false)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                callbacks.onDialogRequest(
                    WebDialogRequest.WebPermission(
                        tabId = tab.id,
                        origin = request.origin?.toString().orEmpty(),
                        resources = request.resources ?: emptyArray(),
                        request = request
                    )
                )
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applySettingsOnly(webView: WebView, tab: BrowserTab, profile: BrowserProfile?) {
        val settings = webView.settings
        settings.javaScriptEnabled = profile?.javaScriptEnabled ?: true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.setSupportZoom(true)
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.mediaPlaybackRequiresUserGesture = true
        val blockImgs = tab.blockImages || callbacks.isBlockImagesGlobal()
        settings.loadsImagesAutomatically = !blockImgs
        settings.blockNetworkImage = blockImgs
        settings.textZoom = if (tab.textZoom != 100) tab.textZoom else (profile?.textZoom ?: 100)
        settings.mixedContentMode = when (profile?.mixedContentMode ?: 2) {
            0 -> WebSettings.MIXED_CONTENT_NEVER_ALLOW
            1 -> WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            else -> WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        val systemUa = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()
        settings.userAgentString = if (tab.compatibilityMode && !systemUa.isNullOrBlank()) {
            systemUa
        } else {
            UserAgentPresets.resolve(
                preset = profile?.userAgentPreset ?: UserAgentPresets.ANDROID_CHROME,
                customUa = profile?.customUserAgent.orEmpty(),
                desktopOverride = tab.isDesktopMode || (profile?.desktopModeDefault == true),
                systemDefaultUa = systemUa
            )
        }

        runCatching {
            val cm = if (profile != null) {
                cookieSessionManager.cookieManagerForProfile(profile.profileKey)
            } else {
                CookieManager.getInstance()
            }
            cm.setAcceptCookie(if (tab.compatibilityMode) true else (profile?.cookiesEnabled ?: true))
            // Interactive verification widgets (Turnstile, reCAPTCHA, hCaptcha) require 3P cookies in their iframes.
            cm.setAcceptThirdPartyCookies(
                webView,
                if (tab.compatibilityMode) true else (profile?.thirdPartyCookiesEnabled ?: true)
            )
        }

        val dark = tab.forceDark || (profile?.forceDarkMode == true)
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, dark)
            } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                @Suppress("DEPRECATION")
                WebSettingsCompat.setForceDark(
                    settings,
                    if (dark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
                )
            }
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) {
            runCatching {
                WebSettingsCompat.setWebAuthenticationSupport(
                    settings,
                    WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_APP
                )
            }
        }
    }

    private fun attachGmBridge(webView: WebView, tab: BrowserTab) {
        val bridge = object {
            @JavascriptInterface
            fun gmSetValue(extId: Long, key: String, value: String) {
                scope.launch(Dispatchers.IO) {
                    repository.setExtensionStorageValue(extId, key, value)
                }
            }

            @JavascriptInterface
            fun gmGetValue(extId: Long, key: String, defaultVal: String): String {
                return runBlocking(Dispatchers.IO) {
                    repository.getExtensionStorageValue(extId, key) ?: defaultVal
                }
            }

            @JavascriptInterface
            fun gmDeleteValue(extId: Long, key: String) {
                scope.launch(Dispatchers.IO) {
                    repository.deleteExtensionStorageValue(extId, key)
                }
            }

            @JavascriptInterface
            fun gmSetClipboard(text: String) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Cobalt Script", text))
            }

            @JavascriptInterface
            fun showWebNotification(title: String, body: String, url: String) {
                if (!callbacks.isWebNotificationsEnabled()) return
                scope.launch {
                    callbacks.onWebNotificationRequested(title, body, url)
                }
            }

            @JavascriptInterface
            fun gmFetch(url: String, method: String, body: String?): String {
                return runBlocking(Dispatchers.IO) {
                    runCatching {
                        val proxy = callbacks.getActiveProxyForProfile(tab.profileId)
                        val builder = OkHttpClient.Builder()
                            .connectTimeout(12, TimeUnit.SECONDS)
                            .readTimeout(15, TimeUnit.SECONDS)
                        if (proxy != null) {
                            val pt = if (proxy.protocol.startsWith("SOCKS", true)) Proxy.Type.SOCKS else Proxy.Type.HTTP
                            builder.proxy(Proxy(pt, InetSocketAddress(proxy.host, proxy.port)))
                        }
                        val reqBuilder = Request.Builder().url(url)
                        if (method.equals("POST", true)) {
                            reqBuilder.post(okhttp3.RequestBody.create(null, body.orEmpty()))
                        }
                        builder.build().newCall(reqBuilder.build()).execute().use { resp ->
                            JSONObject().apply {
                                put("status", resp.code)
                                put("responseText", resp.body?.string().orEmpty())
                            }.toString()
                        }
                    }.getOrElse { err ->
                        JSONObject().apply {
                            put("status", 0)
                            put("error", err.message ?: "Request failed")
                        }.toString()
                    }
                }
            }
        }
        webView.addJavascriptInterface(bridge, "__CobaltNative")
    }

    private fun installDocumentStartScripts(webView: WebView, tab: BrowserTab, profile: BrowserProfile?) {
        documentStartHandlers.remove(tab.id)?.forEach { handler ->
            runCatching { handler.remove() }
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return

        val handlers = mutableListOf<ScriptHandler>()
        val bootstrap = buildBootstrapScript(profile, tab.isDesktopMode)
        runCatching {
            handlers.add(
                WebViewCompat.addDocumentStartJavaScript(webView, bootstrap, setOf("*"))
            )
        }

        val matchingStartExts = callbacks.getExtensions().filter {
            UserscriptParser.appliesToProfile(it, tab.profileId) && it.runAt == "document-start"
        }
        matchingStartExts.forEach { ext ->
            val wrapped = wrapUserscript(ext)
            val origins = setOf("*")
            runCatching {
                handlers.add(WebViewCompat.addDocumentStartJavaScript(webView, wrapped, origins))
            }
        }
        documentStartHandlers[tab.id] = handlers
    }

    private fun buildBootstrapScript(profile: BrowserProfile?, tabDesktopMode: Boolean): String = buildString {
        appendLine("""
            (function() {
              if (!window.__cobaltReady) {
                window.__cobaltReady = true;
                window.GM_addStyle = function(css) {
                  const s = document.createElement('style');
                  s.textContent = css;
                  (document.head || document.documentElement).appendChild(s);
                  return s;
                };
                window.GM_setClipboard = function(txt) {
                  if (window.__CobaltNative) window.__CobaltNative.gmSetClipboard(String(txt));
                };
                if (!window.Notification && window.__CobaltNative) {
                  window.Notification = function(title, opts) {
                    const body = (opts && opts.body) ? String(opts.body) : '';
                    window.__CobaltNative.showWebNotification(String(title || 'Web Alert'), body, location.href);
                  };
                  window.Notification.permission = 'granted';
                  window.Notification.requestPermission = function(cb) {
                    const p = Promise.resolve('granted');
                    if (cb) cb('granted');
                    return p;
                  };
                }
              }
        """.trimIndent())

        if (tabDesktopMode || profile?.desktopModeDefault == true) {
            appendLine("""
              // Ensure desktop viewport behavior when desktop mode is active
              document.addEventListener('DOMContentLoaded', function() {
                let vp = document.querySelector('meta[name="viewport"]');
                if (!vp) {
                  vp = document.createElement('meta');
                  vp.name = 'viewport';
                  document.head && document.head.appendChild(vp);
                }
                vp.content = 'width=1280, initial-scale=0.35, maximum-scale=5.0, user-scalable=yes';
              });
            """.trimIndent())
        }

        if (profile?.fingerprintProtection == true) {
            appendLine("""
              try {
                Object.defineProperty(navigator, 'hardwareConcurrency', { get: () => 8 });
                Object.defineProperty(navigator, 'deviceMemory', { get: () => 8 });
                const origToDataURL = HTMLCanvasElement.prototype.toDataURL;
                HTMLCanvasElement.prototype.toDataURL = function() {
                  const ctx = this.getContext && this.getContext('2d');
                  if (ctx && this.width > 0 && this.height > 0) {
                    const img = ctx.getImageData(0, 0, 1, 1);
                    img.data[0] = (img.data[0] + 1) & 255;
                    ctx.putImageData(img, 0, 0);
                  }
                  return origToDataURL.apply(this, arguments);
                };
              } catch (_) {}
            """.trimIndent())
        }

        if (profile?.webRtcLeakGuard == true) {
            appendLine("""
              try {
                const blockedRtc = function() { throw new Error('WebRTC blocked by Cobalt Profile Guard'); };
                Object.defineProperty(window, 'RTCPeerConnection', { value: blockedRtc, configurable: false });
                Object.defineProperty(window, 'webkitRTCPeerConnection', { value: blockedRtc, configurable: false });
              } catch (_) {}
            """.trimIndent())
        }

        if (!profile?.spoofTimezone.isNullOrBlank()) {
            val tz = JSONObject.quote(profile!!.spoofTimezone)
            appendLine("""
              try {
                const origResolved = Intl.DateTimeFormat.prototype.resolvedOptions;
                Intl.DateTimeFormat.prototype.resolvedOptions = function() {
                  const opts = origResolved.apply(this, arguments);
                  opts.timeZone = $tz;
                  return opts;
                };
              } catch (_) {}
            """.trimIndent())
        }

        if (!profile?.spoofLanguage.isNullOrBlank()) {
            val lang = JSONObject.quote(profile!!.spoofLanguage)
            appendLine("""
              try {
                Object.defineProperty(navigator, 'language', { get: () => $lang });
                Object.defineProperty(navigator, 'languages', { get: () => [$lang] });
              } catch (_) {}
            """.trimIndent())
        }

        appendLine("})();")
    }

    private fun injectScriptsForStage(webView: WebView, profileId: Long, url: String, stage: String) {
        val activeExts = callbacks.getExtensions().filter {
            UserscriptParser.appliesToProfile(it, profileId) &&
                it.runAt == stage &&
                UserscriptParser.matchesUrl(it, url)
        }
        activeExts.forEach { ext ->
            val payload = wrapUserscript(ext)
            webView.evaluateJavascript(payload, null)
        }
        if (stage == "document-end") {
            // Also apply CSS from document-start extensions once DOM is ready
            callbacks.getExtensions().filter {
                UserscriptParser.appliesToProfile(it, profileId) &&
                    it.runAt == "document-start" &&
                    it.cssCode.isNotBlank() &&
                    UserscriptParser.matchesUrl(it, url)
            }.forEach { ext ->
                val cssLiteral = JSONObject.quote(ext.cssCode)
                webView.evaluateJavascript(
                    "(function(){var s=document.createElement('style');s.textContent=$cssLiteral;(document.head||document.documentElement).appendChild(s);})();",
                    null
                )
            }
        }
    }

    fun runExtensionNow(tabId: String, ext: ExtensionEntity) {
        val webView = webViews[tabId] ?: return
        webView.evaluateJavascript(wrapUserscript(ext), null)
    }

    private fun wrapUserscript(ext: ExtensionEntity): String = buildString {
        appendLine("(function() {")
        appendLine("  const __extId = ${ext.id};")
        appendLine("  const GM_getValue = (k, d='') => window.__CobaltNative ? window.__CobaltNative.gmGetValue(__extId, String(k), String(d)) : d;")
        appendLine("  const GM_setValue = (k, v) => { if (window.__CobaltNative) window.__CobaltNative.gmSetValue(__extId, String(k), String(v)); };")
        appendLine("  const GM_deleteValue = (k) => { if (window.__CobaltNative) window.__CobaltNative.gmDeleteValue(__extId, String(k)); };")
        appendLine("  const GM_addStyle = (css) => { const s = document.createElement('style'); s.textContent = css; (document.head || document.documentElement).appendChild(s); return s; };")
        appendLine("  const GM_setClipboard = (txt) => { if (window.__CobaltNative) window.__CobaltNative.gmSetClipboard(String(txt)); };")
        appendLine("  const GM_xmlhttpRequest = (opts) => { try { const r = JSON.parse(window.__CobaltNative.gmFetch(opts.url, opts.method || 'GET', opts.data || '')); if (r.status >= 200 && opts.onload) opts.onload(r); else if (opts.onerror) opts.onerror(r); } catch(e) { opts.onerror && opts.onerror(e); } };")
        if (ext.cssCode.isNotBlank()) {
            val cssQuoted = JSONObject.quote(ext.cssCode)
            appendLine("  GM_addStyle($cssQuoted);")
        }
        if (ext.scriptCode.isNotBlank()) {
            appendLine("  try {")
            appendLine(ext.scriptCode)
            appendLine("  } catch(e) { console.error('[Cobalt Ext: ${ext.name}]', e); }")
        }
        appendLine("})();")
    }

    private fun isBlockedByExtensionsOrShield(
        reqUrl: String,
        profile: BrowserProfile?,
        isMainFrame: Boolean
    ): Boolean {
        if (isMainFrame) return false
        if (isVerificationUrl(reqUrl)) return false
        if (profile?.adBlockEnabled == false && !callbacks.isStrictAdBlock()) return false
        val lowerUrl = reqUrl.lowercase()
        val host = runCatching { Uri.parse(lowerUrl).host.orEmpty() }.getOrDefault("")
        val activeExts = callbacks.getExtensions().filter {
            UserscriptParser.appliesToProfile(it, profile?.id ?: 1L) && it.blockDomains.isNotBlank()
        }
        for (ext in activeExts) {
            val rules = ext.blockDomains.lines().map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            for (rule in rules) {
                if (host == rule || host.endsWith(".$rule") || lowerUrl.contains(rule)) {
                    return true
                }
            }
        }
        return false
    }

    private fun extractSslInfo(url: String, cert: android.net.http.SslCertificate?): SslCertInfo {
        val isHttps = url.startsWith("https://", ignoreCase = true)
        return SslCertInfo(
            isHttps = isHttps,
            issuedTo = cert?.issuedTo?.dName.orEmpty(),
            issuedBy = cert?.issuedBy?.dName.orEmpty(),
            validNotBefore = cert?.validNotBeforeDate?.toString().orEmpty(),
            validNotAfter = cert?.validNotAfterDate?.toString().orEmpty()
        )
    }

    fun evaluateJs(tabId: String, code: String, onResult: (String) -> Unit) {
        val wv = webViews[tabId] ?: return
        wv.evaluateJavascript(code) { res ->
            onResult(res ?: "undefined")
        }
    }

    suspend fun evaluateJsAwait(tabId: String, code: String, timeoutMs: Long = 5000L): String {
        val deferred = CompletableDeferred<String>()
        withContext(Dispatchers.Main) {
            val wv = webViews[tabId]
            if (wv == null) {
                deferred.complete("{\"error\":\"WebView not active for tab $tabId\"}")
            } else {
                wv.evaluateJavascript(code) { res ->
                    deferred.complete(res ?: "null")
                }
            }
        }
        return withTimeoutOrNull(timeoutMs) { deferred.await() }
            ?: "{\"error\":\"JS evaluation timed out after ${timeoutMs}ms\"}"
    }

    fun unquoteJsString(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed == "null" || trimmed == "undefined") return ""
        return runCatching { JSONArray("[$trimmed]").getString(0) }.getOrDefault(trimmed)
    }

    fun fetchPageSource(tabId: String, onResult: (String) -> Unit) {
        evaluateJs(tabId, "document.documentElement ? document.documentElement.outerHTML : ''") { raw ->
            onResult(unquoteJsString(raw))
        }
    }

    fun fetchWebStorage(tabId: String, storageType: String, onResult: (List<Pair<String, String>>) -> Unit) {
        val js = """
            (function(){
              var s = window.$storageType;
              var out = [];
              for (var i = 0; i < s.length; i++) {
                var k = s.key(i);
                out.push([k, s.getItem(k)]);
              }
              return JSON.stringify(out);
            })();
        """.trimIndent()
        evaluateJs(tabId, js) { raw ->
            val list = mutableListOf<Pair<String, String>>()
            runCatching {
                val jsonStr = unquoteJsString(raw)
                val arr = JSONArray(jsonStr)
                for (i in 0 until arr.length()) {
                    val pair = arr.getJSONArray(i)
                    list.add(pair.getString(0) to pair.getString(1))
                }
            }
            onResult(list)
        }
    }

    fun setWebStorageItem(tabId: String, storageType: String, key: String, value: String) {
        val k = JSONObject.quote(key)
        val v = JSONObject.quote(value)
        evaluateJs(tabId, "window.$storageType.setItem($k, $v);") {}
    }

    fun deleteWebStorageItem(tabId: String, storageType: String, key: String) {
        val k = JSONObject.quote(key)
        evaluateJs(tabId, "window.$storageType.removeItem($k);") {}
    }

    fun clearWebStorage(tabId: String, storageType: String) {
        evaluateJs(tabId, "window.$storageType.clear();") {}
    }

    suspend fun runPerformanceAudit(tabId: String): String {
        val js = """
            (function(){
              try {
                var nav = performance.getEntriesByType('navigation')[0] || {};
                var imgs = Array.from(document.querySelectorAll('img'));
                var missingAlt = imgs.filter(function(i){ return !i.hasAttribute('alt') || i.getAttribute('alt').trim()===''; }).length;
                var inputs = Array.from(document.querySelectorAll('input:not([type="hidden"]),select,textarea'));
                var unlabeled = inputs.filter(function(el){
                  var id = el.id;
                  var hasLabel = id && document.querySelector('label[for="'+CSS.escape(id)+'"]');
                  return !hasLabel && !el.getAttribute('aria-label') && !el.getAttribute('placeholder');
                }).length;
                var issues = [];
                if (!document.title || !document.title.trim()) issues.push('Missing <title>');
                if (!document.querySelector('meta[name="description"]')) issues.push('Missing meta description');
                if (!document.querySelector('meta[name="viewport"]')) issues.push('Missing responsive viewport meta');
                var h1s = document.querySelectorAll('h1').length;
                if (h1s === 0) issues.push('No <h1> heading found');
                if (h1s > 1) issues.push('Multiple <h1> headings (' + h1s + ')');
                if (missingAlt > 0) issues.push(missingAlt + ' images missing alt text');
                if (unlabeled > 0) issues.push(unlabeled + ' form fields missing labels');
                var mixed = Array.from(document.querySelectorAll('img[src^="http:"],script[src^="http:"],link[href^="http:"]')).length;
                if (location.protocol === 'https:' && mixed > 0) issues.push(mixed + ' mixed-content http:// subresources');
                var mem = performance.memory ? Math.round(performance.memory.usedJSHeapSize / 1048576) : null;
                return JSON.stringify({
                  url: location.href,
                  title: document.title,
                  ttfbMs: Math.round((nav.responseStart || 0) - (nav.requestStart || 0)),
                  domInteractiveMs: Math.round(nav.domInteractive || 0),
                  domCompleteMs: Math.round(nav.domComplete || 0),
                  loadEventMs: Math.round(nav.loadEventEnd || 0),
                  transferKb: Math.round((nav.transferSize || 0) / 1024),
                  domNodes: document.querySelectorAll('*').length,
                  scripts: document.scripts.length,
                  stylesheets: document.styleSheets.length,
                  images: imgs.length,
                  links: document.links.length,
                  iframes: document.querySelectorAll('iframe').length,
                  jsHeapUsedMb: mem,
                  h1Count: h1s,
                  imagesMissingAlt: missingAlt,
                  unlabeledInputs: unlabeled,
                  issues: issues
                });
              } catch(e) { return JSON.stringify({error: String(e)}); }
            })();
        """.trimIndent()
        return unquoteJsString(evaluateJsAwait(tabId, js))
    }

    suspend fun inspectPageTechAndMeta(tabId: String): String {
        val js = """
            (function(){
              try {
                var metas = {};
                document.querySelectorAll('meta').forEach(function(m){
                  var k = m.getAttribute('name') || m.getAttribute('property') || m.getAttribute('http-equiv');
                  var v = m.getAttribute('content');
                  if (k && v) metas[k] = v.slice(0, 220);
                });
                var tech = [];
                if (window.React || document.querySelector('[data-reactroot],[data-reactid]')) tech.push('React');
                if (window.__NEXT_DATA__) tech.push('Next.js');
                if (window.Vue || document.querySelector('[data-v-]')) tech.push('Vue.js');
                if (window.__NUXT__) tech.push('Nuxt');
                if (window.angular || document.querySelector('[ng-version]')) tech.push('Angular');
                if (window.jQuery || window.$?.fn?.jquery) tech.push('jQuery');
                if (document.querySelector('meta[name="generator"]')) tech.push('Gen:' + document.querySelector('meta[name="generator"]').content);
                if (window.tailwind || Array.from(document.styleSheets).some(function(s){return (s.href||'').includes('tailwind');})) tech.push('TailwindCSS');
                var webgl = '';
                try {
                  var c = document.createElement('canvas');
                  var gl = c.getContext('webgl') || c.getContext('experimental-webgl');
                  if (gl) {
                    var dbg = gl.getExtension('WEBGL_debug_renderer_info');
                    webgl = dbg ? gl.getParameter(dbg.UNMASKED_RENDERER_WEBGL) : gl.getParameter(gl.RENDERER);
                  }
                } catch(_) {}
                return JSON.stringify({
                  title: document.title,
                  url: location.href,
                  charset: document.characterSet,
                  canonical: (document.querySelector('link[rel="canonical"]')||{}).href || '',
                  lang: document.documentElement.lang || '',
                  tech: tech,
                  metas: metas,
                  fingerprint: {
                    userAgent: navigator.userAgent,
                    language: navigator.language,
                    languages: navigator.languages,
                    platform: navigator.platform,
                    hardwareConcurrency: navigator.hardwareConcurrency,
                    deviceMemory: navigator.deviceMemory || null,
                    timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
                    viewport: window.innerWidth + 'x' + window.innerHeight + ' (dpr ' + window.devicePixelRatio + ')',
                    webglRenderer: String(webgl).slice(0, 120),
                    webrtcBlocked: (function(){ try { new RTCPeerConnection(); return false; } catch(e){ return true; } })()
                  }
                });
              } catch(e) { return JSON.stringify({error: String(e)}); }
            })();
        """.trimIndent()
        return unquoteJsString(evaluateJsAwait(tabId, js))
    }

    suspend fun querySelectorJson(tabId: String, selector: String, limit: Int = 25, highlight: Boolean = false): String {
        val selQuoted = JSONObject.quote(selector)
        val hl = if (highlight) "true" else "false"
        val safeLimit = limit.coerceIn(1, 100)
        val js = """
            (function(){
              try {
                var nodes = Array.from(document.querySelectorAll($selQuoted));
                var out = nodes.slice(0, $safeLimit).map(function(el, idx){
                  if ($hl) {
                    el.style.outline = '2px solid #00E5FF';
                    setTimeout(function(){ el.style.outline = ''; }, 2400);
                  }
                  var r = el.getBoundingClientRect();
                  return {
                    index: idx,
                    tag: el.tagName.toLowerCase(),
                    id: el.id || '',
                    classes: (typeof el.className === 'string' ? el.className : '').trim(),
                    text: (el.innerText || el.value || '').trim().slice(0, 180),
                    href: el.getAttribute('href') || '',
                    src: el.getAttribute('src') || '',
                    rect: { x: Math.round(r.left), y: Math.round(r.top), w: Math.round(r.width), h: Math.round(r.height) },
                    visible: r.width > 0 && r.height > 0
                  };
                });
                return JSON.stringify({ totalMatches: nodes.length, returned: out.length, elements: out });
              } catch(e) { return JSON.stringify({error: String(e)}); }
            })();
        """.trimIndent()
        return unquoteJsString(evaluateJsAwait(tabId, js))
    }

    suspend fun clickElement(tabId: String, selector: String?, x: Float? = null, y: Float? = null): String {
        val js = if (!selector.isNullOrBlank()) {
            val sel = JSONObject.quote(selector)
            """
                (function(){
                  var el = document.querySelector($sel);
                  if (!el) return JSON.stringify({ok:false, error:'Element not found: ' + $sel});
                  el.scrollIntoView({block:'center', inline:'center'});
                  el.focus && el.focus();
                  el.click();
                  return JSON.stringify({ok:true, tag: el.tagName.toLowerCase(), text: (el.innerText||'').trim().slice(0,120)});
                })();
            """.trimIndent()
        } else if (x != null && y != null) {
            """
                (function(){
                  var el = document.elementFromPoint($x, $y);
                  if (!el) return JSON.stringify({ok:false, error:'No element at ($x,$y)'});
                  el.click();
                  return JSON.stringify({ok:true, tag: el.tagName.toLowerCase(), text: (el.innerText||'').trim().slice(0,120)});
                })();
            """.trimIndent()
        } else {
            return "{\"ok\":false,\"error\":\"Provide selector or x,y coordinates\"}"
        }
        return unquoteJsString(evaluateJsAwait(tabId, js))
    }

    suspend fun typeIntoElement(tabId: String, selector: String, text: String, submit: Boolean = false): String {
        val sel = JSONObject.quote(selector)
        val txt = JSONObject.quote(text)
        val sub = if (submit) "true" else "false"
        val js = """
            (function(){
              var el = document.querySelector($sel);
              if (!el) return JSON.stringify({ok:false, error:'Input not found: ' + $sel});
              el.scrollIntoView({block:'center'});
              el.focus();
              var proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
              var desc = Object.getOwnPropertyDescriptor(proto, 'value');
              if (desc && desc.set) desc.set.call(el, $txt); else el.value = $txt;
              el.dispatchEvent(new Event('input', {bubbles:true}));
              el.dispatchEvent(new Event('change', {bubbles:true}));
              if ($sub) {
                el.dispatchEvent(new KeyboardEvent('keydown', {key:'Enter', code:'Enter', keyCode:13, bubbles:true}));
                if (el.form) el.form.submit();
              }
              return JSON.stringify({ok:true, tag: el.tagName.toLowerCase(), valueLength: String($txt).length});
            })();
        """.trimIndent()
        return unquoteJsString(evaluateJsAwait(tabId, js))
    }

    suspend fun scrollPage(tabId: String, dx: Int = 0, dy: Int = 500, selector: String? = null, position: String? = null): String {
        val js = when {
            !selector.isNullOrBlank() -> {
                val sel = JSONObject.quote(selector)
                "(function(){var el=document.querySelector($sel);if(!el)return JSON.stringify({ok:false,error:'Not found'});el.scrollIntoView({behavior:'smooth',block:'center'});return JSON.stringify({ok:true,scrollY:Math.round(window.scrollY)});})();"
            }
            position.equals("top", true) ->
                "(function(){window.scrollTo({top:0,behavior:'smooth'});return JSON.stringify({ok:true,scrollY:0});})();"
            position.equals("bottom", true) ->
                "(function(){window.scrollTo({top:document.body.scrollHeight,behavior:'smooth'});return JSON.stringify({ok:true,scrollY:document.body.scrollHeight});})();"
            else ->
                "(function(){window.scrollBy($dx,$dy);return JSON.stringify({ok:true,scrollX:Math.round(window.scrollX),scrollY:Math.round(window.scrollY)});})();"
        }
        return unquoteJsString(evaluateJsAwait(tabId, js))
    }

    suspend fun injectCustomCss(tabId: String, css: String): String {
        val q = JSONObject.quote(css)
        val js = "(function(){var s=document.createElement('style');s.setAttribute('data-cobalt-injected','1');s.textContent=$q;(document.head||document.documentElement).appendChild(s);return JSON.stringify({ok:true,length:$q.length});})();"
        return unquoteJsString(evaluateJsAwait(tabId, js))
    }

    fun toggleLayoutWireframe(tabId: String, enable: Boolean) {
        val js = if (enable) {
            "(function(){var id='__cobalt-wireframe';if(document.getElementById(id))return;var s=document.createElement('style');s.id=id;s.textContent='*{outline:1px solid rgba(0,229,255,0.45)!important;background-color:rgba(0,229,255,0.02)!important}';(document.head||document.documentElement).appendChild(s);})();"
        } else {
            "(function(){var el=document.getElementById('__cobalt-wireframe');if(el)el.remove();})();"
        }
        evaluateJs(tabId, js) {}
    }

    suspend fun extractLinksJson(tabId: String, filter: String? = null, limit: Int = 50): String {
        val f = JSONObject.quote(filter.orEmpty().lowercase())
        val lim = limit.coerceIn(1, 200)
        val js = """
            (function(){
              var f = $f;
              var links = Array.from(document.querySelectorAll('a[href]')).map(function(a){
                return { text: (a.innerText||'').trim().slice(0,120), href: a.href };
              }).filter(function(item){
                return !f || item.href.toLowerCase().includes(f) || item.text.toLowerCase().includes(f);
              }).slice(0, $lim);
              return JSON.stringify({ count: links.length, links: links });
            })();
        """.trimIndent()
        return unquoteJsString(evaluateJsAwait(tabId, js))
    }

    fun findInPage(tabId: String, query: String) {
        val wv = webViews[tabId] ?: return
        if (query.isBlank()) {
            wv.clearMatches()
        } else {
            wv.findAllAsync(query)
        }
    }

    fun findNext(tabId: String, forward: Boolean) {
        webViews[tabId]?.findNext(forward)
    }

    fun goBack(tabId: String): Boolean {
        val wv = webViews[tabId] ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun goForward(tabId: String) {
        val wv = webViews[tabId] ?: return
        if (wv.canGoForward()) wv.goForward()
    }

    fun reload(tabId: String, bypassCache: Boolean = false) {
        val wv = webViews[tabId] ?: return
        if (bypassCache) wv.clearCache(false)
        wv.reload()
    }

    fun stopLoading(tabId: String) {
        webViews[tabId]?.stopLoading()
    }

    suspend fun captureTabScreenshot(
        tab: BrowserTab,
        selector: String? = null,
        fullPage: Boolean = false,
        maxWidth: Int = 800,
        quality: Int = 82,
        format: String = "jpeg",
        annotateInteractive: Boolean = false
    ): ScreenshotCaptureResult {
        val wv = withContext(Dispatchers.Main) { getOrCreateWebView(tab) }
        return CobaltWebInspector.captureScreenshot(
            webView = wv,
            url = tab.url,
            title = tab.title,
            selector = selector,
            fullPage = fullPage,
            maxWidth = maxWidth,
            quality = quality,
            format = format,
            annotateInteractive = annotateInteractive
        )
    }

    fun setTabPriority(activeTabId: String?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        webViews.forEach { (id, wv) ->
            runCatching {
                if (id == activeTabId) {
                    wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                } else {
                    // Never mark warm background tabs WAIVED or waivedWhenNotVisible=true,
                    // because Android WebView shares renderer processes and will kill active tabs.
                    wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, false)
                }
            }
        }
    }

    fun hibernateTab(tabId: String): Boolean {
        val wv = webViews.remove(tabId) ?: return false
        contextWrappers.remove(tabId)
        documentStartHandlers.remove(tabId)?.forEach { runCatching { it.remove() } }
        runCatching {
            val outState = Bundle()
            if (wv.saveState(outState) != null && bundleByteSize(outState) <= 420_000) {
                savedTabBundles[tabId] = outState
                writeBundleToDisk(tabId, outState)
            }
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
        return true
    }

    fun persistLiveStatesToDisk() {
        webViews.forEach { (tabId, wv) ->
            runCatching {
                val outState = Bundle()
                if (wv.saveState(outState) != null && bundleByteSize(outState) <= 420_000) {
                    writeBundleToDisk(tabId, outState)
                }
            }
        }
    }

    private fun writeBundleToDisk(tabId: String, bundle: Bundle) {
        val safeName = tabId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(stateDir, "$safeName.bin")
        val parcel = Parcel.obtain()
        try {
            bundle.writeToParcel(parcel, 0)
            val bytes = parcel.marshall()
            file.writeBytes(bytes)
        } catch (_: Exception) {
        } finally {
            parcel.recycle()
        }
    }

    private fun loadBundleFromDisk(tabId: String): Bundle? {
        val safeName = tabId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(stateDir, "$safeName.bin")
        if (!file.exists()) return null
        val parcel = Parcel.obtain()
        return try {
            val bytes = file.readBytes()
            parcel.unmarshall(bytes, 0, bytes.size)
            parcel.setDataPosition(0)
            Bundle.CREATOR.createFromParcel(parcel)
        } catch (_: Exception) {
            null
        } finally {
            parcel.recycle()
        }
    }

    private fun deleteBundleFile(tabId: String) {
        val safeName = tabId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        runCatching { File(stateDir, "$safeName.bin").delete() }
    }

    private fun bundleByteSize(bundle: Bundle): Int {
        val parcel = Parcel.obtain()
        return try {
            bundle.writeToParcel(parcel, 0)
            parcel.dataSize()
        } finally {
            parcel.recycle()
        }
    }

    fun trimMemory(clearDiskCache: Boolean = false) {
        webViews.values.forEach { wv ->
            runCatching { wv.clearCache(clearDiskCache) }
        }
        if (clearDiskCache && savedTabBundles.size > 6) {
            savedTabBundles.keys.take(savedTabBundles.size - 6).forEach { savedTabBundles.remove(it) }
        }
        runCatching { CookieManager.getInstance().flush() }
    }

    fun applyMediaMute(tabId: String, muted: Boolean) {
        val wv = webViews[tabId] ?: return
        val flag = if (muted) "true" else "false"
        val js = """
            (function(){
              window.__cobaltMuted = $flag;
              document.querySelectorAll('video,audio').forEach(function(m){ m.muted = $flag; });
              if ($flag && !window.__cobaltMuteHooked) {
                window.__cobaltMuteHooked = true;
                var origPlay = HTMLMediaElement.prototype.play;
                HTMLMediaElement.prototype.play = function(){
                  if (window.__cobaltMuted) this.muted = true;
                  return origPlay.apply(this, arguments);
                };
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(js, null)
    }

    fun toggleReaderMode(tabId: String, enable: Boolean) {
        val wv = webViews[tabId] ?: return
        if (!enable) {
            wv.reload()
            return
        }
        val js = """
            (function(){
              if (window.__cobaltReaderActive) return;
              window.__cobaltReaderActive = true;
              var src = document.querySelector('article, main, [role="main"]') || document.body;
              var title = document.title || location.hostname;
              var paras = [];
              src.querySelectorAll('h1,h2,h3,p,li,pre,blockquote').forEach(function(el){
                var t = (el.innerText || '').trim();
                if (t.length > 20) paras.push('<' + el.tagName.toLowerCase() + '>' + el.innerHTML + '</' + el.tagName.toLowerCase() + '>');
              });
              if (!paras.length) paras.push('<p>' + (src.innerText || '').replace(/\n/g,'</p><p>') + '</p>');
              document.documentElement.innerHTML = '<html><head><meta name="viewport" content="width=device-width,initial-scale=1">' +
                '<style>body{background:#0B111E;color:#E6EDF3;font:18px/1.65 system-ui,sans-serif;max-width:680px;margin:0 auto;padding:24px 18px 80px;}' +
                'h1,h2,h3{color:#00E5FF;line-height:1.3;}a{color:#58A6FF;}pre{background:#111B2E;padding:12px;border-radius:8px;overflow:auto;}' +
                'blockquote{border-left:3px solid #00E5FF;margin-left:0;padding-left:14px;color:#A5B4CF;}</style></head>' +
                '<body><h1>' + title.replace(/</g,'&lt;') + '</h1>' + paras.join('') + '</body></html>';
            })();
        """.trimIndent()
        wv.evaluateJavascript(js, null)
    }

    fun activateElementZapper(tabId: String) {
        val wv = webViews[tabId] ?: return
        val js = """
            (function(){
              if (window.__cobaltZapperOn) return;
              window.__cobaltZapperOn = true;
              window.__cobaltZapped = [];
              var bar = document.createElement('div');
              bar.id = '__cobalt-zapper-bar';
              bar.style.cssText = 'position:fixed;top:12px;left:50%;transform:translateX(-50%);z-index:2147483647;background:#0A1121;color:#00E5FF;border:1px solid #00E5FF;border-radius:20px;padding:8px 14px;font:600 13px system-ui;display:flex;gap:12px;align-items:center;box-shadow:0 6px 20px rgba(0,0,0,0.5);';
              bar.innerHTML = '<span>Tap any element to hide</span><button id="__cz-undo" style="background:#1E293B;color:#fff;border:none;border-radius:10px;padding:4px 10px;">Undo</button><button id="__cz-done" style="background:#00E5FF;color:#06101F;border:none;border-radius:10px;padding:4px 10px;font-weight:700;">Done</button>';
              document.body.appendChild(bar);
              var onClick = function(e){
                if (bar.contains(e.target)) return;
                e.preventDefault(); e.stopPropagation();
                window.__cobaltZapped.push({el: e.target, prev: e.target.style.display});
                e.target.style.setProperty('display','none','important');
              };
              document.addEventListener('click', onClick, true);
              bar.querySelector('#__cz-undo').onclick = function(){
                var last = window.__cobaltZapped.pop();
                if (last) last.el.style.display = last.prev || '';
              };
              bar.querySelector('#__cz-done').onclick = function(){
                window.__cobaltZapperOn = false;
                document.removeEventListener('click', onClick, true);
                bar.remove();
              };
            })();
        """.trimIndent()
        wv.evaluateJavascript(js, null)
    }

    fun printOrExportPdf(tabId: String, activityContext: Context, title: String): Boolean {
        val wv = webViews[tabId] ?: return false
        val pm = activityContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val jobName = "Cobalt_${title.take(32).ifBlank { "Page" }}"
        val adapter = wv.createPrintDocumentAdapter(jobName)
        pm.print(jobName, adapter, PrintAttributes.Builder().build())
        return true
    }

    fun destroyTab(tabId: String) {
        savedTabBundles.remove(tabId)
        deleteBundleFile(tabId)
        contextWrappers.remove(tabId)
        cleanModeTabs.remove(tabId)
        documentStartHandlers.remove(tabId)?.forEach { runCatching { it.remove() } }
        webViews.remove(tabId)?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
    }

    fun destroyAll() {
        savedTabBundles.clear()
        contextWrappers.clear()
        cleanModeTabs.clear()
        webViews.keys.toList().forEach { destroyTab(it) }
    }

    companion object {
        private val VERIFICATION_HOSTS = listOf(
            "challenges.cloudflare.com",
            "recaptcha.net",
            "www.recaptcha.net",
            "hcaptcha.com",
            "newassets.hcaptcha.com",
            "js.hcaptcha.com",
            "imgs.hcaptcha.com",
            "arkoselabs.com",
            "client-api.arkoselabs.com",
            "funcaptcha.com",
            "geetest.com",
            "captcha-delivery.com",
            "datadome.co"
        )

        /**
         * Interactive human-verification providers must never be blocked by ad/tracker filters,
         * otherwise Turnstile, reCAPTCHA, and hCaptcha widgets fail to render for real users.
         */
        fun isVerificationUrl(reqUrl: String): Boolean {
            val lower = reqUrl.lowercase()
            if (lower.contains("/cdn-cgi/challenge-platform") ||
                lower.contains("/turnstile/") ||
                lower.contains("google.com/recaptcha") ||
                lower.contains("gstatic.com/recaptcha")
            ) {
                return true
            }
            val host = runCatching { java.net.URI(lower).host.orEmpty() }.getOrDefault("")
            if (host.isEmpty()) return false
            return VERIFICATION_HOSTS.any { domain ->
                host == domain || host.endsWith(".$domain")
            }
        }
    }
}
