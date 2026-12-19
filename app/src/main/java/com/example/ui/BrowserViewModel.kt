package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BrowserUiSettings
import com.example.data.local.ThemeMode
import com.example.data.model.BookmarkEntity
import com.example.data.model.BrowserProfile
import com.example.data.model.CraftChecklistEntity
import com.example.data.model.CraftEvidenceEntity
import com.example.data.model.CraftProjectEntity
import com.example.data.model.DownloadEntity
import com.example.data.model.ExtensionEntity
import com.example.data.model.HistoryEntity
import com.example.data.model.ProxyConfigEntity
import com.example.data.model.SessionSnapshotEntity
import com.example.data.repository.BrowserRepository
import com.example.engine.BackgroundEngineStatus
import com.example.engine.BrowserTab
import com.example.engine.CobaltDownloadEngine
import com.example.engine.CobaltRuntime
import com.example.engine.CobaltWebViewManager
import com.example.engine.ConsoleEntry
import com.example.engine.CookieItem
import com.example.engine.CookieSessionManager
import com.example.engine.McpServerState
import com.example.engine.MemoryTelemetry
import com.example.engine.NetworkRequestLog
import com.example.engine.ProxyEngine
import com.example.engine.ProxyStatusState
import com.example.engine.ProxyTestResult
import com.example.engine.ScreenshotCaptureResult
import com.example.engine.StorageFootprint
import com.example.engine.WebDialogRequest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val runtime: CobaltRuntime = CobaltRuntime.getInstance(application)

    val repository: BrowserRepository get() = runtime.repository
    val proxyEngine: ProxyEngine get() = runtime.proxyEngine
    val cookieSessionManager: CookieSessionManager get() = runtime.cookieSessionManager
    val downloadEngine: CobaltDownloadEngine get() = runtime.downloadEngine
    val webViewManager: CobaltWebViewManager get() = runtime.webViewManager

    val uiSettings: StateFlow<BrowserUiSettings> get() = runtime.uiSettings
    val profiles: StateFlow<List<BrowserProfile>> get() = runtime.profiles
    val proxies: StateFlow<List<ProxyConfigEntity>> get() = runtime.proxies
    val extensions: StateFlow<List<ExtensionEntity>> get() = runtime.extensions
    val sessionSnapshots: StateFlow<List<SessionSnapshotEntity>> get() = runtime.sessionSnapshots
    val downloads: StateFlow<List<DownloadEntity>> get() = runtime.downloads
    val activeProfile: StateFlow<BrowserProfile?> get() = runtime.activeProfile

    val bookmarks: StateFlow<List<BookmarkEntity>> = runtime.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryEntity>> = runtime.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val proxyStatus: StateFlow<ProxyStatusState> get() = runtime.proxyStatus
    val tabs: StateFlow<List<BrowserTab>> get() = runtime.tabs
    val activeTabId: StateFlow<String?> get() = runtime.activeTabId
    val activeTab: StateFlow<BrowserTab?> get() = runtime.activeTab
    val consoleLogs: StateFlow<Map<String, List<ConsoleEntry>>> get() = runtime.consoleLogs
    val networkLogs: StateFlow<Map<String, List<NetworkRequestLog>>> get() = runtime.networkLogs
    val activeDialog: StateFlow<WebDialogRequest?> get() = runtime.activeDialog
    val fullscreenView: StateFlow<Pair<View, WebChromeClient.CustomViewCallback>?> get() = runtime.fullscreenView
    val findInPageVisible: StateFlow<Boolean> get() = runtime.findInPageVisible
    val statusBanner: StateFlow<String?> get() = runtime.statusBanner
    val isSyncingProxies: StateFlow<Boolean> get() = runtime.isSyncingProxies
    val memoryTelemetry: StateFlow<MemoryTelemetry> get() = runtime.memoryTelemetry
    val storageFootprint: StateFlow<StorageFootprint> get() = runtime.storageFootprint
    val mcpState: StateFlow<McpServerState> get() = runtime.mcpState
    val backgroundEngineStatus: StateFlow<BackgroundEngineStatus> get() = runtime.backgroundEngineStatus

    var pendingFileCallback: ValueCallback<Array<Uri>>?
        get() = runtime.pendingFileCallback
        set(value) {
            runtime.pendingFileCallback = value
        }

    var pendingFileRequestCallback: ((Array<String>, Boolean) -> Unit)?
        get() = runtime.pendingFileRequestCallback
        set(value) {
            runtime.pendingFileRequestCallback = value
        }

    fun attachActivity(context: Context) = runtime.attachActivity(context)
    fun persistWorkspaceNow() = runtime.persistWorkspaceNow(saveBundles = true)
    fun detachActivityHost() = runtime.detachActivityHost()

    fun showBanner(message: String) = runtime.showBanner(message)
    fun dismissBanner() = runtime.dismissBanner()

    fun switchProfile(profileId: Long) = runtime.switchProfile(profileId)

    fun openNewTab(url: String? = null, profileId: Long? = null, inBackground: Boolean = false): String =
        runtime.openNewTab(url, profileId, inBackground)

    fun openStealthTab(): String {
        val stealthId = profiles.value.firstOrNull { it.isIncognito }?.id
        if (stealthId != null) {
            runtime.switchProfile(stealthId)
        }
        return runtime.openNewTab(url = "cobalt://home", profileId = stealthId, inBackground = false)
    }

    fun selectTab(tabId: String) = runtime.selectTab(tabId)
    fun closeTab(tabId: String) = runtime.closeTab(tabId)
    fun navigateToInput(rawInput: String) = runtime.navigateToInput(rawInput)
    fun recoverCrashedTab(tabId: String, safeMode: Boolean = false, resetToBlank: Boolean = false) =
        runtime.recoverCrashedTab(tabId, safeMode, resetToBlank)

    fun toggleDesktopModeForActiveTab() = runtime.toggleDesktopModeForActiveTab()
    fun goBackOrClose(): Boolean = runtime.goBackOrClose()
    fun goForward() = runtime.goForward()
    fun reloadOrStop() = runtime.reloadOrStop()
    fun setFindInPageVisible(visible: Boolean) = runtime.setFindInPageVisible(visible)
    fun findInPage(query: String) = runtime.findInPage(query)
    fun findNext(forward: Boolean) = runtime.findNext(forward)

    fun saveProfile(profile: BrowserProfile) = runtime.saveProfile(profile)
    fun deleteProfile(profile: BrowserProfile) = runtime.deleteProfile(profile)

    fun saveProxy(proxy: ProxyConfigEntity) = runtime.saveProxy(proxy)
    fun deleteProxy(proxy: ProxyConfigEntity) = runtime.deleteProxy(proxy)
    fun assignProxyToActiveProfile(proxyId: Long?) = runtime.assignProxyToActiveProfile(proxyId)
    suspend fun testProxy(proxy: ProxyConfigEntity): ProxyTestResult = runtime.testProxy(proxy)
    fun importBulkProxies(raw: String) = runtime.importBulkProxies(raw)
    fun syncLivePublicProxies(protocolFilter: String = "ALL", autoConnectFastest: Boolean = false) =
        runtime.syncLivePublicProxies(protocolFilter, autoConnectFastest)

    fun autoConnectFastestProxy() = runtime.autoConnectFastestProxy()

    fun toggleExtension(ext: ExtensionEntity) = runtime.toggleExtension(ext)
    fun saveExtension(ext: ExtensionEntity) = runtime.saveExtension(ext)
    fun deleteExtension(ext: ExtensionEntity) = runtime.deleteExtension(ext)
    fun importUserscriptSource(source: String) = runtime.importUserscriptSource(source)
    suspend fun installUserscriptFromUrl(url: String): Result<String> = runtime.installUserscriptFromUrl(url)
    fun runExtensionOnActiveTab(ext: ExtensionEntity) = runtime.runExtensionOnActiveTab(ext)

    fun toggleBookmarkForCurrentTab() = runtime.toggleBookmarkForCurrentTab()
    fun deleteBookmark(id: Long) = runtime.deleteBookmark(id)
    fun clearHistoryForActiveProfile() = runtime.clearHistoryForActiveProfile()

    fun getCookiesForCurrentTab(): List<CookieItem> = runtime.getCookiesForCurrentTab()
    fun getCookiesForUrl(url: String): List<CookieItem> = runtime.getCookiesForUrl(url)
    fun saveCookieForActiveProfile(url: String, item: CookieItem) = runtime.saveCookieForActiveProfile(url, item)
    fun deleteCookieForActiveProfile(url: String, name: String) = runtime.deleteCookieForActiveProfile(url, name)
    fun importCookiesForActiveProfile(url: String, payload: String): Int =
        runtime.importCookiesForActiveProfile(url, payload)

    fun clearSiteDataForUrl(url: String) = runtime.clearSiteDataForUrl(url)
    fun clearAllCookiesForActiveProfile() = runtime.clearAllCookiesForActiveProfile()
    fun saveSessionSnapshot(name: String) = runtime.saveSessionSnapshot(name)
    fun restoreSessionSnapshot(snapshot: SessionSnapshotEntity) = runtime.restoreSessionSnapshot(snapshot)
    fun deleteSessionSnapshot(id: Long) = runtime.deleteSessionSnapshot(id)

    fun evaluateJsRepl(code: String, onResult: (String) -> Unit) = runtime.evaluateJsRepl(code, onResult)
    fun fetchPageSource(onResult: (String) -> Unit) = runtime.fetchPageSource(onResult)
    fun fetchWebStorage(storageType: String, onResult: (List<Pair<String, String>>) -> Unit) =
        runtime.fetchWebStorage(storageType, onResult)

    fun setWebStorageItem(storageType: String, key: String, value: String) =
        runtime.setWebStorageItem(storageType, key, value)

    fun deleteWebStorageItem(storageType: String, key: String) =
        runtime.deleteWebStorageItem(storageType, key)

    fun clearWebStorage(storageType: String) = runtime.clearWebStorage(storageType)
    fun runPerformanceAudit(onResult: (String) -> Unit) = runtime.runPerformanceAudit(onResult)
    fun inspectPageTech(onResult: (String) -> Unit) = runtime.inspectPageTech(onResult)
    fun querySelector(selector: String, highlight: Boolean, onResult: (String) -> Unit) =
        runtime.querySelector(selector, highlight, onResult)

    fun injectCss(css: String, onResult: (String) -> Unit = {}) = runtime.injectCss(css, onResult)
    fun toggleLayoutWireframe(enable: Boolean) = runtime.toggleLayoutWireframe(enable)
    fun extractLinks(filter: String?, onResult: (String) -> Unit) = runtime.extractLinks(filter, onResult)
    fun captureActiveScreenshot(annotateInteractive: Boolean = false, onResult: (ScreenshotCaptureResult) -> Unit) =
        runtime.captureActiveScreenshot(annotateInteractive, onResult)

    fun inspectActiveA11yTree(onResult: (String) -> Unit) = runtime.inspectActiveA11yTree(onResult)
    fun extractActiveArticleMarkdown(onResult: (String) -> Unit) = runtime.extractActiveArticleMarkdown(onResult)
    fun extractActiveTables(onResult: (String) -> Unit) = runtime.extractActiveTables(onResult)
    fun inspectActiveForms(onResult: (String) -> Unit) = runtime.inspectActiveForms(onResult)
    fun extractActiveMedia(onResult: (String) -> Unit) = runtime.extractActiveMedia(onResult)
    fun controlActiveMedia(action: String, rate: Double? = null, onResult: (String) -> Unit = {}) =
        runtime.controlActiveMedia(action, rate, onResult)
    fun setMcpServerEnabled(enabled: Boolean) = runtime.setMcpServerEnabled(enabled)
    fun setMcpServerPort(port: Int) = runtime.setMcpServerPort(port)
    fun setMcpAllowLan(allow: Boolean) = runtime.setMcpAllowLan(allow)
    fun executeMcpStdioLine(jsonRpcLine: String, onResult: (String) -> Unit) =
        runtime.executeMcpStdioLine(jsonRpcLine, onResult)

    fun clearMcpLogs() = runtime.clearMcpLogs()
    fun getMcpToolCategories(): Map<String, Int> = runtime.getMcpToolCategories()
    fun searchMcpTools(query: String, category: String?, limit: Int = 60) =
        runtime.searchMcpTools(query, category, limit)

    val craftProjects: StateFlow<List<CraftProjectEntity>> get() = runtime.craftProjects
    fun observeCraftEvidence(projectId: Long): Flow<List<CraftEvidenceEntity>> =
        runtime.observeCraftEvidence(projectId)
    fun observeCraftChecklist(projectId: Long): Flow<List<CraftChecklistEntity>> =
        runtime.observeCraftChecklist(projectId)
    fun createCraftProject(name: String, targetUrl: String, brief: String = "", onCreated: (CraftProjectEntity) -> Unit = {}) =
        runtime.createCraftProject(name, targetUrl, brief, onCreated)
    fun setCraftProjectStage(projectId: Long, stage: String) = runtime.setCraftProjectStage(projectId, stage)
    fun updateCraftProjectBriefNotes(projectId: Long, brief: String, notes: String) =
        runtime.updateCraftProjectBriefNotes(projectId, brief, notes)
    fun deleteCraftProject(projectId: Long) = runtime.deleteCraftProject(projectId)
    fun addCraftChecklistItem(projectId: Long, stage: String, label: String) =
        runtime.addCraftChecklistItem(projectId, stage, label)
    fun toggleCraftChecklistItem(itemId: Long) = runtime.toggleCraftChecklistItem(itemId)
    fun deleteCraftChecklistItem(itemId: Long) = runtime.deleteCraftChecklistItem(itemId)
    fun addCraftNote(projectId: Long, title: String, content: String, onDone: (String) -> Unit = {}) =
        runtime.addCraftNote(projectId, title, content, onDone)
    fun deleteCraftEvidence(evidenceId: Long) = runtime.deleteCraftEvidence(evidenceId)
    fun captureCraftBlueprint(projectId: Long?, onResult: (org.json.JSONObject, String) -> Unit) =
        runtime.captureCraftBlueprint(projectId, onResult)
    fun captureCraftMultiWidth(projectId: Long?, widths: List<Int> = listOf(390, 768, 1280), onResult: (org.json.JSONObject) -> Unit) =
        runtime.captureCraftMultiWidth(projectId, widths, onResult)
    fun scanCraftJsBundles(projectId: Long?, onResult: (org.json.JSONObject) -> Unit) =
        runtime.scanCraftJsBundles(projectId, onResult)
    fun diffCraftSnapshots(baselineId: Long, candidateId: Long, saveToProjectId: Long?, onResult: (org.json.JSONObject) -> Unit) =
        runtime.diffCraftSnapshots(baselineId, candidateId, saveToProjectId, onResult)
    fun diffCraftLiveVsSnapshot(baselineId: Long, onResult: (org.json.JSONObject) -> Unit) =
        runtime.diffCraftLiveVsSnapshot(baselineId, onResult)
    fun inspectCraftFileUri(uri: android.net.Uri, projectId: Long?, onResult: (org.json.JSONObject) -> Unit) =
        runtime.inspectCraftFileUri(uri, projectId, onResult)
    fun exportCraftBundle(projectId: Long, markdown: Boolean, onResult: (String) -> Unit) =
        runtime.exportCraftBundle(projectId, markdown, onResult)
    fun refreshStorageFootprint() = runtime.refreshStorageFootprint()
    fun purgeStorageAndCache() = runtime.purgeStorageAndCache()

    fun clearDevToolsLogsForActiveTab() = runtime.clearDevToolsLogsForActiveTab()

    fun refreshMemoryTelemetry() = runtime.refreshMemoryTelemetry()
    fun hibernateTabById(tabId: String) = runtime.hibernateTabById(tabId)
    fun hibernateIdleTabs(forceAllNonActive: Boolean = false) = runtime.hibernateIdleTabs(forceAllNonActive)
    fun onOsTrimMemory(level: Int) = runtime.onOsTrimMemory(level)
    fun toggleTabPinned(tabId: String) = runtime.toggleTabPinned(tabId)
    fun toggleTabMuted(tabId: String) = runtime.toggleTabMuted(tabId)
    fun toggleReaderModeForActiveTab() = runtime.toggleReaderModeForActiveTab()
    fun toggleImageBlockingForActiveTab() = runtime.toggleImageBlockingForActiveTab()
    fun toggleCompatibilityModeForActiveTab() {
        val tab = activeTab.value ?: return
        runtime.toggleCompatibilityModeForTab(tab.id)
    }

    fun dismissVerificationPrompt(tabId: String) = runtime.setTabVerificationPrompt(tabId, null)

    fun openActiveTabInExternalBrowser(context: Context) {
        val url = activeTab.value?.url ?: return
        if (!runtime.openUrlInExternalBrowser(url, context)) {
            runtime.showBanner("Could not open system browser for this URL")
        }
    }

    fun activateElementZapperForActiveTab() = runtime.activateElementZapperForActiveTab()
    fun exportActiveTabPdf(activityContext: Context) = runtime.exportActiveTabPdf(activityContext)
    fun sendQuickTabNotification() = runtime.sendQuickTabNotification()

    fun setThemeMode(mode: ThemeMode) = runtime.setThemeMode(mode)
    fun setBottomAddressBar(enabled: Boolean) = runtime.setBottomAddressBar(enabled)
    fun setShowTabStrip(enabled: Boolean) = runtime.setShowTabStrip(enabled)
    fun setSwipeTabs(enabled: Boolean) = runtime.setSwipeTabs(enabled)
    fun setPullToRefresh(enabled: Boolean) = runtime.setPullToRefresh(enabled)
    fun setGlobalAdBlockStrict(enabled: Boolean) = runtime.setGlobalAdBlockStrict(enabled)
    fun setBackgroundEngineEnabled(enabled: Boolean) = runtime.setBackgroundEngineEnabled(enabled)
    fun setUltraLowRamMode(enabled: Boolean) = runtime.setUltraLowRamMode(enabled)
    fun setMaxLiveWebViews(count: Int) = runtime.setMaxLiveWebViews(count)
    fun setBlockImagesGlobal(enabled: Boolean) = runtime.setBlockImagesGlobal(enabled)
    fun setWebNotificationsEnabled(enabled: Boolean) = runtime.setWebNotificationsEnabled(enabled)
    fun setAutoHibernateOnBackground(enabled: Boolean) = runtime.setAutoHibernateOnBackground(enabled)
    fun setKeepProfileTabsWarm(enabled: Boolean) = runtime.setKeepProfileTabsWarm(enabled)

    fun openHomeSpeedDial() = runtime.openHomeSpeedDial()
    fun switchAdjacentTab(delta: Int) = runtime.switchAdjacentTab(delta)
    fun adjustActiveTabTextZoom(delta: Int) = runtime.adjustActiveTabTextZoom(delta)
    fun resetActiveTabTextZoom() = runtime.resetActiveTabTextZoom()
    fun toggleForceDarkForActiveTab() = runtime.toggleForceDarkForActiveTab()
    fun shareActiveTab(context: Context) = runtime.shareActiveTab(context)
    fun translateActiveTab() = runtime.translateActiveTab()

    fun dismissDialog() = runtime.dismissDialog()

    override fun onCleared() {
        super.onCleared()
        // Intentionally preserve CobaltRuntime live WebViews, tabs, and proxy relay across
        // Activity destruction (including clearing Recents) so reopening resumes immediately.
    }
}
