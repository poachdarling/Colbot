package com.example.engine

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import com.example.data.local.BrowserPreferences
import com.example.data.local.BrowserUiSettings
import com.example.data.local.CobaltDatabase
import com.example.data.local.CraftRepository
import com.example.data.local.ThemeMode
import com.example.data.model.BookmarkEntity
import com.example.data.model.BrowserProfile
import com.example.data.model.CraftChecklistEntity
import com.example.data.model.CraftEvidenceEntity
import com.example.data.model.CraftEvidenceKinds
import com.example.data.model.CraftProjectEntity
import com.example.data.model.DownloadEntity
import com.example.data.model.ExtensionEntity
import com.example.data.model.HistoryEntity
import com.example.data.model.ProxyConfigEntity
import com.example.data.model.SearchEngines
import com.example.data.model.SessionSnapshotEntity
import com.example.data.repository.BrowserRepository
import com.example.engine.craft.CraftBlueprintJs
import com.example.engine.craft.CraftStudioEngine
import com.example.widget.CobaltSearchWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class CobaltRuntime private constructor(private val appContext: Context) : WebViewCallbacks {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val database = CobaltDatabase.getInstance(appContext)
    private val preferences = BrowserPreferences(appContext)
    val repository = BrowserRepository(database, preferences)
    val craftRepository = CraftRepository(
        context = appContext,
        projectDao = database.craftProjectDao(),
        evidenceDao = database.craftEvidenceDao(),
        checklistDao = database.craftChecklistDao()
    )
    val proxyEngine = ProxyEngine()
    val cookieSessionManager = CookieSessionManager()
    val downloadEngine = CobaltDownloadEngine(appContext, repository, cookieSessionManager)
    val webViewManager = CobaltWebViewManager(appContext, repository, cookieSessionManager, this)

    val uiSettings: StateFlow<BrowserUiSettings> = repository.uiSettings
        .stateIn(scope, SharingStarted.Eagerly, BrowserUiSettings())

    val profiles: StateFlow<List<BrowserProfile>> = repository.profiles
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val proxies: StateFlow<List<ProxyConfigEntity>> = repository.proxies
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val extensions: StateFlow<List<ExtensionEntity>> = repository.extensions
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val sessionSnapshots: StateFlow<List<SessionSnapshotEntity>> = repository.sessionSnapshots
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = repository.downloads
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val activeProfile: StateFlow<BrowserProfile?> = combine(profiles, uiSettings) { list, settings ->
        list.firstOrNull { it.id == settings.activeProfileId } ?: list.firstOrNull()
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val bookmarks: Flow<List<BookmarkEntity>> = activeProfile.flatMapLatest { profile ->
        if (profile == null) repository.allBookmarks else repository.bookmarksForProfile(profile.id)
    }

    val history: Flow<List<HistoryEntity>> = activeProfile.flatMapLatest { profile ->
        repository.historyForProfile(profile?.id ?: 1L)
    }

    val proxyStatus: StateFlow<ProxyStatusState> = proxyEngine.status

    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    val activeTab: StateFlow<BrowserTab?> = combine(_tabs, _activeTabId) { tabList, id ->
        tabList.firstOrNull { it.id == id } ?: tabList.firstOrNull()
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private val _consoleLogs = MutableStateFlow<Map<String, List<ConsoleEntry>>>(emptyMap())
    val consoleLogs: StateFlow<Map<String, List<ConsoleEntry>>> = _consoleLogs.asStateFlow()

    private val _networkLogs = MutableStateFlow<Map<String, List<NetworkRequestLog>>>(emptyMap())
    val networkLogs: StateFlow<Map<String, List<NetworkRequestLog>>> = _networkLogs.asStateFlow()

    private val _activeDialog = MutableStateFlow<WebDialogRequest?>(null)
    val activeDialog: StateFlow<WebDialogRequest?> = _activeDialog.asStateFlow()

    private val _fullscreenView = MutableStateFlow<Pair<View, WebChromeClient.CustomViewCallback>?>(null)
    val fullscreenView: StateFlow<Pair<View, WebChromeClient.CustomViewCallback>?> = _fullscreenView.asStateFlow()

    private val _findInPageVisible = MutableStateFlow(false)
    val findInPageVisible: StateFlow<Boolean> = _findInPageVisible.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isSyncingProxies = MutableStateFlow(false)
    val isSyncingProxies: StateFlow<Boolean> = _isSyncingProxies.asStateFlow()

    private val _memoryTelemetry = MutableStateFlow(CobaltEngineBridge.readMemoryTelemetry(appContext))
    val memoryTelemetry: StateFlow<MemoryTelemetry> = _memoryTelemetry.asStateFlow()

    private val _storageFootprint = MutableStateFlow(CobaltEngineBridge.readStorageFootprint(appContext))
    val storageFootprint: StateFlow<StorageFootprint> = _storageFootprint.asStateFlow()

    private val mcpBridge: McpHostBridge = CobaltMcpBridge(this)
    val mcpServer: CobaltMcpServer = CobaltMcpServer(mcpBridge, craftRepository)
    val mcpState: StateFlow<McpServerState> get() = mcpServer.state

    val craftProjects: StateFlow<List<CraftProjectEntity>> = craftRepository.observeProjects()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val backgroundEngineStatus: StateFlow<BackgroundEngineStatus> = CobaltEngineBridge.status

    @Volatile
    var pendingFileCallback: ValueCallback<Array<Uri>>? = null

    @Volatile
    var pendingFileRequestCallback: ((Array<String>, Boolean) -> Unit)? = null

    @Volatile
    private var workspaceRestored = false

    private var persistJob: Job? = null

    init {
        CobaltEngineBridge.onTrimRamRequested = {
            scope.launch(Dispatchers.Main) {
                hibernateIdleTabs(forceAllNonActive = true)
            }
        }
        CobaltEngineBridge.onCreateBackgroundTabRequested = { url ->
            scope.launch(Dispatchers.Main) {
                openNewTab(url = url, inBackground = true)
            }
        }
        CobaltEngineBridge.onBackgroundModeStopped = {
            scope.launch { repository.setBackgroundEngineEnabled(false) }
        }
        CobaltEngineBridge.onSaveWorkspaceRequested = {
            persistWorkspaceNow(saveBundles = true)
        }
        CobaltEngineBridge.onToggleMcpRequested = {
            scope.launch {
                val next = !mcpServer.state.value.isRunning
                setMcpServerEnabled(next)
            }
        }

        scope.launch(Dispatchers.IO) {
            val reclaimed = CobaltEngineBridge.purgeLegacyArtifacts(appContext)
            _storageFootprint.value = CobaltEngineBridge.readStorageFootprint(appContext)
            if (reclaimed > 1024L * 1024L) {
                withContext(Dispatchers.Main) {
                    showBanner("Cleaned ${reclaimed / (1024L * 1024L)} MB leftover files")
                }
            }
        }

        scope.launch {
            mcpServer.state.collect {
                CobaltSearchWidgetProvider.updateAll(appContext)
            }
        }

        scope.launch {
            val currentPrefs = repository.uiSettings.first()
            if (currentPrefs.mcpServerEnabled) {
                mcpServer.start(
                    port = currentPrefs.mcpServerPort,
                    allowLan = currentPrefs.mcpAllowLan
                )
            }
            if (currentPrefs.backgroundEngineEnabled) {
                runCatching { CobaltBackgroundService.start(appContext) }
            }
            val seededProfiles = repository.ensureSeeded()
            val savedJson = repository.liveWorkspaceJson.first()
            val (savedActiveId, savedTabs) = if (!savedJson.isNullOrBlank()) {
                deserializeWorkspace(savedJson)
            } else {
                null to emptyList()
            }

            if (savedTabs.isNotEmpty()) {
                val chosenActiveId = _activeTabId.value ?: savedActiveId ?: savedTabs.last().id
                val restoredTabs = if (currentPrefs.ultraLowRamMode) {
                    savedTabs.map { tab ->
                        if (tab.id != chosenActiveId && !tab.isPinnedKeepAlive) {
                            tab.copy(isHibernated = true, isLoading = false)
                        } else {
                            tab.copy(isHibernated = false, isLoading = false)
                        }
                    }
                } else {
                    savedTabs.map { it.copy(isLoading = false) }
                }
                val alreadyAdded = _tabs.value
                _tabs.value = if (alreadyAdded.isEmpty()) {
                    restoredTabs
                } else {
                    val restoredIds = restoredTabs.map { it.id }.toSet()
                    restoredTabs + alreadyAdded.filterNot { it.id in restoredIds }
                }
                _activeTabId.value = chosenActiveId
                val activeProfId = _tabs.value.firstOrNull { it.id == chosenActiveId }?.profileId
                    ?: currentPrefs.activeProfileId
                val targetProf = seededProfiles.firstOrNull { it.id == activeProfId } ?: seededProfiles.firstOrNull()
                if (targetProf != null) {
                    applyProxyForProfile(targetProf)
                }
            } else if (_tabs.value.isEmpty()) {
                val initialProfile = seededProfiles.firstOrNull { it.id == currentPrefs.activeProfileId }
                    ?: seededProfiles.firstOrNull()
                if (initialProfile != null) {
                    applyProxyForProfile(initialProfile)
                    openNewTab(initialProfile.homeUrl, initialProfile.id, inBackground = false)
                }
            }
            workspaceRestored = true
            syncBridgeSnapshot()
        }

        scope.launch {
            while (isActive) {
                refreshMemoryTelemetry()
                delay(4000)
            }
        }
    }

    fun attachActivity(activityContext: Context) {
        webViewManager.attachActivityContext(activityContext)
    }

    fun detachActivityHost() {
        persistWorkspaceNow(saveBundles = true)
        webViewManager.detachHostViews()
    }

    fun persistWorkspaceNow(saveBundles: Boolean = true) {
        if (!workspaceRestored) return
        val currentTabs = _tabs.value
        val currentActive = _activeTabId.value
        if (currentTabs.isEmpty()) return
        if (saveBundles) {
            runCatching { webViewManager.persistLiveStatesToDisk() }
        }
        val payload = serializeWorkspace(currentTabs, currentActive)
        scope.launch(Dispatchers.IO) {
            repository.setLiveWorkspaceJson(payload)
        }
    }

    private fun scheduleWorkspacePersist() {
        if (!workspaceRestored) return
        persistJob?.cancel()
        persistJob = scope.launch {
            delay(450)
            persistWorkspaceNow(saveBundles = false)
        }
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun switchProfile(profileId: Long) {
        scope.launch {
            repository.setActiveProfileId(profileId)
            val profile = profiles.value.firstOrNull { it.id == profileId } ?: repository.getProfileById(profileId)
            if (profile != null) {
                applyProxyForProfile(profile)
                val existingTab = _tabs.value
                    .filter { it.profileId == profileId }
                    .maxByOrNull { it.lastActiveAt }
                if (existingTab != null) {
                    selectTab(existingTab.id)
                } else {
                    openNewTab(profile.homeUrl, profileId, inBackground = false)
                }
                showBanner("Profile: ${profile.name} (tabs preserved)")
            }
        }
    }

    private suspend fun applyProxyForProfile(profile: BrowserProfile) {
        val proxy = profile.proxyId?.let { id ->
            proxies.value.firstOrNull { it.id == id } ?: repository.getProxyById(id)
        }
        proxyEngine.applyProxy(proxy)
    }

    fun openNewTab(url: String? = null, profileId: Long? = null, inBackground: Boolean = false): String {
        val targetProfile = profileId?.let { id -> profiles.value.firstOrNull { it.id == id } }
            ?: activeProfile.value
        val pid = targetProfile?.id ?: 1L
        val targetUrl = url ?: "cobalt://home"
        val tab = BrowserTab(
            id = UUID.randomUUID().toString(),
            profileId = pid,
            url = targetUrl,
            title = when (targetUrl) {
                "cobalt://home", "about:blank" -> "New Tab"
                else -> targetUrl
            },
            isDesktopMode = targetProfile?.desktopModeDefault ?: false,
            isIncognito = targetProfile?.isIncognito ?: false
        )
        _tabs.update { it + tab }
        if (!inBackground || _activeTabId.value == null) {
            _activeTabId.value = tab.id
            webViewManager.setTabPriority(tab.id)
        }
        enforceLiveWebViewCap(_activeTabId.value)
        syncBridgeSnapshot()
        scheduleWorkspacePersist()
        return tab.id
    }

    fun selectTab(tabId: String) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        _activeTabId.value = tab.id
        onTabUpdated(tabId) { it.copy(lastActiveAt = System.currentTimeMillis(), isHibernated = false) }
        webViewManager.setTabPriority(tab.id)
        enforceLiveWebViewCap(tab.id)
        syncBridgeSnapshot()
        scheduleWorkspacePersist()
        if (tab.profileId != activeProfile.value?.id) {
            scope.launch {
                repository.setActiveProfileId(tab.profileId)
                profiles.value.firstOrNull { it.id == tab.profileId }?.let { applyProxyForProfile(it) }
            }
        }
    }

    fun closeTab(tabId: String) {
        val current = _tabs.value
        val remaining = current.filterNot { it.id == tabId }
        webViewManager.destroyTab(tabId)
        _consoleLogs.update { it - tabId }
        _networkLogs.update { it - tabId }

        if (remaining.isEmpty()) {
            _tabs.value = emptyList()
            _activeTabId.value = null
            openNewTab(activeProfile.value?.homeUrl, activeProfile.value?.id, false)
        } else {
            _tabs.value = remaining
            if (_activeTabId.value == tabId) {
                val pid = activeProfile.value?.id
                val preferred = remaining.lastOrNull { it.profileId == pid } ?: remaining.last()
                _activeTabId.value = preferred.id
                webViewManager.setTabPriority(preferred.id)
            }
            scheduleWorkspacePersist()
        }
        syncBridgeSnapshot()
    }

    fun navigateToInput(rawInput: String) {
        val tab = activeTab.value ?: return
        navigateTab(tab.id, rawInput)
    }

    fun navigateTab(tabId: String, rawInput: String): String {
        val input = rawInput.trim()
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return input
        if (input.isEmpty()) return tab.url
        val profile = profiles.value.firstOrNull { it.id == tab.profileId }

        val finalUrl = when {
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
        val wasCrashed = tab.rendererError != null
        onTabUpdated(tab.id) {
            it.copy(
                url = finalUrl,
                title = if (finalUrl == "cobalt://home") "New Tab" else it.title,
                isLoading = finalUrl != "cobalt://home",
                rendererError = null,
                rendererCrashCount = 0,
                rendererVersion = if (wasCrashed) it.rendererVersion + 1 else it.rendererVersion
            )
        }
        if (!wasCrashed && finalUrl != "cobalt://home") {
            webViewManager.getOrCreateWebView(tab.copy(url = finalUrl))
            webViewManager.loadUrl(tab.id, finalUrl)
        }
        scheduleWorkspacePersist()
        return finalUrl
    }

    fun recoverCrashedTab(tabId: String, safeMode: Boolean = false, resetToBlank: Boolean = false) {
        webViewManager.destroyTab(tabId)
        onTabUpdated(tabId) {
            it.copy(
                url = if (resetToBlank) "about:blank" else it.url,
                title = if (resetToBlank) "New Tab" else it.title,
                safeMode = safeMode,
                useSoftwareRendering = safeMode || it.useSoftwareRendering,
                rendererError = null,
                rendererCrashCount = 0,
                rendererVersion = it.rendererVersion + 1,
                isLoading = !resetToBlank
            )
        }
        if (safeMode) {
            showBanner("Reloading tab in Safe Mode (software rendering, no scripts)")
        }
        scheduleWorkspacePersist()
    }

    fun toggleDesktopModeForActiveTab() {
        val tab = activeTab.value ?: return
        val updated = tab.copy(isDesktopMode = !tab.isDesktopMode)
        onTabUpdated(tab.id) { updated }
        val profile = profiles.value.firstOrNull { it.id == tab.profileId }
        webViewManager.applyProfileSettingsToTab(updated, profile)
        webViewManager.reload(tab.id)
        scheduleWorkspacePersist()
        showBanner(if (updated.isDesktopMode) "Desktop site enabled" else "Mobile site enabled")
    }

    fun goBackOrClose(): Boolean {
        val tab = activeTab.value ?: return false
        return webViewManager.goBack(tab.id)
    }

    fun goForward() {
        activeTab.value?.let { webViewManager.goForward(it.id) }
    }

    fun reloadOrStop() {
        val tab = activeTab.value ?: return
        if (tab.isLoading) webViewManager.stopLoading(tab.id) else webViewManager.reload(tab.id)
    }

    fun setFindInPageVisible(visible: Boolean) {
        _findInPageVisible.value = visible
        if (!visible) {
            activeTab.value?.let { webViewManager.findInPage(it.id, "") }
        }
    }

    fun findInPage(query: String) {
        activeTab.value?.let { webViewManager.findInPage(it.id, query) }
    }

    fun findNext(forward: Boolean) {
        activeTab.value?.let { webViewManager.findNext(it.id, forward) }
    }

    // Profiles CRUD
    fun saveProfile(profile: BrowserProfile) {
        scope.launch {
            val id = repository.saveProfile(profile)
            val saved = profile.copy(id = id)
            _tabs.value.filter { it.profileId == id }.forEach { tab ->
                webViewManager.applyProfileSettingsToTab(tab, saved)
            }
            if (activeProfile.value?.id == id) {
                applyProxyForProfile(saved)
            }
            showBanner("Profile '${saved.name}' saved")
        }
    }

    fun deleteProfile(profile: BrowserProfile) {
        if (profiles.value.size <= 1) {
            showBanner("At least one profile must remain")
            return
        }
        scope.launch {
            _tabs.value.filter { it.profileId == profile.id }.forEach { webViewManager.destroyTab(it.id) }
            _tabs.value = _tabs.value.filterNot { it.profileId == profile.id }
            repository.deleteProfile(profile.id)
            val next = profiles.value.firstOrNull { it.id != profile.id }
            if (next != null && activeProfile.value?.id == profile.id) {
                switchProfile(next.id)
            }
            scheduleWorkspacePersist()
            showBanner("Deleted profile '${profile.name}'")
        }
    }

    // Proxy CRUD & Testing
    fun saveProxy(proxy: ProxyConfigEntity) {
        scope.launch {
            val id = repository.saveProxy(proxy)
            if (activeProfile.value?.proxyId == id) {
                proxyEngine.applyProxy(proxy.copy(id = id))
            }
            showBanner("Proxy '${proxy.name}' saved")
        }
    }

    fun deleteProxy(proxy: ProxyConfigEntity) {
        scope.launch {
            profiles.value.filter { it.proxyId == proxy.id }.forEach { p ->
                repository.saveProfile(p.copy(proxyId = null))
            }
            if (activeProfile.value?.proxyId == proxy.id) {
                proxyEngine.applyProxy(null)
            }
            repository.deleteProxy(proxy.id)
            showBanner("Proxy '${proxy.name}' deleted")
        }
    }

    fun assignProxyToActiveProfile(proxyId: Long?) {
        val current = activeProfile.value ?: return
        scope.launch {
            val updated = current.copy(proxyId = proxyId)
            repository.saveProfile(updated)
            applyProxyForProfile(updated)
            val proxyName = proxyId?.let { id -> proxies.value.firstOrNull { it.id == id }?.name } ?: "Direct (No Proxy)"
            showBanner("Proxy set to $proxyName")
        }
    }

    suspend fun testProxy(proxy: ProxyConfigEntity): ProxyTestResult {
        val result = proxyEngine.testProxy(proxy)
        if (proxy.id != 0L) {
            repository.saveProxy(
                proxy.copy(
                    lastLatencyMs = result.latencyMs,
                    lastExitIp = result.exitIp ?: proxy.lastExitIp
                )
            )
        }
        return result
    }

    fun importBulkProxies(raw: String) {
        val parsed = proxyEngine.parseProxyLines(raw)
        if (parsed.isEmpty()) {
            showBanner("No valid proxies found (use host:port or scheme://user:pass@host:port)")
            return
        }
        scope.launch {
            parsed.forEach { repository.saveProxy(it) }
            showBanner("Imported ${parsed.size} proxies")
        }
    }

    fun syncLivePublicProxies(protocolFilter: String = "ALL", autoConnectFastest: Boolean = false) {
        if (_isSyncingProxies.value) return
        scope.launch {
            _isSyncingProxies.value = true
            try {
                val verified = proxyEngine.fetchAndVerifyPublicProxies(protocolFilter = protocolFilter, maxCandidates = 24)
                val existing = repository.getAllProxies()
                var added = 0
                var fastestId: Long? = null
                var fastestLatency = Long.MAX_VALUE

                for (node in verified) {
                    val match = existing.firstOrNull {
                        it.host == node.host && it.port == node.port && it.protocol == node.protocol
                    }
                    val savedId = if (match != null) {
                        repository.saveProxy(
                            match.copy(
                                lastLatencyMs = node.lastLatencyMs,
                                lastExitIp = node.lastExitIp
                            )
                        )
                    } else {
                        added++
                        repository.saveProxy(node)
                    }
                    val lat = node.lastLatencyMs ?: Long.MAX_VALUE
                    if (lat < fastestLatency) {
                        fastestLatency = lat
                        fastestId = savedId
                    }
                }

                if (autoConnectFastest && fastestId != null) {
                    assignProxyToActiveProfile(fastestId)
                } else if (verified.isNotEmpty()) {
                    showBanner("Verified ${verified.size} live proxies ($added new)")
                } else {
                    showBanner("No public proxies responded; built-in DoH tunnels are ready")
                }
            } finally {
                _isSyncingProxies.value = false
            }
        }
    }

    fun autoConnectFastestProxy() {
        if (_isSyncingProxies.value) return
        scope.launch {
            _isSyncingProxies.value = true
            try {
                val all = repository.getAllProxies()
                var bestProxy: ProxyConfigEntity? = null
                var bestLatency = Long.MAX_VALUE
                for (proxy in all) {
                    val res = testProxy(proxy)
                    if (res.success && res.latencyMs < bestLatency) {
                        bestLatency = res.latencyMs
                        bestProxy = proxy
                    }
                }
                if (bestProxy != null) {
                    assignProxyToActiveProfile(bestProxy.id)
                } else {
                    showBanner("No saved proxy responded to probe")
                }
            } finally {
                _isSyncingProxies.value = false
            }
        }
    }

    // Extensions CRUD & Runtime
    fun toggleExtension(ext: ExtensionEntity) {
        scope.launch {
            val updated = ext.copy(isEnabled = !ext.isEnabled, updatedAt = System.currentTimeMillis())
            repository.saveExtension(updated)
            refreshExtensionsOnLiveTabs()
        }
    }

    fun saveExtension(ext: ExtensionEntity) {
        scope.launch {
            repository.saveExtension(ext.copy(updatedAt = System.currentTimeMillis()))
            refreshExtensionsOnLiveTabs()
            showBanner("Extension '${ext.name}' saved")
        }
    }

    fun deleteExtension(ext: ExtensionEntity) {
        scope.launch {
            repository.deleteExtension(ext.id)
            refreshExtensionsOnLiveTabs()
            showBanner("Extension '${ext.name}' deleted")
        }
    }

    fun importUserscriptSource(source: String) {
        val parsed = UserscriptParser.parseUserScript(source)
        scope.launch {
            repository.saveExtension(parsed)
            refreshExtensionsOnLiveTabs()
            showBanner("Installed userscript '${parsed.name}'")
        }
    }

    suspend fun installUserscriptFromUrl(url: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val client = OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder().url(url).build()
            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            if (body.isBlank()) error("Empty script file")
            val parsed = UserscriptParser.parseUserScript(body)
            repository.saveExtension(parsed)
            withContext(Dispatchers.Main) { refreshExtensionsOnLiveTabs() }
            parsed.name
        }
    }

    fun runExtensionOnActiveTab(ext: ExtensionEntity) {
        val tab = activeTab.value ?: return
        webViewManager.runExtensionNow(tab.id, ext)
        showBanner("Executed '${ext.name}' on current tab")
    }

    private fun refreshExtensionsOnLiveTabs() {
        _tabs.value.forEach { tab ->
            val profile = profiles.value.firstOrNull { it.id == tab.profileId }
            webViewManager.applyProfileSettingsToTab(tab, profile)
        }
    }

    // Bookmarks & History
    fun toggleBookmarkForCurrentTab() {
        val tab = activeTab.value ?: return
        val pid = tab.profileId
        scope.launch {
            val isCurrentlyBookmarked = repository.bookmarksForProfile(pid).first().any { it.url == tab.url }
            if (isCurrentlyBookmarked) {
                repository.removeBookmarkByUrl(pid, tab.url)
                showBanner("Bookmark removed")
            } else {
                repository.addBookmark(pid, tab.title, tab.url)
                showBanner("Bookmarked '${tab.title.take(28)}'")
            }
        }
    }

    fun deleteBookmark(id: Long) {
        scope.launch { repository.deleteBookmark(id) }
    }

    fun clearHistoryForActiveProfile() {
        val pid = activeProfile.value?.id ?: return
        scope.launch {
            repository.clearHistory(pid)
            showBanner("Profile history cleared")
        }
    }

    // Cookies & Session Snapshots
    fun getCookiesForCurrentTab(): List<CookieItem> {
        val tab = activeTab.value ?: return emptyList()
        val profile = profiles.value.firstOrNull { it.id == tab.profileId } ?: return emptyList()
        return cookieSessionManager.getCookiesForUrl(profile.profileKey, tab.url)
    }

    fun getCookiesForUrl(url: String): List<CookieItem> {
        val profile = activeProfile.value ?: return emptyList()
        return cookieSessionManager.getCookiesForUrl(profile.profileKey, url)
    }

    fun saveCookieForActiveProfile(url: String, item: CookieItem) {
        val profile = activeProfile.value ?: return
        cookieSessionManager.setCookie(profile.profileKey, url, item)
        showBanner("Cookie '${item.name}' saved")
    }

    fun deleteCookieForActiveProfile(url: String, name: String) {
        val profile = activeProfile.value ?: return
        cookieSessionManager.deleteCookie(profile.profileKey, url, name)
        showBanner("Cookie '$name' deleted")
    }

    fun importCookiesForActiveProfile(url: String, payload: String): Int {
        val profile = activeProfile.value ?: return 0
        val count = cookieSessionManager.importCookies(profile.profileKey, url, payload)
        showBanner("Imported $count cookies into ${profile.name}")
        return count
    }

    fun clearSiteDataForUrl(url: String) {
        val profile = activeProfile.value ?: return
        cookieSessionManager.clearSiteData(profile.profileKey, url)
        showBanner("Cleared site cookies & storage")
    }

    fun clearAllCookiesForActiveProfile() {
        val profile = activeProfile.value ?: return
        cookieSessionManager.clearAllProfileCookies(profile.profileKey)
        showBanner("All cookies cleared for ${profile.name}")
    }

    fun saveSessionSnapshot(name: String) {
        val profile = activeProfile.value ?: return
        val profileTabs = _tabs.value.filter { it.profileId == profile.id }
        val tabsJson = cookieSessionManager.serializeTabs(
            profileTabs.map { TabSnapshotItem(it.title, it.url, it.isDesktopMode) }
        )
        val allCookies = profileTabs.flatMap {
            cookieSessionManager.getCookiesForUrl(profile.profileKey, it.url)
        }.distinctBy { "${it.domain}:${it.name}" }
        val cookiesJson = cookieSessionManager.exportCookiesAsJson(allCookies)
        scope.launch {
            repository.saveSessionSnapshot(
                SessionSnapshotEntity(
                    name = name.ifBlank { "Session ${profile.name}" },
                    profileId = profile.id,
                    tabsJson = tabsJson,
                    cookiesJson = cookiesJson
                )
            )
            showBanner("Session snapshot '$name' saved (${profileTabs.size} tabs, ${allCookies.size} cookies)")
        }
    }

    fun restoreSessionSnapshot(snapshot: SessionSnapshotEntity) {
        scope.launch {
            val targetProfile = profiles.value.firstOrNull { it.id == snapshot.profileId } ?: activeProfile.value ?: return@launch
            repository.setActiveProfileId(targetProfile.id)
            applyProxyForProfile(targetProfile)
            if (snapshot.cookiesJson.isNotBlank()) {
                cookieSessionManager.importCookies(targetProfile.profileKey, targetProfile.homeUrl, snapshot.cookiesJson)
            }
            val restoredTabs = cookieSessionManager.deserializeTabs(snapshot.tabsJson)
            restoredTabs.forEachIndexed { idx, item ->
                openNewTab(item.url, targetProfile.id, inBackground = idx != 0)
            }
            showBanner("Restored '${snapshot.name}' (${restoredTabs.size} tabs)")
        }
    }

    fun deleteSessionSnapshot(id: Long) {
        scope.launch { repository.deleteSessionSnapshot(id) }
    }

    // DevTools
    fun evaluateJsRepl(code: String, onResult: (String) -> Unit) {
        val tab = activeTab.value ?: return
        webViewManager.evaluateJs(tab.id, code, onResult)
    }

    fun fetchPageSource(onResult: (String) -> Unit) {
        val tab = activeTab.value ?: return
        webViewManager.fetchPageSource(tab.id, onResult)
    }

    fun fetchWebStorage(storageType: String, onResult: (List<Pair<String, String>>) -> Unit) {
        val tab = activeTab.value ?: return
        webViewManager.fetchWebStorage(tab.id, storageType, onResult)
    }

    fun setWebStorageItem(storageType: String, key: String, value: String) {
        val tab = activeTab.value ?: return
        webViewManager.setWebStorageItem(tab.id, storageType, key, value)
    }

    fun deleteWebStorageItem(storageType: String, key: String) {
        val tab = activeTab.value ?: return
        webViewManager.deleteWebStorageItem(tab.id, storageType, key)
    }

    fun clearWebStorage(storageType: String) {
        val tab = activeTab.value ?: return
        webViewManager.clearWebStorage(tab.id, storageType)
    }

    fun runPerformanceAudit(onResult: (String) -> Unit) {
        val tab = activeTab.value ?: return
        scope.launch {
            onResult(webViewManager.runPerformanceAudit(tab.id))
        }
    }

    fun inspectPageTech(onResult: (String) -> Unit) {
        val tab = activeTab.value ?: return
        scope.launch {
            onResult(webViewManager.inspectPageTechAndMeta(tab.id))
        }
    }

    fun querySelector(selector: String, highlight: Boolean, onResult: (String) -> Unit) {
        val tab = activeTab.value ?: return
        scope.launch {
            onResult(webViewManager.querySelectorJson(tab.id, selector, limit = 30, highlight = highlight))
        }
    }

    fun injectCss(css: String, onResult: (String) -> Unit = {}) {
        val tab = activeTab.value ?: return
        scope.launch {
            val res = webViewManager.injectCustomCss(tab.id, css)
            onResult(res)
            showBanner("Injected live stylesheet")
        }
    }

    fun toggleLayoutWireframe(enable: Boolean) {
        val tab = activeTab.value ?: return
        webViewManager.toggleLayoutWireframe(tab.id, enable)
        showBanner(if (enable) "Layout wireframe overlay ON" else "Layout wireframe overlay OFF")
    }

    fun extractLinks(filter: String?, onResult: (String) -> Unit) {
        val tab = activeTab.value ?: return
        scope.launch {
            onResult(webViewManager.extractLinksJson(tab.id, filter, limit = 80))
        }
    }

    fun captureActiveScreenshot(
        annotateInteractive: Boolean = false,
        onResult: (ScreenshotCaptureResult) -> Unit
    ) {
        val tab = activeTab.value ?: return
        scope.launch {
            val res = webViewManager.captureTabScreenshot(
                tab = tab,
                annotateInteractive = annotateInteractive
            )
            onResult(res)
        }
    }

    fun inspectActiveA11yTree(onResult: (String) -> Unit) {
        val tab = activeTab.value ?: return
        scope.launch {
            val wv = webViewManager.getOrCreateWebView(tab)
            onResult(CobaltWebInspector.getAccessibilityTree(wv, maxNodes = 80))
        }
    }

    fun extractActiveArticleMarkdown(onResult: (String) -> Unit) {
        val tab = activeTab.value ?: return
        scope.launch {
            val wv = webViewManager.getOrCreateWebView(tab)
            onResult(CobaltWebInspector.getArticleMarkdown(wv))
        }
    }

    fun extractActiveTables(onResult: (String) -> Unit) {
        val tab = activeTab.value ?: return
        scope.launch {
            val wv = webViewManager.getOrCreateWebView(tab)
            onResult(CobaltWebInspector.extractTables(wv))
        }
    }

    fun inspectActiveForms(onResult: (String) -> Unit) {
        val tab = activeTab.value ?: return
        scope.launch {
            val wv = webViewManager.getOrCreateWebView(tab)
            onResult(CobaltWebInspector.getForms(wv))
        }
    }

    fun extractActiveMedia(onResult: (String) -> Unit) {
        val tab = activeTab.value ?: return
        scope.launch {
            val wv = webViewManager.getOrCreateWebView(tab)
            onResult(CobaltWebInspector.extractMedia(wv))
        }
    }

    fun controlActiveMedia(action: String, rate: Double? = null, onResult: (String) -> Unit = {}) {
        val tab = activeTab.value ?: return
        scope.launch {
            val wv = webViewManager.getOrCreateWebView(tab)
            onResult(CobaltWebInspector.controlMedia(wv, action, null, null, rate))
        }
    }

    fun clearDevToolsLogsForActiveTab() {
        val id = activeTab.value?.id ?: return
        clearLogsForTab(id)
    }

    fun clearLogsForTab(tabId: String) {
        _consoleLogs.update { it - tabId }
        _networkLogs.update { it - tabId }
    }

    // MCP Server Controls
    fun setMcpServerEnabled(enabled: Boolean) {
        scope.launch {
            repository.setMcpServerEnabled(enabled)
            val s = uiSettings.value
            if (enabled) {
                mcpServer.start(port = s.mcpServerPort, allowLan = s.mcpAllowLan)
                showBanner("MCP server active on port ${mcpServer.state.value.port} (HTTP/SSE + Stdio)")
            } else {
                mcpServer.stop()
                showBanner("MCP server stopped")
            }
            syncBridgeSnapshot()
        }
    }

    fun setMcpServerPort(port: Int) {
        val safePort = port.coerceIn(1024, 65535)
        scope.launch {
            repository.setMcpServerPort(safePort)
            if (uiSettings.value.mcpServerEnabled) {
                mcpServer.start(port = safePort, allowLan = uiSettings.value.mcpAllowLan)
                showBanner("MCP server listening on port $safePort")
            }
            syncBridgeSnapshot()
        }
    }

    fun setMcpAllowLan(allow: Boolean) {
        scope.launch {
            repository.setMcpAllowLan(allow)
            if (uiSettings.value.mcpServerEnabled) {
                mcpServer.start(port = uiSettings.value.mcpServerPort, allowLan = allow)
                showBanner(if (allow) "MCP bound to 0.0.0.0 (LAN reachable)" else "MCP bound to 127.0.0.1 (Local only)")
            }
            syncBridgeSnapshot()
        }
    }

    fun executeMcpStdioLine(jsonRpcLine: String, onResult: (String) -> Unit) {
        scope.launch {
            val out = mcpServer.executeRawStdioLine(jsonRpcLine) ?: "(notification acknowledged, no reply)"
            onResult(out)
        }
    }

    fun clearMcpLogs() = mcpServer.clearCallLogs()

    fun getMcpToolCategories(): Map<String, Int> = mcpServer.toolCountByCategory()

    fun searchMcpTools(query: String, category: String?, limit: Int = 60): List<Pair<String, McpToolSpec>> =
        mcpServer.searchToolSpecs(query, category, limit)

    // --- Craft Studio Actions ---
    fun observeCraftEvidence(projectId: Long): Flow<List<CraftEvidenceEntity>> =
        craftRepository.observeEvidence(projectId)

    fun observeCraftChecklist(projectId: Long): Flow<List<CraftChecklistEntity>> =
        craftRepository.observeChecklist(projectId)

    fun createCraftProject(name: String, targetUrl: String, brief: String = "", onCreated: (CraftProjectEntity) -> Unit = {}) {
        scope.launch {
            val p = craftRepository.createProject(name, targetUrl, brief)
            showBanner("Craft project '${p.name}' created")
            onCreated(p)
        }
    }

    fun setCraftProjectStage(projectId: Long, stage: String) {
        scope.launch { craftRepository.updateProjectStage(projectId, stage) }
    }

    fun updateCraftProjectBriefNotes(projectId: Long, brief: String, notes: String) {
        scope.launch { craftRepository.updateProjectBriefAndNotes(projectId, brief, notes) }
    }

    fun deleteCraftProject(projectId: Long) {
        scope.launch { craftRepository.deleteProject(projectId) }
    }

    fun addCraftChecklistItem(projectId: Long, stage: String, label: String) {
        scope.launch { craftRepository.addChecklistItem(projectId, stage, label) }
    }

    fun toggleCraftChecklistItem(itemId: Long) {
        scope.launch { craftRepository.toggleChecklistItem(itemId) }
    }

    fun deleteCraftChecklistItem(itemId: Long) {
        scope.launch { craftRepository.deleteChecklistItem(itemId) }
    }

    fun addCraftNote(projectId: Long, title: String, content: String, onDone: (String) -> Unit = {}) {
        scope.launch {
            craftRepository.addEvidence(
                projectId = projectId,
                kind = CraftEvidenceKinds.NOTE,
                title = title,
                summary = content.take(240),
                jsonPayload = JSONObject().put("content", content).toString(),
                tags = "note"
            )
            onDone("Saved note '$title'")
        }
    }

    fun deleteCraftEvidence(evidenceId: Long) {
        scope.launch { craftRepository.deleteEvidence(evidenceId) }
    }

    fun captureCraftBlueprint(projectId: Long?, onResult: (JSONObject, String) -> Unit) {
        scope.launch {
            val bp = CraftStudioEngine.extractFullBlueprint(mcpBridge, activeTabId.value)
            val md = CraftBlueprintJs.formatBlueprintMarkdown(bp)
            if (projectId != null && !bp.has("error")) {
                val pageTitle = bp.optString("title").ifBlank { bp.optString("url", "Page") }
                val counts = bp.optJSONObject("counts")
                val summary = if (counts != null) {
                    "${counts.optInt("domNodes")} nodes • ${counts.optInt("links")} links • ${counts.optInt("buttons")} buttons"
                } else bp.optString("url")
                craftRepository.addEvidence(
                    projectId = projectId,
                    kind = CraftEvidenceKinds.BLUEPRINT,
                    title = "Blueprint: $pageTitle",
                    summary = summary,
                    jsonPayload = bp.toString(),
                    tags = "blueprint"
                )
            }
            onResult(bp, md)
        }
    }

    fun captureCraftMultiWidth(projectId: Long?, widths: List<Int> = listOf(390, 768, 1280), onResult: (JSONObject) -> Unit) {
        scope.launch {
            val res = CraftStudioEngine.captureMultiWidth(mcpBridge, craftRepository, projectId, activeTabId.value, widths)
            onResult(res)
        }
    }

    fun scanCraftJsBundles(projectId: Long?, onResult: (JSONObject) -> Unit) {
        scope.launch {
            val report = CraftStudioEngine.scanJsBundles(mcpBridge, activeTabId.value, maxExternal = 8)
            if (projectId != null && !report.has("error")) {
                craftRepository.addEvidence(
                    projectId = projectId,
                    kind = CraftEvidenceKinds.JS_API_MAP,
                    title = "JS & API Map (${report.optInt("scriptsAnalyzed")} scripts)",
                    summary = "${report.optJSONArray("apiEndpoints")?.length() ?: 0} APIs • ${report.optJSONArray("routes")?.length() ?: 0} routes",
                    jsonPayload = report.toString(),
                    tags = "js,api"
                )
            }
            onResult(report)
        }
    }

    fun diffCraftSnapshots(baselineId: Long, candidateId: Long, saveToProjectId: Long?, onResult: (JSONObject) -> Unit) {
        scope.launch {
            onResult(CraftStudioEngine.diffEvidenceItems(craftRepository, baselineId, candidateId, saveToProjectId))
        }
    }

    fun diffCraftLiveVsSnapshot(baselineId: Long, onResult: (JSONObject) -> Unit) {
        scope.launch {
            onResult(CraftStudioEngine.diffLiveVsEvidence(mcpBridge, craftRepository, baselineId, activeTabId.value))
        }
    }

    fun inspectCraftFileUri(uri: Uri, projectId: Long?, onResult: (JSONObject) -> Unit) {
        scope.launch(Dispatchers.IO) {
            val report = CraftStudioEngine.inspectFileUri(appContext, uri)
            if (projectId != null && !report.has("error")) {
                val fname = report.optString("fileName", "file")
                val magicType = report.optJSONObject("magic")?.optString("type").orEmpty()
                val ent = report.optJSONObject("entropy")?.optDouble("entropy", 0.0) ?: 0.0
                craftRepository.addEvidence(
                    projectId = projectId,
                    kind = CraftEvidenceKinds.FILE_REPORT,
                    title = "File: $fname",
                    summary = "$magicType • ${report.optInt("sizeBytes")} B • entropy $ent",
                    jsonPayload = report.toString(),
                    tags = "file"
                )
            }
            onResult(report)
        }
    }

    fun exportCraftBundle(projectId: Long, markdown: Boolean, onResult: (String) -> Unit) {
        scope.launch {
            val out = if (markdown) {
                craftRepository.exportBundleMarkdown(projectId) ?: "Project not found"
            } else {
                craftRepository.exportBundleJson(projectId)?.toString(2) ?: "{}"
            }
            onResult(out)
        }
    }

    fun refreshStorageFootprint() {
        scope.launch(Dispatchers.IO) {
            _storageFootprint.value = CobaltEngineBridge.readStorageFootprint(appContext)
        }
    }

    suspend fun purgeStorageAndCacheNow(): Long {
        withContext(Dispatchers.Main) {
            webViewManager.trimMemory(clearDiskCache = true)
        }
        val freed = withContext(Dispatchers.IO) {
            val f = CobaltEngineBridge.purgeDiskCacheAndLegacy(appContext)
            _storageFootprint.value = CobaltEngineBridge.readStorageFootprint(appContext)
            f
        }
        withContext(Dispatchers.Main) {
            refreshMemoryTelemetry()
        }
        return freed
    }

    fun purgeStorageAndCache() {
        scope.launch {
            val freed = purgeStorageAndCacheNow()
            val kb = freed / 1024L
            showBanner("Purged ${kb} KB cache & optimized storage")
        }
    }

    fun postAgentNotification(title: String, body: String, url: String?) {
        CobaltBackgroundService.postWebAlertNotification(
            context = appContext,
            title = title,
            body = body,
            tabUrl = url
        )
    }

    // Low-RAM Hibernation & Power Tools
    fun refreshMemoryTelemetry() {
        val mem = CobaltEngineBridge.readMemoryTelemetry(appContext)
        _memoryTelemetry.value = mem
        syncBridgeSnapshot(mem.processPssMb)
    }

    private fun syncBridgeSnapshot(pssMbOverride: Int? = null) {
        val list = _tabs.value
        val hib = list.count { it.isHibernated }
        val live = webViewManager.liveWebViewCount().coerceAtLeast(if (list.isNotEmpty() && hib < list.size) 1 else 0)
        val pName = activeProfile.value?.name ?: "Cobalt"
        val prx = proxyStatus.value.activeProxy?.let { "${it.protocol}:${it.port}" } ?: "DIRECT"
        CobaltEngineBridge.updateSnapshot(
            totalTabs = list.size,
            liveWebViews = live,
            hibernatedTabs = hib,
            profileName = pName,
            proxySummary = prx,
            ramMb = pssMbOverride ?: _memoryTelemetry.value.processPssMb
        )
        CobaltSearchWidgetProvider.updateAll(appContext)
    }

    private fun buildProtectedProfileTabIds(currentActiveId: String?): Set<String> {
        val protected = mutableSetOf<String>()
        if (currentActiveId != null) protected.add(currentActiveId)
        if (uiSettings.value.keepProfileTabsWarm) {
            _tabs.value.groupBy { it.profileId }.forEach { (_, list) ->
                list.maxByOrNull { it.lastActiveAt }?.id?.let { protected.add(it) }
            }
        }
        return protected
    }

    private fun enforceLiveWebViewCap(currentActiveId: String?) {
        val settings = uiSettings.value
        val protectedIds = buildProtectedProfileTabIds(currentActiveId)
        val baseCap = if (settings.ultraLowRamMode) 2 else settings.maxLiveWebViews
        val effectiveCap = if (settings.keepProfileTabsWarm) {
            val profileFloor = _tabs.value.map { it.profileId }.distinct().size.coerceAtLeast(1)
            maxOf(baseCap, profileFloor)
        } else {
            baseCap
        }
        val liveCandidates = _tabs.value
            .filter { it.id !in protectedIds && !it.isPinnedKeepAlive && webViewManager.isTabLive(it.id) }
            .sortedBy { it.lastActiveAt }

        val excess = (webViewManager.liveWebViewCount() - effectiveCap).coerceAtLeast(0)
        if (excess > 0) {
            liveCandidates.take(excess).forEach { target ->
                if (webViewManager.hibernateTab(target.id)) {
                    onTabUpdated(target.id) { it.copy(isHibernated = true, isLoading = false) }
                }
            }
        }
    }

    fun hibernateTabById(tabId: String) {
        val currentActive = _activeTabId.value
        if (tabId == currentActive) {
            val other = _tabs.value.firstOrNull { it.id != tabId }
            if (other != null) {
                selectTab(other.id)
            } else {
                showBanner("Open another tab before sleeping the only active tab")
                return
            }
        }
        if (webViewManager.hibernateTab(tabId)) {
            onTabUpdated(tabId) { it.copy(isHibernated = true, isLoading = false) }
            webViewManager.trimMemory(clearDiskCache = false)
            refreshMemoryTelemetry()
            scheduleWorkspacePersist()
            showBanner("Tab hibernated to save RAM")
        }
    }

    fun hibernateIdleTabs(forceAllNonActive: Boolean = false, protectProfileRoots: Boolean = uiSettings.value.keepProfileTabsWarm) {
        val currentActive = _activeTabId.value
        val protectedIds = if (protectProfileRoots) buildProtectedProfileTabIds(currentActive) else setOfNotNull(currentActive)
        var count = 0
        _tabs.value.forEach { tab ->
            val eligible = tab.id !in protectedIds && (forceAllNonActive || !tab.isPinnedKeepAlive)
            if (eligible && webViewManager.isTabLive(tab.id)) {
                if (webViewManager.hibernateTab(tab.id)) {
                    onTabUpdated(tab.id) { it.copy(isHibernated = true, isLoading = false) }
                    count++
                }
            }
        }
        webViewManager.trimMemory(clearDiskCache = forceAllNonActive && !protectProfileRoots)
        refreshMemoryTelemetry()
        scheduleWorkspacePersist()
        val pss = _memoryTelemetry.value.processPssMb
        showBanner("Purged $count idle tab(s) • $pss MB RAM (profiles preserved)")
    }

    fun onOsTrimMemory(level: Int) {
        // Persist lightweight workspace snapshot when UI hides, without evicting live tabs
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            persistWorkspaceNow(saveBundles = true)
        }
        if (!uiSettings.value.autoHibernateOnBackground) return
        // Only hibernate idle non-pinned tabs on critical OS memory pressure, never on UI switch/background
        val criticalKill = level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        if (criticalKill) {
            hibernateIdleTabs(
                forceAllNonActive = false,
                protectProfileRoots = true
            )
        }
    }

    fun toggleTabPinned(tabId: String) {
        onTabUpdated(tabId) { it.copy(isPinnedKeepAlive = !it.isPinnedKeepAlive) }
        val pinned = _tabs.value.firstOrNull { it.id == tabId }?.isPinnedKeepAlive == true
        scheduleWorkspacePersist()
        showBanner(if (pinned) "Tab pinned (exempt from auto-hibernate)" else "Tab unpinned")
    }

    fun toggleTabMuted(tabId: String) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        val nextMuted = !tab.isMuted
        onTabUpdated(tabId) { it.copy(isMuted = nextMuted) }
        webViewManager.applyMediaMute(tabId, nextMuted)
        scheduleWorkspacePersist()
        showBanner(if (nextMuted) "Tab audio muted" else "Tab audio unmuted")
    }

    fun toggleReaderModeForActiveTab() {
        val tab = activeTab.value ?: return
        val next = !tab.isReaderMode
        onTabUpdated(tab.id) { it.copy(isReaderMode = next) }
        webViewManager.toggleReaderMode(tab.id, next)
        showBanner(if (next) "Reader Mode enabled" else "Restoring original layout")
    }

    fun toggleImageBlockingForActiveTab() {
        val tab = activeTab.value ?: return
        val next = !tab.blockImages
        val updated = tab.copy(blockImages = next)
        onTabUpdated(tab.id) { updated }
        val profile = profiles.value.firstOrNull { it.id == tab.profileId }
        webViewManager.applyProfileSettingsToTab(updated, profile)
        webViewManager.reload(tab.id)
        scheduleWorkspacePersist()
        showBanner(if (next) "Text-Only Lite mode enabled for tab" else "Images re-enabled for tab")
    }

    fun activateElementZapperForActiveTab() {
        val tab = activeTab.value ?: return
        webViewManager.activateElementZapper(tab.id)
        showBanner("Element Zapper active — tap any element to hide")
    }

    fun exportActiveTabPdf(activityContext: Context) {
        val tab = activeTab.value ?: return
        if (!webViewManager.printOrExportPdf(tab.id, activityContext, tab.title)) {
            showBanner("Open/wake this tab first before exporting PDF")
        }
    }

    fun toggleCompatibilityModeForTab(tabId: String, enabled: Boolean? = null, reload: Boolean = true): Boolean {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return false
        val next = enabled ?: !tab.compatibilityMode
        val updated = tab.copy(
            compatibilityMode = next,
            verificationPrompt = if (!next) null else tab.verificationPrompt
        )
        onTabUpdated(tabId) { updated }
        // Recreate the WebView instance when reloading into/out of compatibilityMode so __CobaltNative & document-start scripts are truly absent.
        if (reload) {
            webViewManager.destroyTab(tabId)
            webViewManager.getOrCreateWebView(updated)
        } else {
            val profile = profiles.value.firstOrNull { it.id == tab.profileId }
            webViewManager.applyProfileSettingsToTab(updated, profile)
        }
        scheduleWorkspacePersist()
        showBanner(
            if (next) "Compatibility Mode ON — clean WebView, GPU & 3P cookies active for verification"
            else "Compatibility Mode OFF — extensions & shields restored"
        )
        return next
    }

    fun setTabVerificationPrompt(tabId: String, prompt: String?) {
        onTabUpdated(tabId) { it.copy(verificationPrompt = prompt) }
    }

    fun openUrlInExternalBrowser(url: String, context: Context = appContext): Boolean {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return false
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun sendQuickTabNotification() {
        val tab = activeTab.value
        CobaltBackgroundService.postWebAlertNotification(
            context = appContext,
            title = "Cobalt Quick Tab Launcher",
            body = "${_tabs.value.size} open tabs • Tap + New Tab to open a browser tab",
            tabUrl = tab?.url
        )
        showBanner("Posted quick-tab notification")
    }

    // Preferences
    fun setThemeMode(mode: ThemeMode) = scope.launch { repository.setThemeMode(mode) }
    fun setBottomAddressBar(enabled: Boolean) = scope.launch { repository.setBottomAddressBar(enabled) }
    fun setShowTabStrip(enabled: Boolean) = scope.launch { repository.setShowTabStrip(enabled) }
    fun setSwipeTabs(enabled: Boolean) = scope.launch { repository.setSwipeTabs(enabled) }
    fun setPullToRefresh(enabled: Boolean) = scope.launch { repository.setPullToRefresh(enabled) }
    fun setGlobalAdBlockStrict(enabled: Boolean) = scope.launch { repository.setGlobalAdBlockStrict(enabled) }

    fun setBackgroundEngineEnabled(enabled: Boolean) {
        scope.launch {
            repository.setBackgroundEngineEnabled(enabled)
            if (enabled) {
                runCatching { CobaltBackgroundService.start(appContext) }
                syncBridgeSnapshot()
                showBanner("Background engine active — session stays live if Recents cleared")
            } else {
                runCatching { CobaltBackgroundService.stop(appContext) }
                showBanner("Background engine stopped")
            }
        }
    }

    fun setUltraLowRamMode(enabled: Boolean) {
        scope.launch {
            repository.setUltraLowRamMode(enabled)
            webViewManager.setTabPriority(_activeTabId.value)
            if (enabled) {
                enforceLiveWebViewCap(_activeTabId.value)
                webViewManager.trimMemory(clearDiskCache = false)
            }
            refreshMemoryTelemetry()
            showBanner(if (enabled) "Ultra-Low RAM mode enabled (max 1 live renderer)" else "Ultra-Low RAM mode disabled")
        }
    }

    fun setMaxLiveWebViews(count: Int) {
        scope.launch {
            repository.setMaxLiveWebViews(count)
            enforceLiveWebViewCap(_activeTabId.value)
        }
    }

    fun setBlockImagesGlobal(enabled: Boolean) {
        scope.launch {
            repository.setBlockImagesGlobal(enabled)
            _tabs.value.forEach { tab ->
                val profile = profiles.value.firstOrNull { it.id == tab.profileId }
                webViewManager.applyProfileSettingsToTab(tab, profile)
            }
            showBanner(if (enabled) "Global No-Images Lite Mode ON" else "Global images restored")
        }
    }

    fun setWebNotificationsEnabled(enabled: Boolean) = scope.launch {
        repository.setWebNotificationsEnabled(enabled)
    }

    fun setAutoHibernateOnBackground(enabled: Boolean) = scope.launch {
        repository.setAutoHibernateOnBackground(enabled)
    }

    fun setKeepProfileTabsWarm(enabled: Boolean) = scope.launch {
        repository.setKeepProfileTabsWarm(enabled)
        showBanner(if (enabled) "Profile tabs stay warm without refreshing" else "Aggressive single-tab hibernation enabled")
    }

    fun openHomeSpeedDial() {
        navigateToInput("cobalt://home")
    }

    fun switchAdjacentTab(delta: Int) {
        val pid = activeProfile.value?.id ?: return
        val profTabs = _tabs.value.filter { it.profileId == pid }
        if (profTabs.size <= 1) return
        val curIdx = profTabs.indexOfFirst { it.id == _activeTabId.value }.takeIf { it >= 0 } ?: 0
        val nextIdx = (curIdx + delta + profTabs.size) % profTabs.size
        selectTab(profTabs[nextIdx].id)
    }

    fun adjustActiveTabTextZoom(delta: Int) {
        val tab = activeTab.value ?: return
        val nextZoom = (tab.textZoom + delta).coerceIn(60, 200)
        val updated = tab.copy(textZoom = nextZoom)
        onTabUpdated(tab.id) { updated }
        val profile = profiles.value.firstOrNull { it.id == tab.profileId }
        webViewManager.applyProfileSettingsToTab(updated, profile)
        scheduleWorkspacePersist()
    }

    fun resetActiveTabTextZoom() {
        val tab = activeTab.value ?: return
        val updated = tab.copy(textZoom = 100)
        onTabUpdated(tab.id) { updated }
        val profile = profiles.value.firstOrNull { it.id == tab.profileId }
        webViewManager.applyProfileSettingsToTab(updated, profile)
        scheduleWorkspacePersist()
    }

    fun toggleForceDarkForActiveTab() {
        val tab = activeTab.value ?: return
        val next = !tab.forceDark
        val updated = tab.copy(forceDark = next)
        onTabUpdated(tab.id) { updated }
        val profile = profiles.value.firstOrNull { it.id == tab.profileId }
        webViewManager.applyProfileSettingsToTab(updated, profile)
        scheduleWorkspacePersist()
        showBanner(if (next) "Dark web rendering ON for tab" else "Dark web rendering OFF")
    }

    fun shareActiveTab(context: Context) {
        val tab = activeTab.value ?: return
        val shareText = if (tab.url == "cobalt://home") "Cobalt Browser" else "${tab.title}\n${tab.url}"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, tab.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            val chooser = Intent.createChooser(sendIntent, "Share page via").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }

    fun translateActiveTab() {
        val tab = activeTab.value ?: return
        if (!tab.url.startsWith("http", ignoreCase = true)) {
            showBanner("Open a webpage first to translate")
            return
        }
        val encoded = java.net.URLEncoder.encode(tab.url, "UTF-8")
        navigateToInput("https://translate.google.com/translate?sl=auto&tl=en&u=$encoded")
        showBanner("Translating page to English...")
    }

    fun dismissDialog() {
        _activeDialog.value = null
    }

    override fun onTabUpdated(tabId: String, updater: (BrowserTab) -> BrowserTab) {
        var urlOrTitleChanged = false
        _tabs.update { list ->
            list.map { existing ->
                if (existing.id == tabId) {
                    val next = updater(existing)
                    if (next.url != existing.url || next.title != existing.title) {
                        urlOrTitleChanged = true
                    }
                    next
                } else {
                    existing
                }
            }
        }
        if (urlOrTitleChanged) {
            scheduleWorkspacePersist()
        }
    }

    override fun onRendererProcessGone(tabId: String, didCrash: Boolean) {
        _tabs.update { list ->
            list.map { tab ->
                if (tab.id != tabId) tab else recoverTabAfterRendererGone(tab, didCrash)
            }
        }
    }

    override fun onOpenNewTab(url: String, profileId: Long, inBackground: Boolean): String =
        openNewTab(url, profileId, inBackground)

    override fun onCloseTabRequested(tabId: String) = closeTab(tabId)

    override fun onHistoryVisit(profileId: Long, title: String, url: String) {
        scope.launch { repository.recordHistory(profileId, title, url) }
    }

    override fun onConsoleLog(tabId: String, entry: ConsoleEntry) {
        _consoleLogs.update { current ->
            val existing = current[tabId].orEmpty()
            current + (tabId to (existing + entry).takeLast(120))
        }
    }

    override fun onNetworkLog(tabId: String, entry: NetworkRequestLog) {
        _networkLogs.update { current ->
            val existing = current[tabId].orEmpty()
            current + (tabId to (listOf(entry) + existing).take(160))
        }
    }

    override fun onDialogRequest(request: WebDialogRequest) {
        _activeDialog.value = request
    }

    override fun onFileChooserRequested(
        callback: ValueCallback<Array<Uri>>,
        acceptTypes: Array<String>,
        multiple: Boolean
    ) {
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = callback
        pendingFileRequestCallback?.invoke(acceptTypes, multiple)
    }

    override fun onEnterFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
        _fullscreenView.value = view to callback
    }

    override fun onExitFullscreen() {
        _fullscreenView.value = null
    }

    override fun onDownloadRequested(
        profileId: Long,
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?
    ) {
        val profile = profiles.value.firstOrNull { it.id == profileId } ?: return
        val proxy = profile.proxyId?.let { id -> proxies.value.firstOrNull { it.id == id } }
        downloadEngine.startDownload(
            profileId = profileId,
            profileKey = profile.profileKey,
            url = url,
            userAgent = userAgent,
            contentDisposition = contentDisposition,
            mimeType = mimeType,
            proxy = proxy
        )
        showBanner("Download started")
    }

    override fun getProfile(profileId: Long): BrowserProfile? =
        profiles.value.firstOrNull { it.id == profileId }

    override fun getActiveProxyForProfile(profileId: Long): ProxyConfigEntity? {
        val pid = getProfile(profileId)?.proxyId ?: return null
        return proxies.value.firstOrNull { it.id == pid }
    }

    override fun getExtensions(): List<ExtensionEntity> = extensions.value

    override fun isStrictAdBlock(): Boolean = uiSettings.value.globalAdBlockStrict

    override fun isUltraLowRamMode(): Boolean = uiSettings.value.ultraLowRamMode

    override fun isBlockImagesGlobal(): Boolean = uiSettings.value.blockImagesGlobal

    override fun isWebNotificationsEnabled(): Boolean = uiSettings.value.webNotificationsEnabled

    override fun onWebNotificationRequested(title: String, body: String, url: String) {
        CobaltBackgroundService.postWebAlertNotification(appContext, title, body, url)
    }

    companion object {
        @Volatile
        private var INSTANCE: CobaltRuntime? = null

        fun getInstance(context: Context): CobaltRuntime {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CobaltRuntime(context.applicationContext).also { INSTANCE = it }
            }
        }

        /**
         * Seamless renderer recovery policy:
         * - When the OS reclaims/resets graphics context (didCrash = false), keep hardware acceleration
         *   and transparently rebind the tab without blocking the user behind an error screen.
         * - Only surface the Safe Mode recovery card if the page itself genuinely crashes 2+ times
         *   in a row before completing a load.
         */
        fun recoverTabAfterRendererGone(tab: BrowserTab, didCrash: Boolean): BrowserTab {
            return if (!didCrash || tab.rendererCrashCount < 2) {
                tab.copy(
                    isLoading = false,
                    rendererCrashCount = if (didCrash) tab.rendererCrashCount + 1 else 0,
                    rendererVersion = tab.rendererVersion + 1,
                    rendererError = null
                )
            } else {
                tab.copy(
                    isLoading = false,
                    rendererError = "This page's renderer crashed repeatedly. Tap Reload or Safe Mode to continue."
                )
            }
        }

        fun serializeWorkspace(tabs: List<BrowserTab>, activeTabId: String?): String {
            val root = JSONObject()
            root.put("activeTabId", activeTabId ?: "")
            val arr = JSONArray()
            tabs.forEach { t ->
                arr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("profileId", t.profileId)
                        put("url", t.url)
                        put("title", t.title)
                        put("isDesktopMode", t.isDesktopMode)
                        put("isIncognito", t.isIncognito)
                        put("isPinnedKeepAlive", t.isPinnedKeepAlive)
                        put("isMuted", t.isMuted)
                        put("blockImages", t.blockImages)
                        put("safeMode", t.safeMode)
                        put("useSoftwareRendering", t.useSoftwareRendering)
                        put("lastActiveAt", t.lastActiveAt)
                        put("textZoom", t.textZoom)
                        put("forceDark", t.forceDark)
                        put("compatibilityMode", t.compatibilityMode)
                    }
                )
            }
            root.put("tabs", arr)
            return root.toString()
        }

        fun deserializeWorkspace(json: String): Pair<String?, List<BrowserTab>> {
            val tabs = mutableListOf<BrowserTab>()
            var activeId: String? = null
            runCatching {
                val root = JSONObject(json)
                activeId = root.optString("activeTabId").takeIf { it.isNotBlank() }
                val arr = root.optJSONArray("tabs") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    tabs.add(
                        BrowserTab(
                            id = id,
                            profileId = o.optLong("profileId", 1L),
                            url = o.optString("url", "https://www.google.com"),
                            title = o.optString("title", "Tab"),
                            isDesktopMode = o.optBoolean("isDesktopMode", false),
                            isIncognito = o.optBoolean("isIncognito", false),
                            isPinnedKeepAlive = o.optBoolean("isPinnedKeepAlive", false),
                            isMuted = o.optBoolean("isMuted", false),
                            blockImages = o.optBoolean("blockImages", false),
                            safeMode = o.optBoolean("safeMode", false),
                            useSoftwareRendering = o.optBoolean("useSoftwareRendering", false),
                            lastActiveAt = o.optLong("lastActiveAt", System.currentTimeMillis()),
                            textZoom = o.optInt("textZoom", 100),
                            forceDark = o.optBoolean("forceDark", false),
                            compatibilityMode = o.optBoolean("compatibilityMode", false)
                        )
                    )
                }
            }
            return activeId to tabs
        }
    }
}
