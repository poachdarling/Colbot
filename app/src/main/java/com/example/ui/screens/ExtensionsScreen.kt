package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import com.example.ui.theme.CobaltIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ExtensionEntity
import com.example.ui.BrowserViewModel
import com.example.ui.theme.CobaltDanger
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    viewModel: BrowserViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val extensions by viewModel.extensions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var editingExt by remember { mutableStateOf<ExtensionEntity?>(null) }
    var showUrlInstall by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { content ->
                viewModel.importUserscriptSource(content)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Extensions & Userscripts") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showUrlInstall = true }) {
                        Icon(CobaltIcons.CloudDownload, contentDescription = "Install from URL")
                    }
                    IconButton(onClick = { filePickerLauncher.launch(arrayOf("text/*", "application/javascript", "*/*")) }) {
                        Icon(CobaltIcons.FileOpen, contentDescription = "Import .user.js File")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                editingExt = ExtensionEntity(
                    name = "New Userscript",
                    description = "Custom JS/CSS extension",
                    scriptCode = "// ==UserScript==\n// @name New Userscript\n// @match *://*/*\n// @run-at document-end\n// ==/UserScript==\nconsole.log('Cobalt extension active!');"
                )
            }) {
                Icon(Icons.Default.Add, contentDescription = "Create Extension")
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
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Userscript & Content Extension Runtime", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Supports Tampermonkey ==UserScript== metadata, document-start injection, CSS rules, network domain blocking, and GM_* storage & cross-origin fetch APIs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(extensions, key = { it.id }) { ext ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    ext.iconGlyph.take(3),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${ext.name} v${ext.version}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${ext.runAt} • Scope: ${ext.profileScope} • ${ext.matchPatterns.lines().firstOrNull() ?: "*://*/*"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Switch(
                                checked = ext.isEnabled,
                                onCheckedChange = { viewModel.toggleExtension(ext) }
                            )
                        }

                        if (ext.description.isNotBlank()) {
                            Text(
                                ext.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(onClick = {
                                viewModel.runExtensionOnActiveTab(ext)
                            }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Run on Tab")
                            }

                            Row {
                                IconButton(onClick = { editingExt = ext }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Extension")
                                }
                                IconButton(onClick = { viewModel.deleteExtension(ext) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Extension")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingExt?.let { initial ->
        ExtensionEditorDialog(
            initial = initial,
            onDismiss = { editingExt = null },
            onSave = { updated ->
                viewModel.saveExtension(updated)
                editingExt = null
            }
        )
    }

    if (showUrlInstall) {
        var scriptUrl by remember { mutableStateOf("") }
        var errorText by remember { mutableStateOf<String?>(null) }
        var loading by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!loading) showUrlInstall = false },
            title = { Text("Install Userscript from URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = scriptUrl,
                        onValueChange = { scriptUrl = it },
                        label = { Text("https://.../script.user.js") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    errorText?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = CobaltDanger)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !loading && scriptUrl.startsWith("http"),
                    onClick = {
                        loading = true
                        errorText = null
                        scope.launch {
                            val res = viewModel.installUserscriptFromUrl(scriptUrl.trim())
                            loading = false
                            res.onSuccess {
                                viewModel.showBanner("Installed '$it'")
                                showUrlInstall = false
                            }.onFailure { err ->
                                errorText = err.message ?: "Failed to fetch script"
                            }
                        }
                    }
                ) {
                    Text(if (loading) "Installing..." else "Install")
                }
            },
            dismissButton = {
                TextButton(enabled = !loading, onClick = { showUrlInstall = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ExtensionEditorDialog(
    initial: ExtensionEntity,
    onDismiss: () -> Unit,
    onSave: (ExtensionEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var version by remember { mutableStateOf(initial.version) }
    var description by remember { mutableStateOf(initial.description) }
    var runAt by remember { mutableStateOf(initial.runAt) }
    var profileScope by remember { mutableStateOf(initial.profileScope) }
    var matchPatterns by remember { mutableStateOf(initial.matchPatterns) }
    var excludePatterns by remember { mutableStateOf(initial.excludePatterns) }
    var blockDomains by remember { mutableStateOf(initial.blockDomains) }
    var cssCode by remember { mutableStateOf(initial.cssCode) }
    var scriptCode by remember { mutableStateOf(initial.scriptCode) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New Extension" else "Edit Extension") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Extension Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = version,
                        onValueChange = { version = it },
                        label = { Text("Version") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = profileScope,
                        onValueChange = { profileScope = it },
                        label = { Text("Profile Scope (ALL or IDs)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.5f)
                    )
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Injection Stage (@run-at)", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("document-start", "document-end", "document-idle").forEach { stage ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (runAt == stage) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { runAt = stage }
                        ) {
                            Text(stage, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                        }
                    }
                }

                OutlinedTextField(
                    value = matchPatterns,
                    onValueChange = { matchPatterns = it },
                    label = { Text("Match URL Patterns (one per line)") },
                    minLines = 2,
                    textStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = excludePatterns,
                    onValueChange = { excludePatterns = it },
                    label = { Text("Exclude URL Patterns") },
                    minLines = 1,
                    textStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = blockDomains,
                    onValueChange = { blockDomains = it },
                    label = { Text("Blocked Domains / Substrings (one per line)") },
                    minLines = 2,
                    textStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cssCode,
                    onValueChange = { cssCode = it },
                    label = { Text("Injected CSS Stylesheet") },
                    minLines = 3,
                    textStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = scriptCode,
                    onValueChange = { scriptCode = it },
                    label = { Text("JavaScript Code (GM_* APIs available)") },
                    minLines = 6,
                    textStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    initial.copy(
                        name = name.ifBlank { "Extension" },
                        version = version.ifBlank { "1.0.0" },
                        description = description,
                        runAt = runAt,
                        profileScope = profileScope.ifBlank { "ALL" },
                        matchPatterns = matchPatterns.ifBlank { "*://*/*" },
                        excludePatterns = excludePatterns,
                        blockDomains = blockDomains,
                        cssCode = cssCode,
                        scriptCode = scriptCode,
                        iconGlyph = name.take(3).uppercase().ifBlank { "EXT" }
                    )
                )
            }) { Text("Save Extension") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
