package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.WebViewCompat
import com.example.data.local.ThemeMode
import com.example.ui.BrowserViewModel
import com.example.ui.theme.CobaltDanger
import com.example.ui.theme.CobaltIcons
import com.example.ui.theme.CobaltSuccess
import com.example.widget.CobaltSearchWidgetProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: BrowserViewModel,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    BackHandler { onBack() }
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Library & Downloads") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (selectedTab == 1) {
                        IconButton(onClick = { viewModel.clearHistoryForActiveProfile() }) {
                            Icon(CobaltIcons.DeleteSweep, contentDescription = "Clear History")
                        }
                    }
                }
            )
        },
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Bookmarks (${bookmarks.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("History (${history.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Downloads (${downloads.size})") })
            }

            when (selectedTab) {
                0 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(bookmarks, key = { it.id }) { bm ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenUrl(bm.url) }
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bm.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(bm.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { viewModel.deleteBookmark(bm.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Bookmark")
                                }
                            }
                        }
                    }
                }
                1 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(history, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenUrl(item.url) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                2 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(downloads, key = { it.id }) { dl ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dl.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${dl.status} • ${dl.downloadedBytes / 1024} KB" +
                                                if (dl.totalBytes > 0) " / ${dl.totalBytes / 1024} KB" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when (dl.status) {
                                                "COMPLETED" -> CobaltSuccess
                                                "FAILED", "CANCELLED" -> CobaltDanger
                                                else -> MaterialTheme.colorScheme.primary
                                            }
                                        )
                                    }
                                    if (dl.status == "COMPLETED") {
                                        IconButton(onClick = { viewModel.downloadEngine.openDownloadedFile(dl) }) {
                                            Icon(CobaltIcons.FolderOpen, contentDescription = "Open File")
                                        }
                                    }
                                }
                                if (dl.status == "DOWNLOADING" && dl.totalBytes > 0) {
                                    LinearProgressIndicator(
                                        progress = { (dl.downloadedBytes.toFloat() / dl.totalBytes.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: BrowserViewModel,
    onBack: () -> Unit,
    onOpenMcpConsole: () -> Unit = {}
) {
    BackHandler { onBack() }
    val settings by viewModel.uiSettings.collectAsStateWithLifecycle()
    val memoryTelemetry by viewModel.memoryTelemetry.collectAsStateWithLifecycle()
    val storageFootprint by viewModel.storageFootprint.collectAsStateWithLifecycle()
    val mcpState by viewModel.mcpState.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val bgStatus by viewModel.backgroundEngineStatus.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val webViewPkg = remember { WebViewCompat.getCurrentWebViewPackage(context) }
    var portText by remember(settings.mcpServerPort) { mutableStateOf(settings.mcpServerPort.toString()) }

    LaunchedEffect(Unit) {
        viewModel.refreshStorageFootprint()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cobalt Engine Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Chromium Engine Runtime", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Package: ${webViewPkg?.packageName ?: "System WebView"} • v${webViewPkg?.versionName ?: "Unknown"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Storage & Size Optimizer Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(CobaltIcons.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Storage & Footprint Optimizer", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        "App Data: ${String.format("%.1f", storageFootprint.totalDataMb)} MB • Cache: ${String.format("%.1f", storageFootprint.cacheMb)} MB • WebView: ${String.format("%.1f", storageFootprint.webViewMb)} MB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Saved Tab States: ${String.format("%.2f", storageFootprint.tabStatesMb)} MB • Legacy Leftovers: ${String.format("%.2f", storageFootprint.legacyLeftoversMb)} MB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { viewModel.purgeStorageAndCache() },
                        modifier = Modifier.fillMaxWidth().testTag("settings_purge_storage_button")
                    ) {
                        Icon(CobaltIcons.CleaningServices, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Purge Cache & Optimize Storage")
                    }
                }
            }

            // Home Screen Widget Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(CobaltIcons.Widgets, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Home Screen Command Widget", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        "Pin Cobalt's 4x2 widget for instant Search, Stealth tabs, live RAM trim, and MCP :${mcpState.port} status.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            val ok = CobaltSearchWidgetProvider.requestPinWidget(context)
                            if (!ok) {
                                viewModel.showBanner("Long-press your Home Screen -> Widgets -> Cobalt to add")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("settings_pin_widget_button")
                    ) {
                        Icon(CobaltIcons.Widgets, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Pin Cobalt Quick Bar Widget")
                    }
                }
            }

            // MCP Server Auto-Start Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            Icon(CobaltIcons.Hub, contentDescription = null, tint = if (mcpState.isRunning) CobaltSuccess else MaterialTheme.colorScheme.onSurfaceVariant)
                            Column {
                                Text("MCP Agent Server (Auto-Start)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (mcpState.isRunning) "LIVE on ${mcpState.bindHost}:${mcpState.port} • ${mcpState.totalRequests} calls" else "Stopped",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (mcpState.isRunning) CobaltSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.mcpServerEnabled,
                            onCheckedChange = { viewModel.setMcpServerEnabled(it) }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { raw -> portText = raw.filter { it.isDigit() }.take(5) },
                            label = { Text("Port (default 1026)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val parsed = portText.toIntOrNull() ?: 1026
                            viewModel.setMcpServerPort(parsed)
                        }) {
                            Text("Apply")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Allow LAN Connections (0.0.0.0)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                mcpState.lanIpAddress?.let { "Device LAN IP: $it:${mcpState.port}" } ?: "Default localhost (127.0.0.1) via adb forward",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.mcpAllowLan,
                            onCheckedChange = { viewModel.setMcpAllowLan(it) }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onBack()
                            onOpenMcpConsole()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(CobaltIcons.Hub, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Open MCP :${mcpState.port} Console & Tools")
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Appearance Theme", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEach { mode ->
                            OutlinedButton(
                                onClick = { viewModel.setThemeMode(mode) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    mode.name,
                                    color = if (settings.themeMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Memory & Tab Hibernation", style = MaterialTheme.typography.titleSmall)
                    val hibernated = tabs.count { it.isHibernated }
                    val live = (tabs.size - hibernated).coerceAtLeast(0)
                    Text(
                        "Process RAM: ${memoryTelemetry.processPssMb} MB PSS • Java ${memoryTelemetry.javaHeapUsedMb} MB • Native ${memoryTelemetry.nativeHeapMb} MB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Active WebViews: $live • Hibernated Tabs: $hibernated",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { viewModel.hibernateIdleTabs(forceAllNonActive = true) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(CobaltIcons.CleaningServices, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Hibernate Idle Tabs & Trim Cache")
                    }
                }
            }

            SettingSwitchCard(
                title = "Background Engine & Notification Controls",
                subtitle = if (bgStatus.isRunning) {
                    "Running (${bgStatus.liveWebViews} live / ${bgStatus.hibernatedTabs} sleeping • ${bgStatus.ramMb} MB) — create tabs from notification"
                } else {
                    "Keep Cobalt alive in background with persistent + New Tab & Trim RAM notification actions"
                },
                checked = settings.backgroundEngineEnabled,
                onCheckedChange = { viewModel.setBackgroundEngineEnabled(it) }
            )

            OutlinedButton(
                onClick = { viewModel.sendQuickTabNotification() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(CobaltIcons.NotificationsActive, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Post Quick-Tab Notification")
            }

            SettingSwitchCard(
                title = "Keep Profile Tabs Warm (No Refresh)",
                subtitle = "Keep each profile's active page loaded in memory when switching profiles so it never reloads",
                checked = settings.keepProfileTabsWarm,
                onCheckedChange = { viewModel.setKeepProfileTabsWarm(it) }
            )

            SettingSwitchCard(
                title = "Ultra-Low RAM Mode",
                subtitle = "Cap background live renderers tightly when extreme memory savings are needed",
                checked = settings.ultraLowRamMode,
                onCheckedChange = { viewModel.setUltraLowRamMode(it) }
            )

            if (!settings.ultraLowRamMode) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Max Live WebView Tabs: ${settings.maxLiveWebViews}", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(4, 8, 12, 16).forEach { cap ->
                                OutlinedButton(
                                    onClick = { viewModel.setMaxLiveWebViews(cap) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        "$cap",
                                        color = if (settings.maxLiveWebViews == cap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SettingSwitchCard(
                title = "Auto-Hibernate on Background / Low RAM",
                subtitle = "Automatically suspend non-pinned tabs when Android requests memory trim",
                checked = settings.autoHibernateOnBackground,
                onCheckedChange = { viewModel.setAutoHibernateOnBackground(it) }
            )

            SettingSwitchCard(
                title = "Global Text-Only Lite Mode (Block Images)",
                subtitle = "Disable image fetching across all tabs to slash data and memory usage",
                checked = settings.blockImagesGlobal,
                onCheckedChange = { viewModel.setBlockImagesGlobal(it) }
            )

            SettingSwitchCard(
                title = "Website Notification Bridge",
                subtitle = "Forward W3C window.Notification alerts from websites to Android notifications",
                checked = settings.webNotificationsEnabled,
                onCheckedChange = { viewModel.setWebNotificationsEnabled(it) }
            )

            SettingSwitchCard(
                title = "Bottom Omnibox & Controls",
                subtitle = "Place the address bar and action dock at the bottom for one-handed ergonomics",
                checked = settings.bottomAddressBar,
                onCheckedChange = { viewModel.setBottomAddressBar(it) }
            )
            SettingSwitchCard(
                title = "Show Horizontal Tab Strip",
                subtitle = "Display quick-switch tab chips above/below the omnibox",
                checked = settings.showTabStrip,
                onCheckedChange = { viewModel.setShowTabStrip(it) }
            )
            SettingSwitchCard(
                title = "Strict Global Ad & Tracker Blocking",
                subtitle = "Enforce blocklists across all profiles regardless of per-profile toggle",
                checked = settings.globalAdBlockStrict,
                onCheckedChange = { viewModel.setGlobalAdBlockStrict(it) }
            )
        }
    }
}

@Composable
private fun SettingSwitchCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
