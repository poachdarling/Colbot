package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import com.example.ui.theme.CobaltIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ProxyConfigEntity
import com.example.engine.ProxyTestResult
import com.example.ui.BrowserViewModel
import com.example.ui.theme.CobaltDanger
import com.example.ui.theme.CobaltSuccess
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxyScreen(
    viewModel: BrowserViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val proxies by viewModel.proxies.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val proxyStatus by viewModel.proxyStatus.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncingProxies.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var editingProxy by remember { mutableStateOf<ProxyConfigEntity?>(null) }
    var showBulkImport by remember { mutableStateOf(false) }
    var syncProtoFilter by remember { mutableStateOf("ALL") }
    val testResults = remember { mutableStateMapOf<Long, ProxyTestResult>() }
    val testingIds = remember { mutableStateMapOf<Long, Boolean>() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Proxy & Network Engine") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showBulkImport = true }) {
                        Icon(CobaltIcons.UploadFile, contentDescription = "Bulk Import Proxies")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                editingProxy = ProxyConfigEntity(
                    name = "Proxy ${proxies.size + 1}",
                    protocol = "SOCKS5",
                    host = "",
                    port = 1080
                )
            }) {
                Icon(Icons.Default.Add, contentDescription = "Add Proxy")
            }
        },
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Active Engine Telemetry", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Profile: ${activeProfile?.name ?: "Default"} • Routing: ${proxyStatus.activeProxy?.let { "${it.name} (${it.protocol})" } ?: "DIRECT"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (proxyStatus.activeProxy != null) CobaltSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (proxyStatus.isRelayRunning) {
                                "Local Relay Active on 127.0.0.1:${proxyStatus.relayPort} • Tunneled ${(proxyStatus.bytesTunneled / 1024)} KB"
                            } else {
                                "WebKit Proxy Override Supported: ${proxyStatus.isOverrideSupported}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        proxyStatus.lastError?.let { err ->
                            Text("Last Error: $err", style = MaterialTheme.typography.labelSmall, color = CobaltDanger)
                        }
                    }
                }
            }

            // Built-in Live Proxy Discovery & Auto-Connect Panel
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No Proxy? 12+ Free Built-in Servers & Live Sync", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Connect immediately to 12 pre-installed free encrypted DoH privacy & ad-blocking tunnels below, or fetch & benchmark live public HTTP/SOCKS servers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf("ALL", "HTTP", "SOCKS5", "SOCKS4").forEach { proto ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (syncProtoFilter == proto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { syncProtoFilter = proto }
                                ) {
                                    Text(
                                        proto,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (syncProtoFilter == proto) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { viewModel.syncLivePublicProxies(syncProtoFilter, autoConnectFastest = false) },
                                enabled = !isSyncing,
                                modifier = Modifier.weight(1f).testTag("sync_public_proxies_button")
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Testing...")
                                } else {
                                    Icon(CobaltIcons.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Fetch Live Proxies")
                                }
                            }
                            OutlinedButton(
                                onClick = { viewModel.autoConnectFastestProxy() },
                                enabled = !isSyncing && proxies.isNotEmpty(),
                                modifier = Modifier.weight(1f).testTag("auto_connect_fastest_button")
                            ) {
                                Icon(CobaltIcons.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Fastest")
                            }
                        }
                    }
                }
            }

            item {
                val isDirect = activeProfile?.proxyId == null
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isDirect) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { viewModel.assignProxyToActiveProfile(null) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Direct Connection (Bypass All Proxies)", style = MaterialTheme.typography.titleSmall)
                            Text("Standard device network stack", style = MaterialTheme.typography.bodySmall)
                        }
                        if (isDirect) {
                            Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = CobaltSuccess)
                        }
                    }
                }
            }

            items(proxies, key = { it.id }) { proxy ->
                val isAssigned = activeProfile?.proxyId == proxy.id
                val testResult = testResults[proxy.id]
                val isTesting = testingIds[proxy.id] == true

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isAssigned) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isAssigned) 1.5.dp else 1.dp,
                            color = if (isAssigned) CobaltSuccess else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proxy.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (proxy.protocol == "DOH_TUNNEL") {
                                        "BUILT-IN DOH TUNNEL • ${proxy.dohUrl}"
                                    } else {
                                        "${proxy.protocol}://${proxy.host}:${proxy.port}" +
                                            if (proxy.username.isNotBlank()) " (Auth)" else ""
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (proxy.notes.isNotBlank()) {
                                    Text(
                                        proxy.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (isAssigned) {
                                Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = CobaltSuccess)
                            }
                        }

                        if (testResult != null) {
                            Text(
                                text = testResult.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (testResult.success) CobaltSuccess else CobaltDanger
                            )
                        } else if (proxy.lastExitIp != null) {
                            Text(
                                text = "Verified: ${proxy.lastLatencyMs ?: 0}ms • Exit IP ${proxy.lastExitIp}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CobaltSuccess
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.assignProxyToActiveProfile(proxy.id) },
                                    enabled = !isAssigned
                                ) {
                                    Text(if (isAssigned) "Assigned" else "Use Proxy")
                                }
                                OutlinedButton(
                                    onClick = {
                                        testingIds[proxy.id] = true
                                        scope.launch {
                                            testResults[proxy.id] = viewModel.testProxy(proxy)
                                            testingIds[proxy.id] = false
                                        }
                                    },
                                    enabled = !isTesting
                                ) {
                                    Icon(CobaltIcons.NetworkCheck, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                    Text(if (isTesting) "Testing..." else "Test")
                                }
                            }

                            Row {
                                IconButton(onClick = { editingProxy = proxy }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Proxy")
                                }
                                IconButton(onClick = { viewModel.deleteProxy(proxy) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Proxy")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingProxy?.let { initial ->
        ProxyEditorDialog(
            initial = initial,
            onDismiss = { editingProxy = null },
            onSave = { updated ->
                viewModel.saveProxy(updated)
                editingProxy = null
            }
        )
    }

    if (showBulkImport) {
        var raw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBulkImport = false },
            title = { Text("Bulk Import Proxies") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "One per line: host:port, host:port:user:pass, or socks5://user:pass@host:port",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = raw,
                        onValueChange = { raw = it },
                        minLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.importBulkProxies(raw)
                    showBulkImport = false
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkImport = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProxyEditorDialog(
    initial: ProxyConfigEntity,
    onDismiss: () -> Unit,
    onSave: (ProxyConfigEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var protocol by remember { mutableStateOf(initial.protocol) }
    var host by remember { mutableStateOf(initial.host) }
    var port by remember { mutableStateOf(initial.port.toString()) }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf(initial.password) }
    var dohUrl by remember { mutableStateOf(initial.dohUrl) }
    var bypassRules by remember { mutableStateOf(initial.bypassRules) }
    var reverseBypass by remember { mutableStateOf(initial.reverseBypass) }
    var useLocalBridge by remember { mutableStateOf(initial.useLocalBridge) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Add Proxy Node" else "Edit Proxy Node") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Proxy Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Protocol", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf("DOH_TUNNEL", "HTTP", "HTTPS", "SOCKS4", "SOCKS5").forEach { proto ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (protocol == proto) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .border(
                                    width = if (protocol == proto) 1.dp else 0.dp,
                                    color = if (protocol == proto) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { protocol = proto }
                        ) {
                            Text(proto, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
                        }
                    }
                }
                if (protocol == "DOH_TUNNEL") {
                    OutlinedTextField(
                        value = dohUrl,
                        onValueChange = { dohUrl = it.trim() },
                        label = { Text("DoH Resolver URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it.trim() },
                            label = { Text("Host / IP") },
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = port,
                            onValueChange = { port = it.filter { c -> c.isDigit() } },
                            label = { Text("Port") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password (Optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = bypassRules,
                    onValueChange = { bypassRules = it },
                    label = { Text("Bypass Hosts (comma separated)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Reverse Bypass (Only listed hosts proxied)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = reverseBypass, onCheckedChange = { reverseBypass = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Local Auth/SOCKS Relay Bridge", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = useLocalBridge, onCheckedChange = { useLocalBridge = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pNum = port.toIntOrNull()?.coerceIn(1, 65535) ?: 443
                    val finalHost = if (protocol == "DOH_TUNNEL") {
                        runCatching { java.net.URI(dohUrl).host }.getOrNull().orEmpty().ifBlank { "cloudflare-dns.com" }
                    } else host
                    if (finalHost.isNotBlank()) {
                        onSave(
                            initial.copy(
                                name = name.ifBlank { "$protocol $finalHost" },
                                protocol = protocol,
                                host = finalHost,
                                port = pNum,
                                username = username,
                                password = password,
                                dohEnabled = protocol == "DOH_TUNNEL",
                                dohUrl = dohUrl.ifBlank { "https://cloudflare-dns.com/dns-query" },
                                bypassRules = bypassRules,
                                reverseBypass = reverseBypass,
                                useLocalBridge = useLocalBridge || protocol == "DOH_TUNNEL"
                            )
                        )
                    }
                },
                enabled = protocol == "DOH_TUNNEL" || host.isNotBlank()
            ) { Text("Save Proxy") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
