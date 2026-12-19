package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.theme.CobaltIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.CookieItem
import com.example.ui.BrowserViewModel
import com.example.ui.theme.CobaltDanger

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionCookiesScreen(
    viewModel: BrowserViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val snapshots by viewModel.sessionSnapshots.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var domainUrl by remember(activeTab?.url) {
        mutableStateOf(activeTab?.url?.takeIf { it.startsWith("http") } ?: "https://www.google.com")
    }
    var refreshNonce by remember { mutableIntStateOf(0) }
    val cookies = remember(domainUrl, activeProfile?.profileKey, refreshNonce) {
        viewModel.getCookiesForUrl(domainUrl)
    }

    var editingCookie by remember { mutableStateOf<CookieItem?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showSaveSnapshotDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Session & Cookie Vault") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (selectedTabIndex == 0) {
                        IconButton(onClick = { showImportDialog = true }) {
                            Icon(CobaltIcons.Upload, contentDescription = "Import Cookies")
                        }
                        IconButton(onClick = {
                            editingCookie = CookieItem(
                                name = "",
                                value = "",
                                domain = viewModel.cookieSessionManager.extractHost(domainUrl),
                                secure = domainUrl.startsWith("https")
                            )
                        }) {
                            Icon(Icons.Default.Add, contentDescription = "Add Cookie")
                        }
                    } else {
                        IconButton(onClick = { showSaveSnapshotDialog = true }) {
                            Icon(CobaltIcons.Save, contentDescription = "Save Session Snapshot")
                        }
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
        ) {
            TabRow(selectedTabIndex = selectedTabIndex) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { selectedTabIndex = 0 },
                    text = { Text("Live Cookies (${cookies.size})") }
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = { selectedTabIndex = 1 },
                    text = { Text("Session Snapshots (${snapshots.size})") }
                )
            }

            if (selectedTabIndex == 0) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Profile: ${activeProfile?.name ?: "Default"} (${activeProfile?.profileKey ?: ""})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = domainUrl,
                                        onValueChange = { domainUrl = it },
                                        label = { Text("Inspect URL / Origin") },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { refreshNonce++ }) {
                                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Cookies")
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            val json = viewModel.cookieSessionManager.exportCookiesAsJson(cookies)
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Cookies JSON", json))
                                            viewModel.showBanner("Copied ${cookies.size} cookies as JSON")
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(CobaltIcons.ContentCopy, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("JSON")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val txt = viewModel.cookieSessionManager.exportCookiesAsNetscape(cookies)
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Netscape Cookies", txt))
                                            viewModel.showBanner("Copied Netscape cookies.txt")
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(CobaltIcons.ContentCopy, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Netscape")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.clearAllCookiesForActiveProfile()
                                            refreshNonce++
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CobaltDanger),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(CobaltIcons.DeleteSweep, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Nuke")
                                    }
                                }
                            }
                        }
                    }

                    if (cookies.isEmpty()) {
                        item {
                            Text(
                                "No cookies found for this URL in the active profile. Tap + to inject a cookie or Upload to import JSON / Netscape cookies.txt.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 20.dp)
                            )
                        }
                    }

                    items(cookies, key = { "${it.domain}:${it.name}" }) { cookie ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cookie.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        cookie.value,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${cookie.domain} • ${cookie.path}" + if (cookie.secure) " • Secure" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { editingCookie = cookie }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Cookie")
                                }
                                IconButton(onClick = {
                                    viewModel.deleteCookieForActiveProfile(domainUrl, cookie.name)
                                    refreshNonce++
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Cookie")
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Button(
                            onClick = { showSaveSnapshotDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(CobaltIcons.Save, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Capture Current Tabs & Cookies Snapshot")
                        }
                    }

                    items(snapshots, key = { it.id }) { snap ->
                        val tabCount = remember(snap.tabsJson) {
                            viewModel.cookieSessionManager.deserializeTabs(snap.tabsJson).size
                        }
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
                                    Text(snap.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "$tabCount tabs • Profile ID ${snap.profileId}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = {
                                    viewModel.restoreSessionSnapshot(snap)
                                    onBack()
                                }) {
                                    Icon(CobaltIcons.Restore, contentDescription = "Restore Snapshot")
                                }
                                IconButton(onClick = { viewModel.deleteSessionSnapshot(snap.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Snapshot")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingCookie?.let { initial ->
        var name by remember { mutableStateOf(initial.name) }
        var value by remember { mutableStateOf(initial.value) }
        var domain by remember { mutableStateOf(initial.domain) }
        var path by remember { mutableStateOf(initial.path) }
        var secure by remember { mutableStateOf(initial.secure) }
        var httpOnly by remember { mutableStateOf(initial.httpOnly) }

        AlertDialog(
            onDismissRequest = { editingCookie = null },
            title = { Text(if (initial.name.isBlank()) "Inject Cookie" else "Edit Cookie") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Value") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = domain, onValueChange = { domain = it }, label = { Text("Domain") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = path, onValueChange = { path = it }, label = { Text("Path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Secure", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = secure, onCheckedChange = { secure = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("HttpOnly", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = httpOnly, onCheckedChange = { httpOnly = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        viewModel.saveCookieForActiveProfile(
                            domainUrl,
                            CookieItem(name.trim(), value, domain.trim(), path.ifBlank { "/" }, secure, httpOnly)
                        )
                        refreshNonce++
                        editingCookie = null
                    }
                ) { Text("Set Cookie") }
            },
            dismissButton = {
                TextButton(onClick = { editingCookie = null }) { Text("Cancel") }
            }
        )
    }

    if (showImportDialog) {
        var payload by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Session Cookies") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste JSON array ([{\"name\":\"sid\",\"value\":\"...\"}]), Netscape cookies.txt, or raw header string (k=v; k2=v2).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = payload,
                        onValueChange = { payload = it },
                        minLines = 5,
                        textStyle = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.importCookiesForActiveProfile(domainUrl, payload)
                    refreshNonce++
                    showImportDialog = false
                }) { Text("Inject") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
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
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveSnapshotDialog = false }) { Text("Cancel") }
            }
        )
    }
}
