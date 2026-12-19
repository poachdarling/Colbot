package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.CookieItem
import com.example.ui.BrowserViewModel
import com.example.ui.theme.CobaltIcons
import com.example.widget.CobaltSearchWidgetProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevToolsSheet(
    viewModel: BrowserViewModel,
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val consoleMap by viewModel.consoleLogs.collectAsStateWithLifecycle()
    val networkMap by viewModel.networkLogs.collectAsStateWithLifecycle()
    val memoryTelemetry by viewModel.memoryTelemetry.collectAsStateWithLifecycle()
    val storageFootprint by viewModel.storageFootprint.collectAsStateWithLifecycle()
    val mcpState by viewModel.mcpState.collectAsStateWithLifecycle()
    val uiSettings by viewModel.uiSettings.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val tabId = activeTab?.id.orEmpty()
    val consoleLogs = consoleMap[tabId].orEmpty()
    val networkLogs = networkMap[tabId].orEmpty()

    var selectedDevTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 7)) }
    var storageItems by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var cookieItems by remember { mutableStateOf<List<CookieItem>>(emptyList()) }
    var storageType by remember { mutableStateOf("localStorage") }
    var pageSource by remember { mutableStateOf("") }
    var perfJson by remember { mutableStateOf("") }
    var techJson by remember { mutableStateOf("") }
    var wireframeOn by remember { mutableStateOf(false) }

    fun refreshStorageAndCookies() {
        if (storageType == "cookies") {
            cookieItems = viewModel.getCookiesForCurrentTab()
        } else {
            viewModel.fetchWebStorage(storageType) { storageItems = it }
        }
    }

    LaunchedEffect(selectedDevTab, tabId, storageType) {
        when (selectedDevTab) {
            2 -> viewModel.fetchPageSource { pageSource = it }
            3 -> refreshStorageAndCookies()
            4 -> viewModel.runPerformanceAudit { perfJson = it }
            5 -> viewModel.inspectPageTech { techJson = it }
            7 -> viewModel.refreshStorageFootprint()
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(580.dp)
                .padding(horizontal = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Cobalt DevTools Pro", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (mcpState.isRunning) "MCP :${mcpState.port} LIVE • ${memoryTelemetry.processPssMb} MB RAM" else "MCP OFF • ${memoryTelemetry.processPssMb} MB RAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = { viewModel.clearDevToolsLogsForActiveTab() }) {
                    Icon(CobaltIcons.DeleteSweep, contentDescription = "Clear Logs")
                }
            }

            ScrollableTabRow(selectedTabIndex = selectedDevTab, edgePadding = 0.dp) {
                Tab(selected = selectedDevTab == 0, onClick = { selectedDevTab = 0 }, text = { Text("Console (${consoleLogs.size})") })
                Tab(selected = selectedDevTab == 1, onClick = { selectedDevTab = 1 }, text = { Text("Net (${networkLogs.size})") })
                Tab(selected = selectedDevTab == 2, onClick = { selectedDevTab = 2 }, text = { Text("DOM / CSS") })
                Tab(selected = selectedDevTab == 3, onClick = { selectedDevTab = 3 }, text = { Text("Storage") })
                Tab(selected = selectedDevTab == 4, onClick = { selectedDevTab = 4 }, text = { Text("Perf / Audit") })
                Tab(selected = selectedDevTab == 5, onClick = { selectedDevTab = 5 }, text = { Text("Tech / FP") })
                Tab(selected = selectedDevTab == 6, onClick = { selectedDevTab = 6 }, text = { Text("MCP :${mcpState.port}") })
                Tab(selected = selectedDevTab == 7, onClick = { selectedDevTab = 7 }, text = { Text("Craft") })
                Tab(selected = selectedDevTab == 8, onClick = { selectedDevTab = 8 }, text = { Text("Engine / Disk") })
            }

            Spacer(Modifier.height(8.dp))

            when (selectedDevTab) {
                0 -> DevToolsConsoleTab(
                    consoleLogs = consoleLogs,
                    context = context,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                1 -> DevToolsNetworkTab(
                    networkLogs = networkLogs,
                    context = context,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                2 -> DevToolsDomInspectorTab(
                    pageSource = pageSource,
                    onRefreshSource = { viewModel.fetchPageSource { pageSource = it } },
                    context = context,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                3 -> DevToolsStorageAndCookiesTab(
                    storageType = storageType,
                    storageItems = storageItems,
                    cookies = cookieItems,
                    currentUrl = activeTab?.url.orEmpty(),
                    onChangeStorageType = { storageType = it },
                    onRefresh = { refreshStorageAndCookies() },
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                4 -> DevToolsPerfAuditTab(
                    perfJson = perfJson,
                    wireframeEnabled = wireframeOn,
                    onToggleWireframe = {
                        wireframeOn = it
                        viewModel.toggleLayoutWireframe(it)
                    },
                    onRunAudit = { viewModel.runPerformanceAudit { perfJson = it } },
                    onLaunchZapper = {
                        viewModel.activateElementZapperForActiveTab()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                5 -> DevToolsTechFingerprintTab(
                    techJson = techJson,
                    onRefresh = { viewModel.inspectPageTech { techJson = it } },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                6 -> DevToolsMcpServerTab(
                    mcpState = mcpState,
                    uiSettings = uiSettings,
                    context = context,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                7 -> DevToolsCraftStudioTab(
                    activeTabUrl = activeTab?.url.orEmpty(),
                    activeTabTitle = activeTab?.title.orEmpty(),
                    context = context,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                8 -> {
                    val liveCount = tabs.count { !it.isHibernated }
                    val sleepingCount = tabs.count { it.isHibernated }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Real-Time Process & RAM Telemetry", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Total Process PSS: ${memoryTelemetry.processPssMb} MB • System Free: ${memoryTelemetry.systemAvailMb} MB",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "Java Heap: ${memoryTelemetry.javaHeapUsedMb}/${memoryTelemetry.javaHeapMaxMb} MB • Native Heap: ${memoryTelemetry.nativeHeapMb} MB",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Renderers: $liveCount live / $sleepingCount sleeping (${tabs.size} total tabs)",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("On-Device Storage Breakdown", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "App Data: ${String.format("%.1f", storageFootprint.totalDataMb)} MB • Cache: ${String.format("%.1f", storageFootprint.cacheMb)} MB • WebView: ${String.format("%.1f", storageFootprint.webViewMb)} MB",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "Saved Tab Bundles: ${String.format("%.2f", storageFootprint.tabStatesMb)} MB • Legacy Leftovers: ${String.format("%.2f", storageFootprint.legacyLeftoversMb)} MB",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { viewModel.hibernateIdleTabs(forceAllNonActive = true) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(CobaltIcons.CleaningServices, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Purge RAM")
                            }
                            Button(
                                onClick = { viewModel.purgeStorageAndCache() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(CobaltIcons.Storage, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Clean Disk")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { viewModel.exportActiveTabPdf(context) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(CobaltIcons.PictureAsPdf, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Save PDF")
                            }
                            OutlinedButton(
                                onClick = {
                                    val ok = CobaltSearchWidgetProvider.requestPinWidget(context)
                                    if (!ok) viewModel.showBanner("Long-press Home Screen -> Widgets -> Cobalt")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(CobaltIcons.Widgets, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Pin Widget")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { viewModel.setBackgroundEngineEnabled(!uiSettings.backgroundEngineEnabled) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(CobaltIcons.Memory, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (uiSettings.backgroundEngineEnabled) "Stop Bg" else "Run in Bg")
                            }
                            OutlinedButton(
                                onClick = { viewModel.sendQuickTabNotification() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(CobaltIcons.NotificationsActive, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Tab Notif")
                            }
                        }
                    }
                }
            }
        }
    }
}
