package com.example.ui.screens

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.BrowserTab
import com.example.ui.BrowserViewModel
import com.example.ui.components.ChromePowerMenuSheet
import com.example.ui.components.ChromeStartPage
import com.example.ui.components.QuickProfileSwitcherSheet
import com.example.ui.components.QuickProxySwitcherSheet
import com.example.ui.components.SiteSecurityInspectorSheet
import com.example.ui.theme.CobaltIcons
import com.example.ui.theme.CobaltIncognito
import com.example.ui.theme.CobaltSuccess
import com.example.ui.theme.CobaltWarning
import com.example.widget.CobaltSearchWidgetProvider

enum class AppDestination {
    BROWSER,
    PROFILES,
    PROXIES,
    EXTENSIONS,
    COOKIES,
    LIBRARY,
    SETTINGS
}

@Composable
fun BrowserWorkspaceScreen(
    viewModel: BrowserViewModel,
    isBrowserActive: Boolean = true,
    onNavigate: (AppDestination) -> Unit,
    onOpenDevTools: (Int) -> Unit
) {
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val proxies by viewModel.proxies.collectAsStateWithLifecycle()
    val proxyStatus by viewModel.proxyStatus.collectAsStateWithLifecycle()
    val isSyncingProxies by viewModel.isSyncingProxies.collectAsStateWithLifecycle()
    val extensions by viewModel.extensions.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val uiSettings by viewModel.uiSettings.collectAsStateWithLifecycle()
    val fullscreenView by viewModel.fullscreenView.collectAsStateWithLifecycle()
    val findInPageVisible by viewModel.findInPageVisible.collectAsStateWithLifecycle()
    val memoryTelemetry by viewModel.memoryTelemetry.collectAsStateWithLifecycle()
    val mcpState by viewModel.mcpState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showTabSwitcher by remember { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showProxySheet by remember { mutableStateOf(false) }
    var showPowerMenu by remember { mutableStateOf(false) }
    var showSaveSnapshotDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = isBrowserActive && (fullscreenView != null || showTabSwitcher || findInPageVisible)) {
        when {
            fullscreenView != null -> fullscreenView?.second?.onCustomViewHidden()
            showTabSwitcher -> showTabSwitcher = false
            findInPageVisible -> viewModel.setFindInPageVisible(false)
        }
    }

    val currentTab = activeTab
    BackHandler(enabled = isBrowserActive && fullscreenView == null && !showTabSwitcher && !findInPageVisible && currentTab?.canGoBack == true) {
        viewModel.goBackOrClose()
    }

    if (fullscreenView != null) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        val v = fullscreenView!!.first
                        (v.parent as? ViewGroup)?.removeView(v)
                        addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    val activeProfileId = activeProfile?.id ?: 1L
    val profileAccent = activeProfile?.let { Color(it.colorHex) } ?: MaterialTheme.colorScheme.primary
    val profileTabs = remember(tabs, activeProfileId) {
        tabs.filter { it.profileId == activeProfileId }
    }
    val enabledExtCount = remember(extensions, activeProfileId) {
        extensions.count {
            it.isEnabled && (it.profileScope == "ALL" || it.profileScope.split(",").any { id -> id.trim().toLongOrNull() == activeProfileId })
        }
    }
    val isBookmarked = remember(bookmarks, currentTab?.url) {
        currentTab != null && bookmarks.any { it.url == currentTab.url }
    }

    val toolbarContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            if (currentTab?.isLoading == true) {
                LinearProgressIndicator(
                    progress = { (currentTab.progress.coerceIn(5, 100)) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = profileAccent
                )
            }

            if (uiSettings.showTabStrip && profileTabs.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    profileTabs.forEach { tab ->
                        val selected = tab.id == currentTab?.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .border(
                                    width = if (selected) 1.dp else 0.dp,
                                    color = if (selected) profileAccent.copy(alpha = 0.7f) else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.selectTab(tab.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = (if (tab.isHibernated) "ZZZ " else if (tab.isPinnedKeepAlive) "• " else "") + tab.title.ifBlank { "Tab" }.take(16),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (tab.isHibernated) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .clickable { viewModel.closeTab(tab.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Close tab",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = { viewModel.openNewTab() },
                        modifier = Modifier.testTag("strip_new_tab_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "New Tab", modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (findInPageVisible) {
                FindInPageBar(
                    onQueryChange = { viewModel.findInPage(it) },
                    onPrev = { viewModel.findNext(false) },
                    onNext = { viewModel.findNext(true) },
                    onClose = { viewModel.setFindInPageVisible(false) }
                )
            }

            // Omnibox Row
            OmniboxBar(
                currentUrl = currentTab?.url.orEmpty(),
                isHttps = currentTab?.sslInfo?.isHttps == true,
                isLoading = currentTab?.isLoading == true,
                isBookmarked = isBookmarked,
                swipeTabsEnabled = uiSettings.swipeTabsInOmnibox,
                profileGlyph = activeProfile?.badgeGlyph ?: "MAIN",
                profileColor = profileAccent,
                isIncognito = activeProfile?.isIncognito == true,
                proxyLabel = proxyStatus.activeProxy?.let { "${it.protocol} ${it.host}" } ?: "DIRECT",
                isProxyActive = proxyStatus.activeProxy != null,
                onNavigateUrl = { viewModel.navigateToInput(it) },
                onReloadOrStop = { viewModel.reloadOrStop() },
                onToggleBookmark = { viewModel.toggleBookmarkForCurrentTab() },
                onSwipeTabDelta = { delta -> viewModel.switchAdjacentTab(delta) },
                onOpenSecurity = { showSecuritySheet = true },
                onOpenProfileSheet = { showProfileSheet = true },
                onOpenProxySheet = { showProxySheet = true }
            )

            // High-Contrast Chrome Action Navigation Dock
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 0.8.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                    ),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChromeDockIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        enabled = currentTab?.canGoBack == true,
                        onClick = { viewModel.goBackOrClose() },
                        testTag = "nav_back_button"
                    )

                    ChromeDockIconButton(
                        icon = Icons.Default.Home,
                        contentDescription = "Home Speed Dial",
                        enabled = true,
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = { viewModel.openHomeSpeedDial() },
                        testTag = "nav_home_button"
                    )

                    // Prominent Chrome Primary "+ New Tab" Capsule
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable { viewModel.openNewTab() }
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                            .testTag("nav_new_tab_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New Tab",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Extensions & Shield Pill
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), CircleShape)
                            .clickable { onNavigate(AppDestination.EXTENSIONS) }
                            .padding(10.dp)
                            .testTag("extensions_toolbar_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        BadgedBox(
                            badge = {
                                if (enabledExtCount > 0) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ) {
                                        Text("$enabledExtCount", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = CobaltIcons.Extension,
                                contentDescription = "Extensions",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Chrome Tab Switcher [N] Badge
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .clickable { showTabSwitcher = true }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("tab_switcher_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .border(2.dp, MaterialTheme.colorScheme.onSecondaryContainer, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${tabs.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    ChromeDockIconButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = "Chrome Menu",
                        enabled = true,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = { showPowerMenu = true },
                        testTag = "power_menu_button"
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        if (!uiSettings.bottomAddressBar) {
            toolbarContent()
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        // Main WebView / Chrome Speed Dial Container
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isStartPage = currentTab != null && (currentTab.url == "cobalt://home" || currentTab.url == "about:blank")
            val activeWebTab = if (currentTab != null && !isStartPage && currentTab.rendererError == null) currentTab else null

            // Persistent deck keeps all warm WebViews attached in window hierarchy (never refreshing or resetting graphics context)
            PersistentWebViewDeck(
                activeTab = activeWebTab,
                viewModel = viewModel,
                modifier = Modifier.fillMaxSize()
            )

            if (currentTab != null) {
                when {
                    currentTab.rendererError != null -> {
                        RendererRecoveryCard(
                            url = currentTab.url,
                            errorMessage = currentTab.rendererError,
                            onReload = { viewModel.recoverCrashedTab(currentTab.id, safeMode = false) },
                            onSafeModeReload = { viewModel.recoverCrashedTab(currentTab.id, safeMode = true) },
                            onNewTab = { viewModel.recoverCrashedTab(currentTab.id, resetToBlank = true) }
                        )
                    }
                    isStartPage -> {
                        ChromeStartPage(
                            activeProfile = activeProfile,
                            proxyLabel = proxyStatus.activeProxy?.let { "${it.protocol} • ${it.host}" } ?: "DIRECT",
                            isProxyActive = proxyStatus.activeProxy != null,
                            proxyCount = proxies.size,
                            ramMb = memoryTelemetry.processPssMb,
                            mcpRunning = mcpState.isRunning,
                            mcpPort = mcpState.port,
                            mcpRequests = mcpState.totalRequests,
                            bookmarks = bookmarks,
                            onNavigateUrl = { viewModel.navigateToInput(it) },
                            onOpenProxyCenter = { showProxySheet = true },
                            onOpenProfileSwitcher = { showProfileSheet = true },
                            onOpenMcpConsole = { onOpenDevTools(6) },
                            onOpenBookmarks = { onNavigate(AppDestination.LIBRARY) }
                        )
                    }
                }
            }

            if (currentTab != null && !isStartPage && (currentTab.verificationPrompt != null || currentTab.compatibilityMode)) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .fillMaxWidth()
                        .border(1.dp, CobaltWarning.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        .testTag("verification_compat_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                CobaltIcons.VerifiedUser,
                                contentDescription = null,
                                tint = CobaltWarning,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = currentTab.verificationPrompt
                                    ?: "Compatibility Mode ON — clean WebView, GPU & 3P cookies active for verification widgets.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { viewModel.openActiveTabInExternalBrowser(context) },
                                modifier = Modifier.testTag("banner_open_external_browser_btn")
                            ) {
                                Text("System Browser")
                            }
                            TextButton(
                                onClick = { viewModel.toggleCompatibilityModeForActiveTab() },
                                modifier = Modifier.testTag("banner_toggle_compat_btn")
                            ) {
                                Text(if (currentTab.compatibilityMode) "Exit Compat" else "Compat Mode")
                            }
                            if (currentTab.verificationPrompt != null) {
                                TextButton(
                                    onClick = { viewModel.dismissVerificationPrompt(currentTab.id) },
                                    modifier = Modifier.testTag("banner_dismiss_verify_btn")
                                ) {
                                    Text("Done")
                                }
                            }
                        }
                    }
                }
            }

            if (showTabSwitcher) {
                TabSwitcherOverlay(
                    tabs = tabs,
                    activeTabId = currentTab?.id,
                    profiles = profiles.associateBy { it.id },
                    memoryPssMb = memoryTelemetry.processPssMb,
                    onSelectTab = {
                        viewModel.selectTab(it)
                        showTabSwitcher = false
                    },
                    onCloseTab = { viewModel.closeTab(it) },
                    onTogglePin = { viewModel.toggleTabPinned(it) },
                    onHibernateTab = { viewModel.hibernateTabById(it) },
                    onHibernateIdle = { viewModel.hibernateIdleTabs(forceAllNonActive = false) },
                    onNewTab = {
                        viewModel.openNewTab()
                        showTabSwitcher = false
                    },
                    onSaveSnapshot = { showSaveSnapshotDialog = true },
                    onDismiss = { showTabSwitcher = false }
                )
            }
        }

        if (uiSettings.bottomAddressBar) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            toolbarContent()
        }
    }

    if (showPowerMenu) {
        val stealthProfileId = profiles.firstOrNull { it.isIncognito }?.id
        ChromePowerMenuSheet(
            currentTab = currentTab,
            isBookmarked = isBookmarked,
            backgroundEngineEnabled = uiSettings.backgroundEngineEnabled,
            mcpRunning = mcpState.isRunning,
            mcpPort = mcpState.port,
            proxyCount = proxies.size,
            ramMb = memoryTelemetry.processPssMb,
            onDismiss = { showPowerMenu = false },
            onForward = { viewModel.goForward() },
            onToggleBookmark = { viewModel.toggleBookmarkForCurrentTab() },
            onShare = { viewModel.shareActiveTab(context) },
            onTranslate = { viewModel.translateActiveTab() },
            onReloadOrStop = { viewModel.reloadOrStop() },
            onZoomDelta = { viewModel.adjustActiveTabTextZoom(it) },
            onZoomReset = { viewModel.resetActiveTabTextZoom() },
            onNewTab = { viewModel.openNewTab() },
            onNewIncognitoTab = {
                if (stealthProfileId != null) {
                    viewModel.switchProfile(stealthProfileId)
                    viewModel.openNewTab(profileId = stealthProfileId, inBackground = false)
                } else {
                    viewModel.openNewTab()
                }
            },
            onToggleDesktop = { viewModel.toggleDesktopModeForActiveTab() },
            onToggleForceDark = { viewModel.toggleForceDarkForActiveTab() },
            onFindInPage = { viewModel.setFindInPageVisible(true) },
            onToggleReaderMode = { viewModel.toggleReaderModeForActiveTab() },
            onElementZapper = { viewModel.activateElementZapperForActiveTab() },
            onToggleMute = { currentTab?.let { viewModel.toggleTabMuted(it.id) } },
            onToggleNoImages = { viewModel.toggleImageBlockingForActiveTab() },
            onTogglePin = { currentTab?.let { viewModel.toggleTabPinned(it.id) } },
            onToggleCompatMode = { viewModel.toggleCompatibilityModeForActiveTab() },
            onOpenExternalBrowser = { viewModel.openActiveTabInExternalBrowser(context) },
            onExportPdf = { viewModel.exportActiveTabPdf(context) },
            onToggleBgEngine = { viewModel.setBackgroundEngineEnabled(!uiSettings.backgroundEngineEnabled) },
            onHibernateIdle = { viewModel.hibernateIdleTabs(forceAllNonActive = true) },
            onOpenDevTools = { onOpenDevTools(0) },
            onOpenMcpConsole = { onOpenDevTools(6) },
            onPinHomeWidget = {
                val ok = CobaltSearchWidgetProvider.requestPinWidget(context)
                if (!ok) {
                    viewModel.showBanner("Long-press your Home Screen -> Widgets -> Cobalt to add")
                }
            },
            onNavigate = onNavigate
        )
    }

    if (showSecuritySheet && currentTab != null) {
        val cookieCount = remember(currentTab.url) { viewModel.getCookiesForCurrentTab().size }
        SiteSecurityInspectorSheet(
            tab = currentTab,
            profile = activeProfile,
            cookieCount = cookieCount,
            onDismiss = { showSecuritySheet = false },
            onOpenCookies = { onNavigate(AppDestination.COOKIES) },
            onClearSiteData = { viewModel.clearSiteDataForUrl(currentTab.url) }
        )
    }

    if (showProfileSheet) {
        QuickProfileSwitcherSheet(
            profiles = profiles,
            activeProfileId = activeProfileId,
            onDismiss = { showProfileSheet = false },
            onSelectProfile = { viewModel.switchProfile(it) },
            onOpenProfileStudio = { onNavigate(AppDestination.PROFILES) }
        )
    }

    if (showProxySheet) {
        QuickProxySwitcherSheet(
            proxies = proxies,
            activeProxyId = activeProfile?.proxyId,
            isSyncing = isSyncingProxies,
            onDismiss = { showProxySheet = false },
            onSelectProxy = { viewModel.assignProxyToActiveProfile(it) },
            onSyncPublicProxies = { viewModel.syncLivePublicProxies("ALL", autoConnectFastest = true) },
            onOpenProxyCenter = { onNavigate(AppDestination.PROXIES) }
        )
    }

    if (showSaveSnapshotDialog) {
        var snapName by remember { mutableStateOf("Session ${activeProfile?.name ?: ""}") }
        AlertDialog(
            onDismissRequest = { showSaveSnapshotDialog = false },
            title = { Text("Save Session Snapshot") },
            text = {
                OutlinedTextField(
                    value = snapName,
                    onValueChange = { snapName = it },
                    label = { Text("Snapshot Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveSessionSnapshot(snapName)
                    showSaveSnapshotDialog = false
                }) { Text("Save Tabs + Cookies") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveSnapshotDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PersistentWebViewDeck(
    activeTab: BrowserTab?,
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { ctx -> FrameLayout(ctx) },
        update = { container ->
            val targetWebView = activeTab?.let { tab ->
                viewModel.webViewManager.getOrCreateWebView(tab)
            }
            for (i in container.childCount - 1 downTo 0) {
                val child = container.getChildAt(i)
                if (!viewModel.webViewManager.isWebViewInstanceAlive(child)) {
                    container.removeViewAt(i)
                }
            }
            if (targetWebView != null && targetWebView.parent !== container) {
                (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
                container.addView(
                    targetWebView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
            for (i in 0 until container.childCount) {
                val child = container.getChildAt(i)
                child.visibility = if (child === targetWebView) android.view.View.VISIBLE else android.view.View.GONE
            }
            container.visibility = if (targetWebView != null) android.view.View.VISIBLE else android.view.View.GONE
        },
        modifier = modifier
    )
}

@Composable
private fun RendererRecoveryCard(
    url: String,
    errorMessage: String,
    onReload: () -> Unit,
    onSafeModeReload: () -> Unit,
    onNewTab: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Renderer stopped",
                    tint = CobaltWarning,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "Tab Renderer Interrupted",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (url.isNotBlank()) {
                    Text(
                        text = url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onReload,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recover_reload_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reload Tab")
                }
                OutlinedButton(
                    onClick = onSafeModeReload,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recover_safemode_button")
                ) {
                    Text("Reload in Safe Mode (No Scripts / Shield)")
                }
                TextButton(
                    onClick = onNewTab,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recover_newtab_button")
                ) {
                    Text("Reset to Blank Tab")
                }
            }
        }
    }
}

@Composable
private fun ChromeDockIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    tint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(
                if (enabled) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainer
            )
            .border(
                width = 1.dp,
                color = if (enabled) MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = CircleShape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun OmniboxBar(
    currentUrl: String,
    isHttps: Boolean,
    isLoading: Boolean,
    isBookmarked: Boolean,
    swipeTabsEnabled: Boolean,
    profileGlyph: String,
    profileColor: Color,
    isIncognito: Boolean,
    proxyLabel: String,
    isProxyActive: Boolean,
    onNavigateUrl: (String) -> Unit,
    onReloadOrStop: () -> Unit,
    onToggleBookmark: () -> Unit,
    onSwipeTabDelta: (Int) -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenProfileSheet: () -> Unit,
    onOpenProxySheet: () -> Unit
) {
    var text by remember { mutableStateOf(currentUrl) }
    var isFocused by remember { mutableStateOf(false) }
    var dragAccum by remember { mutableFloatStateOf(0f) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(currentUrl) {
        if (!isFocused) {
            text = if (currentUrl == "cobalt://home") "" else currentUrl
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Profile Hot-Switch Pill
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(if (isIncognito) CobaltIncognito.copy(alpha = 0.24f) else profileColor.copy(alpha = 0.2f))
                .border(1.2.dp, if (isIncognito) CobaltIncognito else profileColor, RoundedCornerShape(12.dp))
                .clickable { onOpenProfileSheet() }
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("profile_badge_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = profileGlyph.take(4),
                style = MaterialTheme.typography.labelSmall,
                color = if (isIncognito) CobaltIncognito else profileColor,
                fontWeight = FontWeight.Bold
            )
        }

        // URL Input Pill (Chrome-style with horizontal swipe tab switching)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .border(
                    width = 1.2.dp,
                    color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(22.dp)
                )
                .pointerInput(swipeTabsEnabled, isFocused) {
                    if (swipeTabsEnabled && !isFocused) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragAccum > 75f) onSwipeTabDelta(-1)
                                else if (dragAccum < -75f) onSwipeTabDelta(1)
                                dragAccum = 0f
                            },
                            onDragCancel = { dragAccum = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                dragAccum += dragAmount
                            }
                        )
                    }
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp)
            ) {
                IconButton(
                    onClick = onOpenSecurity,
                    modifier = Modifier.testTag("security_padlock_button")
                ) {
                    Icon(
                        imageVector = if (isHttps || currentUrl == "cobalt://home") Icons.Default.Lock else CobaltIcons.LockOpen,
                        contentDescription = "Site Security",
                        tint = if (isHttps || currentUrl == "cobalt://home") CobaltSuccess else CobaltWarning,
                        modifier = Modifier.size(17.dp)
                    )
                }

                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            focusManager.clearFocus()
                            onNavigateUrl(text)
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { focusState ->
                            isFocused = focusState.isFocused
                            if (focusState.isFocused) {
                                text = if (currentUrl == "cobalt://home") "" else currentUrl
                            } else {
                                text = if (currentUrl == "cobalt://home") "" else currentUrl
                            }
                        }
                        .testTag("omnibox_url_input")
                ) { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) {
                            Text(
                                "Search or type URL...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        innerTextField()
                    }
                }

                if (isFocused && text.isNotEmpty()) {
                    IconButton(onClick = { text = "" }) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear URL",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(onClick = onToggleBookmark) {
                        Icon(
                            imageVector = if (isBookmarked) CobaltIcons.Bookmark else CobaltIcons.BookmarkBorder,
                            contentDescription = "Bookmark Page",
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = {
                        if (isFocused) {
                            focusManager.clearFocus()
                            onNavigateUrl(text)
                        } else {
                            onReloadOrStop()
                        }
                    },
                    modifier = Modifier.testTag("omnibox_reload_button")
                ) {
                    Icon(
                        imageVector = if (isLoading) Icons.Default.Close else Icons.Default.Refresh,
                        contentDescription = if (isLoading) "Stop" else "Reload",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Proxy Hot-Switch Pill
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(if (isProxyActive) CobaltSuccess.copy(alpha = 0.22f) else MaterialTheme.colorScheme.secondaryContainer)
                .border(
                    width = 1.2.dp,
                    color = if (isProxyActive) CobaltSuccess else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable { onOpenProxySheet() }
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("proxy_badge_button"),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isProxyActive) CobaltSuccess else MaterialTheme.colorScheme.onSecondaryContainer)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isProxyActive) "PRX" else "DIR",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isProxyActive) CobaltSuccess else MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun FindInPageBar(
    onQueryChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                onQueryChange(it)
            },
            placeholder = { Text("Find in page...") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onPrev) {
            Icon(CobaltIcons.KeyboardArrowUp, contentDescription = "Previous Match")
        }
        IconButton(onClick = onNext) {
            Icon(CobaltIcons.KeyboardArrowDown, contentDescription = "Next Match")
        }
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = "Close Find")
        }
    }
}

@Composable
private fun TabSwitcherOverlay(
    tabs: List<BrowserTab>,
    activeTabId: String?,
    profiles: Map<Long, com.example.data.model.BrowserProfile>,
    memoryPssMb: Int,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onHibernateTab: (String) -> Unit,
    onHibernateIdle: () -> Unit,
    onNewTab: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onDismiss: () -> Unit
) {
    val sleepingCount = tabs.count { it.isHibernated }
    val liveCount = (tabs.size - sleepingCount).coerceAtLeast(0)
    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.97f),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Open Tabs (${tabs.size})", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "$memoryPssMb MB RAM • $liveCount live / $sleepingCount sleeping",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onHibernateIdle) {
                        Icon(CobaltIcons.CleaningServices, contentDescription = "Purge Idle Tabs")
                    }
                    IconButton(onClick = onSaveSnapshot) {
                        Icon(CobaltIcons.Save, contentDescription = "Save Session Snapshot")
                    }
                    IconButton(onClick = onNewTab) {
                        Icon(Icons.Default.Add, contentDescription = "New Tab")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close Tab Switcher")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(160.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(tabs, key = { it.id }) { tab ->
                    val prof = profiles[tab.profileId]
                    val accent = prof?.let { Color(it.colorHex) } ?: MaterialTheme.colorScheme.primary
                    val isSelected = tab.id == activeTabId
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectTab(tab.id) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        color = accent.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            prof?.badgeGlyph ?: "TAB",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accent,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (tab.isHibernated) {
                                        Surface(
                                            color = CobaltWarning.copy(alpha = 0.18f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                "ZZZ",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CobaltWarning,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = { onCloseTab(tab.id) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close Tab", modifier = Modifier.size(16.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(CobaltIcons.Public, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    tab.title.ifBlank { "New Tab" },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                tab.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(onClick = { onTogglePin(tab.id) }) {
                                    Icon(
                                        CobaltIcons.PushPin,
                                        contentDescription = if (tab.isPinnedKeepAlive) "Unpin" else "Pin Keep-Alive",
                                        tint = if (tab.isPinnedKeepAlive) CobaltSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (!tab.isHibernated && !isSelected) {
                                    IconButton(onClick = { onHibernateTab(tab.id) }) {
                                        Icon(
                                            CobaltIcons.Bedtime,
                                            contentDescription = "Hibernate Tab",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
