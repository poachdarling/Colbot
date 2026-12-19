package com.example.engine

import android.net.Uri
import android.webkit.WebView
import com.example.data.model.BrowserProfile
import com.example.data.model.ExtensionEntity
import com.example.data.model.SearchEngines
import com.example.data.model.SessionSnapshotEntity
import com.example.data.model.UserAgentPresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Bridges [CobaltMcpServer] tool/resource calls onto [CobaltRuntime] with main-thread
 * WebView synchronization, Vision screenshot capture, and clean JSON output.
 */
class CobaltMcpBridge(
    private val runtime: CobaltRuntime
) : McpHostBridge {

    private fun resolveTabId(tabId: String?): String? =
        tabId?.takeIf { it.isNotBlank() } ?: runtime.activeTabId.value ?: runtime.tabs.value.firstOrNull()?.id

    private suspend fun ensureTabWebView(tabId: String?): String? = withContext(Dispatchers.Main) {
        val targetId = resolveTabId(tabId) ?: return@withContext null
        val tab = runtime.tabs.value.firstOrNull { it.id == targetId } ?: return@withContext null
        if (tab.url != "cobalt://home" && tab.url != "about:blank") {
            runtime.webViewManager.getOrCreateWebView(tab)
        }
        targetId
    }

    private suspend fun activeWebViewFor(tabId: String?): WebView? {
        val id = ensureTabWebView(tabId) ?: return null
        return withContext(Dispatchers.Main) { runtime.webViewManager.getWebView(id) }
    }

    override fun listTabsJson(): JSONArray {
        val arr = JSONArray()
        val activeId = runtime.activeTabId.value
        runtime.tabs.value.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("profileId", t.profileId)
                    put("title", t.title)
                    put("url", t.url)
                    put("isActive", t.id == activeId)
                    put("isLoading", t.isLoading)
                    put("progress", t.progress)
                    put("canGoBack", t.canGoBack)
                    put("canGoForward", t.canGoForward)
                    put("isDesktopMode", t.isDesktopMode)
                    put("isIncognito", t.isIncognito)
                    put("isPinnedKeepAlive", t.isPinnedKeepAlive)
                    put("isHibernated", t.isHibernated)
                    put("isMuted", t.isMuted)
                    put("forceDark", t.forceDark)
                    put("blockImages", t.blockImages)
                    put("textZoom", t.textZoom)
                    put("blockedCount", t.blockedCount)
                }
            )
        }
        return arr
    }

    override fun getActiveTabId(): String? = runtime.activeTabId.value

    override suspend fun openTab(url: String?, profileId: Long?, inBackground: Boolean): String =
        withContext(Dispatchers.Main) {
            val resolved = url?.let { resolveInputUrl(it, profileId) }
            runtime.openNewTab(url = resolved, profileId = profileId, inBackground = inBackground)
        }

    override suspend fun navigate(tabId: String?, input: String): String =
        withContext(Dispatchers.Main) {
            val id = resolveTabId(tabId) ?: runtime.openNewTab(inBackground = false)
            runtime.navigateTab(id, input)
        }

    override suspend fun selectTab(tabId: String): Boolean =
        withContext(Dispatchers.Main) {
            val exists = runtime.tabs.value.any { it.id == tabId }
            if (exists) runtime.selectTab(tabId)
            exists
        }

    override suspend fun closeTab(tabId: String): Boolean =
        withContext(Dispatchers.Main) {
            val exists = runtime.tabs.value.any { it.id == tabId }
            if (exists) runtime.closeTab(tabId)
            exists
        }

    override suspend fun duplicateTab(tabId: String?): String? =
        withContext(Dispatchers.Main) {
            val id = resolveTabId(tabId) ?: return@withContext null
            val tab = runtime.tabs.value.firstOrNull { it.id == id } ?: return@withContext null
            runtime.openNewTab(url = tab.url, profileId = tab.profileId, inBackground = false)
        }

    override suspend fun closeOtherTabs(keepTabId: String?, keepPinned: Boolean): Int =
        withContext(Dispatchers.Main) {
            val keepId = resolveTabId(keepTabId)
            val targets = runtime.tabs.value.filter { t ->
                t.id != keepId && !(keepPinned && t.isPinnedKeepAlive)
            }
            targets.forEach { runtime.closeTab(it.id) }
            targets.size
        }

    override suspend fun goBack(tabId: String?): Boolean =
        withContext(Dispatchers.Main) {
            val id = resolveTabId(tabId) ?: return@withContext false
            runtime.webViewManager.goBack(id)
        }

    override suspend fun goForward(tabId: String?): Boolean =
        withContext(Dispatchers.Main) {
            val id = resolveTabId(tabId) ?: return@withContext false
            val wv = runtime.webViewManager.getWebView(id) ?: return@withContext false
            if (wv.canGoForward()) {
                wv.goForward()
                true
            } else {
                false
            }
        }

    override suspend fun reload(tabId: String?, bypassCache: Boolean): Boolean =
        withContext(Dispatchers.Main) {
            val id = resolveTabId(tabId) ?: return@withContext false
            runtime.webViewManager.reload(id, bypassCache = bypassCache)
            true
        }

    override suspend fun stopLoading(tabId: String?): Boolean =
        withContext(Dispatchers.Main) {
            val id = resolveTabId(tabId) ?: return@withContext false
            runtime.webViewManager.stopLoading(id)
            true
        }

    override suspend fun waitForLoad(tabId: String?, timeoutMs: Long): JSONObject {
        val targetId = resolveTabId(tabId)
            ?: return JSONObject().put("loaded", false).put("error", "No active tab")
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val tab = runtime.tabs.value.firstOrNull { it.id == targetId }
                ?: return JSONObject().put("loaded", false).put("error", "Tab closed")
            if (!tab.isLoading && tab.progress >= 100) {
                return JSONObject().apply {
                    put("loaded", true)
                    put("tabId", tab.id)
                    put("url", tab.url)
                    put("title", tab.title)
                }
            }
            delay(150)
        }
        val finalTab = runtime.tabs.value.firstOrNull { it.id == targetId }
        return JSONObject().apply {
            put("loaded", finalTab?.isLoading == false)
            put("timedOut", true)
            put("tabId", targetId)
            put("url", finalTab?.url.orEmpty())
            put("progress", finalTab?.progress ?: 0)
        }
    }

    override suspend fun captureScreenshot(
        tabId: String?,
        selector: String?,
        fullPage: Boolean,
        maxWidth: Int,
        quality: Int,
        format: String,
        annotateInteractive: Boolean
    ): ScreenshotCaptureResult {
        val id = resolveTabId(tabId)
            ?: return ScreenshotCaptureResult(ok = false, error = "No active tab")
        val tab = runtime.tabs.value.firstOrNull { it.id == id }
            ?: return ScreenshotCaptureResult(ok = false, error = "Tab not found")
        return runtime.webViewManager.captureTabScreenshot(
            tab = tab,
            selector = selector,
            fullPage = fullPage,
            maxWidth = maxWidth,
            quality = quality,
            format = format,
            annotateInteractive = annotateInteractive
        )
    }

    override suspend fun getViewportInfo(tabId: String?): String =
        CobaltWebInspector.getViewportInfo(activeWebViewFor(tabId))

    override suspend fun waitForSelector(
        tabId: String?,
        selector: String,
        timeoutMs: Long,
        visibleOnly: Boolean
    ): String {
        val id = ensureTabWebView(tabId) ?: return "{\"found\":false,\"error\":\"No active tab\"}"
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val res = runtime.webViewManager.querySelectorJson(id, selector, limit = 5, highlight = false)
            val obj = runCatching { JSONObject(res) }.getOrNull()
            val count = obj?.optInt("totalMatches", 0) ?: 0
            if (count > 0) {
                if (!visibleOnly) {
                    return JSONObject().put("found", true).put("matches", count).put("details", obj).toString(2)
                }
                val els = obj?.optJSONArray("elements")
                val hasVisible = els != null && (0 until els.length()).any { els.getJSONObject(it).optBoolean("visible") }
                if (hasVisible) {
                    return JSONObject().put("found", true).put("visible", true).put("matches", count).put("details", obj).toString(2)
                }
            }
            delay(200)
        }
        return JSONObject().put("found", false).put("timedOut", true).put("selector", selector).toString()
    }

    override suspend fun evalJs(tabId: String?, code: String): String {
        val id = ensureTabWebView(tabId) ?: return "{\"error\":\"No active tab\"}"
        return runtime.webViewManager.evaluateJsAwait(id, code)
    }

    override suspend fun getDom(tabId: String?, selector: String?, mode: String): String {
        val id = ensureTabWebView(tabId) ?: return ""
        val js = if (!selector.isNullOrBlank()) {
            val q = JSONObject.quote(selector)
            if (mode.equals("text", true)) {
                "(function(){var e=document.querySelector($q);return e?(e.innerText||e.textContent||''):'';})();"
            } else {
                "(function(){var e=document.querySelector($q);return e?e.outerHTML:'';})();"
            }
        } else {
            if (mode.equals("text", true)) {
                "document.body ? (document.body.innerText || '') : ''"
            } else {
                "document.documentElement ? document.documentElement.outerHTML : ''"
            }
        }
        return runtime.webViewManager.unquoteJsString(runtime.webViewManager.evaluateJsAwait(id, js))
    }

    override suspend fun querySelector(tabId: String?, selector: String, limit: Int, highlight: Boolean): String {
        val id = ensureTabWebView(tabId) ?: return "{\"error\":\"No active tab\"}"
        return runtime.webViewManager.querySelectorJson(id, selector, limit, highlight)
    }

    override suspend fun getAccessibilityTree(tabId: String?, maxNodes: Int): String =
        CobaltWebInspector.getAccessibilityTree(activeWebViewFor(tabId), maxNodes)

    override suspend fun getForms(tabId: String?): String =
        CobaltWebInspector.getForms(activeWebViewFor(tabId))

    override suspend fun fillForm(tabId: String?, fields: JSONObject, submitSelector: String?): String =
        CobaltWebInspector.fillForm(activeWebViewFor(tabId), fields, submitSelector)

    override suspend fun click(
        tabId: String?,
        selector: String?,
        markId: Int?,
        x: Float?,
        y: Float?,
        doubleClick: Boolean
    ): String {
        if (markId != null) {
            return CobaltWebInspector.clickByMarkOrTarget(activeWebViewFor(tabId), markId, doubleClick)
        }
        val id = ensureTabWebView(tabId) ?: return "{\"ok\":false,\"error\":\"No active tab\"}"
        val res = runtime.webViewManager.clickElement(id, selector, x, y)
        if (doubleClick && !selector.isNullOrBlank()) {
            val q = JSONObject.quote(selector)
            runtime.webViewManager.evaluateJsAwait(
                id,
                "(function(){var e=document.querySelector($q);if(e)e.dispatchEvent(new MouseEvent('dblclick',{bubbles:true}));})();"
            )
        }
        return res
    }

    override suspend fun hover(tabId: String?, selector: String): String =
        CobaltWebInspector.hoverElement(activeWebViewFor(tabId), selector)

    override suspend fun selectOption(
        tabId: String?,
        selector: String,
        value: String?,
        label: String?,
        index: Int?
    ): String = CobaltWebInspector.selectOption(activeWebViewFor(tabId), selector, value, label, index)

    override suspend fun pressKey(tabId: String?, key: String, selector: String?): String =
        CobaltWebInspector.pressKey(activeWebViewFor(tabId), key, selector)

    override suspend fun focusOrBlur(tabId: String?, selector: String, focus: Boolean): String =
        CobaltWebInspector.focusOrBlur(activeWebViewFor(tabId), selector, focus)

    override suspend fun type(tabId: String?, selector: String, text: String, submit: Boolean): String {
        val id = ensureTabWebView(tabId) ?: return "{\"ok\":false,\"error\":\"No active tab\"}"
        return runtime.webViewManager.typeIntoElement(id, selector, text, submit)
    }

    override suspend fun scroll(tabId: String?, dx: Int, dy: Int, selector: String?, position: String?): String {
        val id = ensureTabWebView(tabId) ?: return "{\"ok\":false,\"error\":\"No active tab\"}"
        return runtime.webViewManager.scrollPage(id, dx, dy, selector, position)
    }

    override suspend fun findInPage(tabId: String?, query: String, maxMatches: Int): String =
        CobaltWebInspector.findTextSnippets(activeWebViewFor(tabId), query, maxMatches)

    override suspend fun highlightElements(tabId: String?, selector: String, color: String): String =
        CobaltWebInspector.highlightElements(activeWebViewFor(tabId), selector, color)

    override suspend fun clearOverlays(tabId: String?): String =
        CobaltWebInspector.clearOverlays(activeWebViewFor(tabId))

    override suspend fun extractLinks(tabId: String?, filter: String?, limit: Int): String {
        val id = ensureTabWebView(tabId) ?: return "{\"count\":0,\"links\":[]}"
        return runtime.webViewManager.extractLinksJson(id, filter, limit)
    }

    override suspend fun extractTables(tabId: String?, maxTables: Int): String =
        CobaltWebInspector.extractTables(activeWebViewFor(tabId), maxTables)

    override suspend fun extractImages(tabId: String?, onlyBroken: Boolean, limit: Int): String =
        CobaltWebInspector.extractImages(activeWebViewFor(tabId), onlyBroken, limit)

    override suspend fun extractMedia(tabId: String?): String =
        CobaltWebInspector.extractMedia(activeWebViewFor(tabId))

    override suspend fun controlMedia(
        tabId: String?,
        action: String,
        selector: String?,
        seconds: Double?,
        rate: Double?
    ): String = CobaltWebInspector.controlMedia(activeWebViewFor(tabId), action, selector, seconds, rate)

    override suspend fun getArticleMarkdown(tabId: String?, maxChars: Int): String =
        CobaltWebInspector.getArticleMarkdown(activeWebViewFor(tabId), maxChars)

    override suspend fun getSelectionText(tabId: String?): String =
        CobaltWebInspector.getSelectionText(activeWebViewFor(tabId))

    override suspend fun getComputedStyles(tabId: String?, selector: String, properties: List<String>?): String =
        CobaltWebInspector.getComputedStyles(activeWebViewFor(tabId), selector, properties)

    override suspend fun injectCss(tabId: String?, css: String): String {
        val id = ensureTabWebView(tabId) ?: return "{\"ok\":false,\"error\":\"No active tab\"}"
        return runtime.webViewManager.injectCustomCss(id, css)
    }

    override suspend fun removeInjectedCss(tabId: String?): String =
        CobaltWebInspector.removeInjectedCss(activeWebViewFor(tabId))

    override suspend fun toggleTabFeature(tabId: String?, feature: String, enabled: Boolean?): JSONObject =
        withContext(Dispatchers.Main) {
            val id = resolveTabId(tabId) ?: return@withContext JSONObject().put("ok", false).put("error", "No active tab")
            val tab = runtime.tabs.value.firstOrNull { it.id == id }
                ?: return@withContext JSONObject().put("ok", false).put("error", "Tab not found")
            val profile = runtime.profiles.value.firstOrNull { it.id == tab.profileId }
            var newState = false
            when (feature.lowercase()) {
                "desktopmode", "desktop" -> {
                    newState = enabled ?: !tab.isDesktopMode
                    val upd = tab.copy(isDesktopMode = newState)
                    runtime.onTabUpdated(id) { upd }
                    runtime.webViewManager.applyProfileSettingsToTab(upd, profile)
                    runtime.webViewManager.reload(id)
                }
                "forcedark", "dark" -> {
                    newState = enabled ?: !tab.forceDark
                    val upd = tab.copy(forceDark = newState)
                    runtime.onTabUpdated(id) { upd }
                    runtime.webViewManager.applyProfileSettingsToTab(upd, profile)
                }
                "readermode", "reader" -> {
                    newState = enabled ?: !tab.isReaderMode
                    runtime.onTabUpdated(id) { it.copy(isReaderMode = newState) }
                    runtime.webViewManager.toggleReaderMode(id, newState)
                }
                "mute", "muted" -> {
                    newState = enabled ?: !tab.isMuted
                    runtime.onTabUpdated(id) { it.copy(isMuted = newState) }
                    runtime.webViewManager.applyMediaMute(id, newState)
                }
                "blockimages", "lite" -> {
                    newState = enabled ?: !tab.blockImages
                    val upd = tab.copy(blockImages = newState)
                    runtime.onTabUpdated(id) { upd }
                    runtime.webViewManager.applyProfileSettingsToTab(upd, profile)
                    runtime.webViewManager.reload(id)
                }
                "pin", "pinned" -> {
                    newState = enabled ?: !tab.isPinnedKeepAlive
                    runtime.onTabUpdated(id) { it.copy(isPinnedKeepAlive = newState) }
                }
                "wireframe" -> {
                    newState = enabled ?: true
                    runtime.webViewManager.toggleLayoutWireframe(id, newState)
                }
                else -> return@withContext JSONObject().put("ok", false).put("error", "Unknown feature: $feature")
            }
            JSONObject().put("ok", true).put("feature", feature).put("enabled", newState)
        }

    override suspend fun setTextZoom(tabId: String?, zoomPercent: Int): Boolean =
        withContext(Dispatchers.Main) {
            val id = resolveTabId(tabId) ?: return@withContext false
            val tab = runtime.tabs.value.firstOrNull { it.id == id } ?: return@withContext false
            val safeZoom = zoomPercent.coerceIn(60, 220)
            val upd = tab.copy(textZoom = safeZoom)
            runtime.onTabUpdated(id) { upd }
            val profile = runtime.profiles.value.firstOrNull { it.id == tab.profileId }
            runtime.webViewManager.applyProfileSettingsToTab(upd, profile)
            true
        }

    override fun getConsoleLogsJson(tabId: String?, level: String?, limit: Int): JSONArray {
        val id = resolveTabId(tabId) ?: return JSONArray()
        val raw = runtime.consoleLogs.value[id].orEmpty()
        val filtered = if (level.isNullOrBlank() || level.equals("ALL", true)) {
            raw
        } else {
            raw.filter { it.level.name.equals(level, true) }
        }
        val arr = JSONArray()
        filtered.takeLast(limit).forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("level", entry.level.name)
                    put("message", entry.message)
                    put("sourceId", entry.sourceId)
                    put("lineNumber", entry.lineNumber)
                    put("timestamp", entry.timestamp)
                }
            )
        }
        return arr
    }

    override fun getNetworkLogsJson(tabId: String?, onlyBlocked: Boolean, limit: Int, urlFilter: String?): JSONArray {
        val id = resolveTabId(tabId) ?: return JSONArray()
        val raw = runtime.networkLogs.value[id].orEmpty()
        val filtered = raw.filter { log ->
            (!onlyBlocked || log.wasBlocked) &&
                (urlFilter.isNullOrBlank() || log.url.contains(urlFilter, ignoreCase = true))
        }
        val arr = JSONArray()
        filtered.take(limit).forEach { log ->
            arr.put(
                JSONObject().apply {
                    put("method", log.method)
                    put("url", log.url)
                    put("isMainFrame", log.isMainFrame)
                    put("wasBlocked", log.wasBlocked)
                    put("headersSummary", log.headersSummary)
                    put("timestamp", log.timestamp)
                }
            )
        }
        return arr
    }

    override fun clearLogs(tabId: String?) {
        val id = resolveTabId(tabId) ?: return
        runtime.clearLogsForTab(id)
    }

    override suspend fun httpFetch(
        url: String,
        method: String,
        headers: JSONObject?,
        body: String?,
        maxChars: Int
    ): JSONObject = withContext(Dispatchers.IO) {
        val activeProf = runtime.activeProfile.value
        val proxy = activeProf?.let { runtime.getActiveProxyForProfile(it.id) }
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
        if (proxy != null && !proxy.protocol.equals("DOH_TUNNEL", ignoreCase = true)) {
            val pt = if (proxy.protocol.startsWith("SOCKS", true)) Proxy.Type.SOCKS else Proxy.Type.HTTP
            builder.proxy(Proxy(pt, InetSocketAddress(proxy.host, proxy.port)))
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", UserAgentPresets.resolve(activeProf?.userAgentPreset ?: UserAgentPresets.ANDROID_CHROME, activeProf?.customUserAgent.orEmpty(), false))
        headers?.keys()?.forEach { k ->
            reqBuilder.header(k, headers.optString(k))
        }
        val upperMethod = method.uppercase()
        val reqBody = if (upperMethod in listOf("POST", "PUT", "PATCH", "DELETE")) {
            (body ?: "").toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
        } else null
        reqBuilder.method(upperMethod, reqBody)

        val start = System.currentTimeMillis()
        builder.build().newCall(reqBuilder.build()).execute().use { resp ->
            val respHeaders = JSONObject()
            resp.headers.names().forEach { h -> respHeaders.put(h, resp.headers[h]) }
            val text = resp.body?.string().orEmpty()
            JSONObject().apply {
                put("status", resp.code)
                put("message", resp.message)
                put("finalUrl", resp.request.url.toString())
                put("elapsedMs", System.currentTimeMillis() - start)
                put("headers", respHeaders)
                put("bodyLength", text.length)
                put("body", text.take(maxChars))
            }
        }
    }

    override fun inspectSslJson(tabId: String?): JSONObject {
        val id = resolveTabId(tabId) ?: return JSONObject().put("error", "No active tab")
        val tab = runtime.tabs.value.firstOrNull { it.id == id }
            ?: return JSONObject().put("error", "Tab not found")
        val ssl = tab.sslInfo
        return JSONObject().apply {
            put("url", tab.url)
            put("isHttps", ssl?.isHttps ?: tab.url.startsWith("https://", true))
            put("issuedTo", ssl?.issuedTo.orEmpty())
            put("issuedBy", ssl?.issuedBy.orEmpty())
            put("validNotBefore", ssl?.validNotBefore.orEmpty())
            put("validNotAfter", ssl?.validNotAfter.orEmpty())
            put("hasError", ssl?.hasError ?: false)
        }
    }

    override suspend fun getStorageJson(tabId: String?, storageType: String): JSONArray {
        val id = ensureTabWebView(tabId) ?: return JSONArray()
        val safeType = if (storageType == "sessionStorage") "sessionStorage" else "localStorage"
        val js = "(function(){var s=window.$safeType;var out=[];for(var i=0;i<s.length;i++){var k=s.key(i);out.push({key:k,value:s.getItem(k)});}return JSON.stringify(out);})();"
        val raw = runtime.webViewManager.unquoteJsString(runtime.webViewManager.evaluateJsAwait(id, js))
        return runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
    }

    override suspend fun setStorageItem(tabId: String?, storageType: String, key: String, value: String?): Boolean {
        val id = ensureTabWebView(tabId) ?: return false
        val safeType = if (storageType == "sessionStorage") "sessionStorage" else "localStorage"
        withContext(Dispatchers.Main) {
            if (value == null) {
                runtime.webViewManager.deleteWebStorageItem(id, safeType, key)
            } else {
                runtime.webViewManager.setWebStorageItem(id, safeType, key, value)
            }
        }
        return true
    }

    override suspend fun clearStorage(tabId: String?, storageType: String): Boolean {
        val id = ensureTabWebView(tabId) ?: return false
        val safeType = if (storageType == "sessionStorage") "sessionStorage" else "localStorage"
        withContext(Dispatchers.Main) {
            runtime.webViewManager.clearWebStorage(id, safeType)
        }
        return true
    }

    override fun getCookiesJson(tabId: String?, url: String?): JSONArray {
        val targetTab = resolveTabId(tabId)?.let { tid -> runtime.tabs.value.firstOrNull { it.id == tid } }
        val profile = runtime.profiles.value.firstOrNull { it.id == (targetTab?.profileId ?: runtime.activeProfile.value?.id) }
            ?: return JSONArray()
        val targetUrl = url ?: targetTab?.url ?: return JSONArray()
        val arr = JSONArray()
        runtime.cookieSessionManager.getCookiesForUrl(profile.profileKey, targetUrl).forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("name", c.name)
                    put("value", c.value)
                    put("domain", c.domain)
                    put("path", c.path)
                    put("secure", c.secure)
                    put("httpOnly", c.httpOnly)
                }
            )
        }
        return arr
    }

    override fun setCookie(
        url: String?,
        name: String,
        value: String,
        domain: String?,
        path: String,
        secure: Boolean
    ): Boolean {
        val profile = runtime.activeProfile.value ?: return false
        val targetUrl = url ?: runtime.activeTab.value?.url ?: return false
        val resolvedDomain = domain ?: Uri.parse(targetUrl).host.orEmpty()
        runtime.cookieSessionManager.setCookie(
            profile.profileKey,
            targetUrl,
            CookieItem(name = name, value = value, domain = resolvedDomain, path = path, secure = secure, httpOnly = false)
        )
        return true
    }

    override fun deleteCookie(url: String?, name: String?): Boolean {
        val profile = runtime.activeProfile.value ?: return false
        val targetUrl = url ?: runtime.activeTab.value?.url ?: return false
        if (name.isNullOrBlank()) {
            runtime.cookieSessionManager.clearSiteData(profile.profileKey, targetUrl)
        } else {
            runtime.cookieSessionManager.deleteCookie(profile.profileKey, targetUrl, name)
        }
        return true
    }

    override suspend fun runPerformanceAudit(tabId: String?): String {
        val id = ensureTabWebView(tabId) ?: return "{\"error\":\"No active tab\"}"
        return runtime.webViewManager.runPerformanceAudit(id)
    }

    override suspend fun inspectPageTech(tabId: String?): String {
        val id = ensureTabWebView(tabId) ?: return "{\"error\":\"No active tab\"}"
        return runtime.webViewManager.inspectPageTechAndMeta(id)
    }

    override suspend fun listBookmarksJson(query: String?): JSONArray {
        val pid = runtime.activeProfile.value?.id ?: 1L
        val items = runtime.repository.bookmarksForProfile(pid).first()
        val arr = JSONArray()
        items.filter { b ->
            query.isNullOrBlank() || b.title.contains(query, true) || b.url.contains(query, true)
        }.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("profileId", b.profileId)
                put("title", b.title)
                put("url", b.url)
                put("folder", b.folder)
            })
        }
        return arr
    }

    override suspend fun addBookmark(url: String?, title: String?): JSONObject {
        val pid = runtime.activeProfile.value?.id ?: 1L
        val tab = runtime.activeTab.value
        val targetUrl = url ?: tab?.url ?: return JSONObject().put("ok", false).put("error", "No URL")
        val targetTitle = title ?: tab?.title ?: targetUrl
        runtime.repository.addBookmark(pid, targetTitle, targetUrl)
        return JSONObject().put("ok", true).put("url", targetUrl).put("title", targetTitle)
    }

    override suspend fun deleteBookmark(bookmarkId: Long): Boolean {
        runtime.repository.deleteBookmark(bookmarkId)
        return true
    }

    override suspend fun listHistoryJson(query: String?, limit: Int): JSONArray {
        val pid = runtime.activeProfile.value?.id ?: 1L
        val items = runtime.repository.historyForProfile(pid).first()
        val arr = JSONArray()
        items.filter { h ->
            query.isNullOrBlank() || h.title.contains(query, true) || h.url.contains(query, true)
        }.take(limit).forEach { h ->
            arr.put(JSONObject().apply {
                put("id", h.id)
                put("title", h.title)
                put("url", h.url)
                put("visitedAt", h.visitedAt)
            })
        }
        return arr
    }

    override suspend fun clearHistory(): Boolean {
        val pid = runtime.activeProfile.value?.id ?: return false
        runtime.repository.clearHistory(pid)
        return true
    }

    override fun listDownloadsJson(): JSONArray {
        val arr = JSONArray()
        runtime.downloads.value.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("fileName", d.fileName)
                put("url", d.url)
                put("status", d.status)
                put("downloadedBytes", d.downloadedBytes)
                put("totalBytes", d.totalBytes)
                put("localPath", d.localPath)
            })
        }
        return arr
    }

    override fun startDownload(url: String): Boolean {
        val prof = runtime.activeProfile.value ?: return false
        val proxy = prof.proxyId?.let { id -> runtime.proxies.value.firstOrNull { it.id == id } }
        val ua = UserAgentPresets.resolve(prof.userAgentPreset, prof.customUserAgent, false)
        runtime.downloadEngine.startDownload(
            profileId = prof.id,
            profileKey = prof.profileKey,
            url = url,
            userAgent = ua,
            contentDisposition = null,
            mimeType = null,
            proxy = proxy
        )
        return true
    }

    override fun listSessionsJson(): JSONArray {
        val arr = JSONArray()
        runtime.sessionSnapshots.value.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("profileId", s.profileId)
                put("createdAt", s.createdAt)
            })
        }
        return arr
    }

    override suspend fun saveSession(name: String?): JSONObject {
        val prof = runtime.activeProfile.value ?: return JSONObject().put("ok", false)
        val profileTabs = runtime.tabs.value.filter { it.profileId == prof.id }
        val tabsJson = runtime.cookieSessionManager.serializeTabs(
            profileTabs.map { TabSnapshotItem(it.title, it.url, it.isDesktopMode) }
        )
        val allCookies = profileTabs.flatMap {
            runtime.cookieSessionManager.getCookiesForUrl(prof.profileKey, it.url)
        }.distinctBy { "${it.domain}:${it.name}" }
        val snapName = name ?: "MCP_${prof.name}"
        val id = runtime.repository.saveSessionSnapshot(
            SessionSnapshotEntity(
                name = snapName,
                profileId = prof.id,
                tabsJson = tabsJson,
                cookiesJson = runtime.cookieSessionManager.exportCookiesAsJson(allCookies)
            )
        )
        return JSONObject().put("ok", true).put("sessionId", id).put("name", snapName).put("tabCount", profileTabs.size)
    }

    override suspend fun restoreSession(sessionId: Long): Boolean {
        val snap = runtime.sessionSnapshots.value.firstOrNull { it.id == sessionId } ?: return false
        withContext(Dispatchers.Main) { runtime.restoreSessionSnapshot(snap) }
        return true
    }

    override fun listProfilesJson(): JSONArray {
        val activeId = runtime.activeProfile.value?.id
        val arr = JSONArray()
        runtime.profiles.value.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("profileKey", p.profileKey)
                    put("isActive", p.id == activeId)
                    put("isIncognito", p.isIncognito)
                    put("proxyId", p.proxyId ?: JSONObject.NULL)
                    put("adBlockEnabled", p.adBlockEnabled)
                    put("fingerprintProtection", p.fingerprintProtection)
                    put("webRtcLeakGuard", p.webRtcLeakGuard)
                    put("userAgentPreset", p.userAgentPreset)
                }
            )
        }
        return arr
    }

    override suspend fun switchProfile(profileId: Long): Boolean =
        withContext(Dispatchers.Main) {
            val exists = runtime.profiles.value.any { it.id == profileId }
            if (exists) runtime.switchProfile(profileId)
            exists
        }

    override suspend fun createProfile(
        name: String,
        isIncognito: Boolean,
        adBlockEnabled: Boolean,
        fingerprintProtection: Boolean
    ): JSONObject {
        val entity = BrowserProfile(
            profileKey = if (isIncognito) "incog_${UUID.randomUUID().toString().take(8)}" else "prof_${UUID.randomUUID().toString().take(8)}",
            name = name,
            badgeGlyph = name.take(4).uppercase(),
            isIncognito = isIncognito,
            adBlockEnabled = adBlockEnabled,
            fingerprintProtection = fingerprintProtection
        )
        val newId = runtime.repository.saveProfile(entity)
        return JSONObject().put("ok", true).put("profileId", newId).put("name", name).put("isIncognito", isIncognito)
    }

    override fun listProxiesJson(): JSONArray {
        val activeProxyId = runtime.proxyStatus.value.activeProxy?.id
        val arr = JSONArray()
        runtime.proxies.value.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("protocol", p.protocol)
                    put("host", p.host)
                    put("port", p.port)
                    put("dohUrl", p.dohUrl)
                    put("isConnected", p.id == activeProxyId)
                    put("lastLatencyMs", p.lastLatencyMs ?: JSONObject.NULL)
                    put("lastExitIp", p.lastExitIp ?: JSONObject.NULL)
                }
            )
        }
        return arr
    }

    override suspend fun setProfileProxy(proxyId: Long?): Boolean =
        withContext(Dispatchers.Main) {
            runtime.assignProxyToActiveProfile(proxyId)
            true
        }

    override suspend fun testProxy(proxyId: Long): JSONObject {
        val proxy = runtime.proxies.value.firstOrNull { it.id == proxyId }
            ?: return JSONObject().put("success", false).put("error", "Proxy not found")
        val res = runtime.testProxy(proxy)
        return JSONObject().apply {
            put("proxyId", proxyId)
            put("name", proxy.name)
            put("success", res.success)
            put("latencyMs", res.latencyMs)
            put("exitIp", res.exitIp ?: "")
            put("message", res.message)
        }
    }

    override fun listExtensionsJson(): JSONArray {
        val arr = JSONArray()
        runtime.extensions.value.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("name", e.name)
                    put("version", e.version)
                    put("isEnabled", e.isEnabled)
                    put("runAt", e.runAt)
                    put("matchPatterns", e.matchPatterns)
                }
            )
        }
        return arr
    }

    override suspend fun runExtension(extensionId: Long, tabId: String?): Boolean =
        withContext(Dispatchers.Main) {
            val ext = runtime.extensions.value.firstOrNull { it.id == extensionId } ?: return@withContext false
            val id = resolveTabId(tabId) ?: return@withContext false
            runtime.webViewManager.runExtensionNow(id, ext)
            true
        }

    override suspend fun installUserscript(
        name: String?,
        scriptCode: String,
        cssCode: String?,
        matchPatterns: String?
    ): JSONObject {
        val parsed = if (scriptCode.contains("==UserScript==")) {
            UserscriptParser.parseUserScript(scriptCode).let { base ->
                base.copy(
                    name = name ?: base.name,
                    cssCode = cssCode ?: base.cssCode,
                    matchPatterns = matchPatterns ?: base.matchPatterns
                )
            }
        } else {
            ExtensionEntity(
                name = name ?: "MCP Script",
                scriptCode = scriptCode,
                cssCode = cssCode.orEmpty(),
                matchPatterns = matchPatterns ?: "*://*/*"
            )
        }
        val id = runtime.repository.saveExtension(parsed)
        return JSONObject().put("ok", true).put("extensionId", id).put("name", parsed.name)
    }

    override fun getMemoryStatusJson(): JSONObject {
        runtime.refreshMemoryTelemetry()
        val mem = runtime.memoryTelemetry.value
        val storage = runtime.storageFootprint.value
        val tabs = runtime.tabs.value
        val mcp = runtime.mcpState.value
        return JSONObject().apply {
            put("processPssMb", mem.processPssMb)
            put("javaHeapUsedMb", mem.javaHeapUsedMb)
            put("javaHeapMaxMb", mem.javaHeapMaxMb)
            put("nativeHeapMb", mem.nativeHeapMb)
            put("systemAvailMb", mem.systemAvailMb)
            put("totalTabs", tabs.size)
            put("liveWebViews", runtime.webViewManager.liveWebViewCount())
            put("hibernatedTabs", tabs.count { it.isHibernated })
            put("storageTotalMb", String.format("%.2f", storage.totalDataMb))
            put("storageCacheMb", String.format("%.2f", storage.cacheMb))
            put("storageWebViewMb", String.format("%.2f", storage.webViewMb))
            put("mcpPort", mcp.port)
            put("mcpRequests", mcp.totalRequests)
            put("proxyActive", runtime.proxyStatus.value.activeProxy?.name ?: "DIRECT")
        }
    }

    override suspend fun hibernateIdle(forceAllNonActive: Boolean): Int =
        withContext(Dispatchers.Main) {
            val before = runtime.webViewManager.liveWebViewCount()
            runtime.hibernateIdleTabs(forceAllNonActive = forceAllNonActive)
            val after = runtime.webViewManager.liveWebViewCount()
            (before - after).coerceAtLeast(0)
        }

    override suspend fun purgeCacheAndStorage(): Long = runtime.purgeStorageAndCacheNow()

    override fun sendNotification(title: String, body: String, tabId: String?): Boolean {
        val url = resolveTabId(tabId)?.let { tid -> runtime.tabs.value.firstOrNull { it.id == tid }?.url }
        runtime.postAgentNotification(title, body, url)
        return true
    }

    override suspend fun detectChallenge(tabId: String?): String =
        withContext(Dispatchers.Main) {
            val id = resolveTabId(tabId) ?: return@withContext "{\"error\":\"No active tab\"}"
            val tab = runtime.tabs.value.firstOrNull { it.id == id } ?: return@withContext "{\"error\":\"Tab not found\"}"
            val wv = runtime.webViewManager.getOrCreateWebView(tab)
            CobaltWebInspector.detectChallenge(wv)
        }

    override suspend fun setCompatibilityMode(tabId: String?, enabled: Boolean, reload: Boolean): Boolean =
        withContext(Dispatchers.Main) {
            val id = resolveTabId(tabId) ?: return@withContext false
            runtime.toggleCompatibilityModeForTab(id, enabled = enabled, reload = reload)
            true
        }

    override suspend fun requestHumanVerification(
        tabId: String?,
        message: String?,
        enableCompatibilityMode: Boolean,
        waitForResolution: Boolean,
        timeoutMs: Long
    ): JSONObject {
        val id = resolveTabId(tabId)
            ?: return JSONObject().put("ok", false).put("error", "No active tab")
        val promptText = message ?: "Please complete the interactive verification check on this page."

        withContext(Dispatchers.Main) {
            runtime.selectTab(id)
            val currentTab = runtime.tabs.value.firstOrNull { it.id == id }
            if (enableCompatibilityMode && currentTab != null && !currentTab.compatibilityMode) {
                runtime.toggleCompatibilityModeForTab(id, enabled = true, reload = true)
            }
            runtime.setTabVerificationPrompt(id, promptText)
            val tabUrl = runtime.tabs.value.firstOrNull { it.id == id }?.url
            runtime.postAgentNotification("Verification Needed", promptText, tabUrl)
        }

        if (!waitForResolution) {
            return JSONObject().apply {
                put("ok", true)
                put("tabId", id)
                put("status", "awaiting_human")
                put("compatibilityModeEnabled", enableCompatibilityMode)
                put("message", promptText)
                put("nextStep", "Wait for the human user to complete verification, then call devtools_detect_challenge or devtools_screenshot.")
            }
        }

        val deadline = System.currentTimeMillis() + timeoutMs
        var lastStatus = "awaiting_human"
        while (System.currentTimeMillis() < deadline) {
            kotlinx.coroutines.delay(1500)
            val raw = detectChallenge(id)
            val parsed = runCatching { JSONObject(raw) }.getOrNull()
            lastStatus = parsed?.optString("status", "unknown") ?: "unknown"
            if (lastStatus == "solved" || lastStatus == "none") {
                withContext(Dispatchers.Main) {
                    runtime.setTabVerificationPrompt(id, null)
                }
                return JSONObject().apply {
                    put("ok", true)
                    put("tabId", id)
                    put("status", lastStatus)
                    put("challenge", parsed ?: raw)
                }
            }
        }

        return JSONObject().apply {
            put("ok", false)
            put("tabId", id)
            put("status", "timeout")
            put("lastChallengeStatus", lastStatus)
            put("guidance", "Timed out waiting for human verification. If the embedded WebView still blocks the widget iframe, call browser_open_external_browser.")
        }
    }

    override fun openExternalBrowser(tabId: String?, url: String?): Boolean {
        val targetUrl = url ?: resolveTabId(tabId)?.let { tid ->
            runtime.tabs.value.firstOrNull { it.id == tid }?.url
        } ?: return false
        return runtime.openUrlInExternalBrowser(targetUrl)
    }

    private fun resolveInputUrl(rawInput: String, profileId: Long?): String {
        val input = rawInput.trim()
        val profile = profileId?.let { id -> runtime.profiles.value.firstOrNull { it.id == id } }
            ?: runtime.activeProfile.value
        return when {
            input.equals("cobalt://home", ignoreCase = true) ||
                input.equals("about:blank", ignoreCase = true) -> "cobalt://home"
            input.startsWith("http://", ignoreCase = true) ||
                input.startsWith("https://", ignoreCase = true) ||
                input.startsWith("about:", ignoreCase = true) ||
                input.startsWith("javascript:", ignoreCase = true) -> input
            !input.contains(" ") && input.contains(".") -> "https://$input"
            else -> SearchEngines.buildQueryUrl(
                engine = profile?.searchEngine ?: SearchEngines.GOOGLE,
                customTemplate = profile?.customSearchUrl.orEmpty(),
                query = input
            )
        }
    }
}
