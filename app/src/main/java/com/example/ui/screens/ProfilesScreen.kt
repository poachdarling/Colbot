package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import com.example.ui.theme.CobaltIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BrowserProfile
import com.example.data.model.ProxyConfigEntity
import com.example.data.model.SearchEngines
import com.example.data.model.UserAgentPresets
import com.example.ui.BrowserViewModel
import com.example.ui.theme.CobaltIncognito
import com.example.ui.theme.CobaltSuccess
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilesScreen(
    viewModel: BrowserViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val proxies by viewModel.proxies.collectAsStateWithLifecycle()
    var editingProfile by remember { mutableStateOf<BrowserProfile?>(null) }

    val multiProfileSupported = remember { viewModel.cookieSessionManager.isMultiProfileSupported() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Multi-Profile Studio") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingProfile = BrowserProfile(
                        profileKey = "cobalt_${UUID.randomUUID().toString().take(8)}",
                        name = "Profile ${profiles.size + 1}",
                        badgeGlyph = "P${profiles.size + 1}"
                    )
                },
                modifier = Modifier.testTag("add_profile_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create Profile")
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
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            CobaltIcons.VerifiedUser,
                            contentDescription = null,
                            tint = CobaltSuccess,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (multiProfileSupported) "Hardware-Isolated Chromium Profiles Active" else "App-Level Profile Isolation Active",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Each profile maintains separate cookies, storage, UA fingerprint, headers, search engine, and proxy routing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(profiles, key = { it.id }) { profile ->
                val isActive = profile.id == activeProfile?.id
                val accent = Color(profile.colorHex)
                val proxyName = profile.proxyId?.let { pid -> proxies.firstOrNull { it.id == pid }?.name } ?: "Direct"

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isActive) 1.5.dp else 1.dp,
                            color = if (isActive) accent else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.2f))
                                    .border(1.5.dp, accent, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    profile.badgeGlyph.take(4),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(profile.name, style = MaterialTheme.typography.titleMedium)
                                    if (profile.isIncognito) {
                                        Surface(color = CobaltIncognito.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                "INCOGNITO",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CobaltIncognito,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    "Proxy: $proxyName • UA: ${profile.userAgentPreset.replace("_", " ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isActive) {
                                Text("CURRENTLY ACTIVE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            } else {
                                Button(
                                    onClick = {
                                        viewModel.switchProfile(profile.id)
                                        onBack()
                                    }
                                ) {
                                    Text("Switch & Browse")
                                }
                            }

                            Row {
                                IconButton(onClick = {
                                    editingProfile = profile.copy(
                                        id = 0,
                                        profileKey = "cobalt_${UUID.randomUUID().toString().take(8)}",
                                        name = "${profile.name} Copy"
                                    )
                                }) {
                                    Icon(CobaltIcons.ContentCopy, contentDescription = "Clone Profile")
                                }
                                IconButton(onClick = { editingProfile = profile }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Profile")
                                }
                                if (profiles.size > 1) {
                                    IconButton(onClick = { viewModel.deleteProfile(profile) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Profile")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingProfile?.let { target ->
        ProfileEditorDialog(
            initial = target,
            proxies = proxies,
            onDismiss = { editingProfile = null },
            onSave = { updated ->
                viewModel.saveProfile(updated)
                editingProfile = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileEditorDialog(
    initial: BrowserProfile,
    proxies: List<ProxyConfigEntity>,
    onDismiss: () -> Unit,
    onSave: (BrowserProfile) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var badgeGlyph by remember { mutableStateOf(initial.badgeGlyph) }
    var colorHex by remember { mutableLongStateOf(initial.colorHex) }
    var isIncognito by remember { mutableStateOf(initial.isIncognito) }
    var uaPreset by remember { mutableStateOf(initial.userAgentPreset) }
    var customUa by remember { mutableStateOf(initial.customUserAgent) }
    var desktopDefault by remember { mutableStateOf(initial.desktopModeDefault) }
    var proxyId by remember { mutableStateOf(initial.proxyId) }
    var searchEngine by remember { mutableStateOf(initial.searchEngine) }
    var customSearch by remember { mutableStateOf(initial.customSearchUrl) }
    var homeUrl by remember { mutableStateOf(initial.homeUrl) }
    var jsEnabled by remember { mutableStateOf(initial.javaScriptEnabled) }
    var cookiesEnabled by remember { mutableStateOf(initial.cookiesEnabled) }
    var thirdPartyCookies by remember { mutableStateOf(initial.thirdPartyCookiesEnabled) }
    var doNotTrack by remember { mutableStateOf(initial.doNotTrack) }
    var adBlock by remember { mutableStateOf(initial.adBlockEnabled) }
    var fpGuard by remember { mutableStateOf(initial.fingerprintProtection) }
    var webrtcGuard by remember { mutableStateOf(initial.webRtcLeakGuard) }
    var forceDark by remember { mutableStateOf(initial.forceDarkMode) }
    var mixedContent by remember { mutableIntStateOf(initial.mixedContentMode) }
    var textZoom by remember { mutableFloatStateOf(initial.textZoom.toFloat()) }
    var cacheQuota by remember { mutableFloatStateOf(initial.cacheQuotaMb.toFloat()) }
    var spoofTz by remember { mutableStateOf(initial.spoofTimezone) }
    var spoofLang by remember { mutableStateOf(initial.spoofLanguage) }
    var customHeaders by remember { mutableStateOf(initial.customHeadersJson) }

    val colorChoices = listOf(0xFF00E5FFL, 0xFF3B82F6L, 0xFF10B981L, 0xFFF59E0BL, 0xFFEC4899L, 0xFFA855F7L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New Browser Profile" else "Configure Profile") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = badgeGlyph,
                    onValueChange = { badgeGlyph = it.take(4).uppercase() },
                    label = { Text("Badge Code (4 chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Accent Color", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colorChoices.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (colorHex == hex) 3.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }

                // Proxy dropdown
                var proxyExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = proxyExpanded,
                    onExpandedChange = { proxyExpanded = it }
                ) {
                    val selectedProxyLabel = proxyId?.let { id -> proxies.firstOrNull { it.id == id }?.name } ?: "Direct (No Proxy)"
                    OutlinedTextField(
                        value = selectedProxyLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Assigned Proxy") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = proxyExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = proxyExpanded, onDismissRequest = { proxyExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Direct (No Proxy)") },
                            onClick = { proxyId = null; proxyExpanded = false }
                        )
                        proxies.forEach { p ->
                            DropdownMenuItem(
                                text = { Text("${p.name} (${p.protocol} ${p.host}:${p.port})") },
                                onClick = { proxyId = p.id; proxyExpanded = false }
                            )
                        }
                    }
                }

                // User-Agent dropdown
                var uaExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = uaExpanded,
                    onExpandedChange = { uaExpanded = it }
                ) {
                    val uaLabel = UserAgentPresets.allPresets.firstOrNull { it.first == uaPreset }?.second ?: uaPreset
                    OutlinedTextField(
                        value = uaLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("User-Agent Preset") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = uaExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = uaExpanded, onDismissRequest = { uaExpanded = false }) {
                        UserAgentPresets.allPresets.forEach { (key, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = { uaPreset = key; uaExpanded = false }
                            )
                        }
                    }
                }

                if (uaPreset == UserAgentPresets.CUSTOM) {
                    OutlinedTextField(
                        value = customUa,
                        onValueChange = { customUa = it },
                        label = { Text("Custom User-Agent String") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Search Engine dropdown
                var searchExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = searchExpanded,
                    onExpandedChange = { searchExpanded = it }
                ) {
                    val seLabel = SearchEngines.allEngines.firstOrNull { it.first == searchEngine }?.second ?: searchEngine
                    OutlinedTextField(
                        value = seLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Search Engine") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = searchExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = searchExpanded, onDismissRequest = { searchExpanded = false }) {
                        SearchEngines.allEngines.forEach { (key, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = { searchEngine = key; searchExpanded = false }
                            )
                        }
                    }
                }

                if (searchEngine == SearchEngines.CUSTOM) {
                    OutlinedTextField(
                        value = customSearch,
                        onValueChange = { customSearch = it },
                        label = { Text("Search URL Template (use %s)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = homeUrl,
                    onValueChange = { homeUrl = it },
                    label = { Text("Startup / Home URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ProfileToggleRow("Incognito (No History)", isIncognito) { isIncognito = it }
                ProfileToggleRow("Desktop Viewport Default", desktopDefault) { desktopDefault = it }
                ProfileToggleRow("JavaScript Engine", jsEnabled) { jsEnabled = it }
                ProfileToggleRow("Cookies Enabled", cookiesEnabled) { cookiesEnabled = it }
                ProfileToggleRow("Third-Party Cookies", thirdPartyCookies) { thirdPartyCookies = it }
                ProfileToggleRow("Ad & Tracker Shield", adBlock) { adBlock = it }
                ProfileToggleRow("Do Not Track & GPC Headers", doNotTrack) { doNotTrack = it }
                ProfileToggleRow("Fingerprint Protection", fpGuard) { fpGuard = it }
                ProfileToggleRow("WebRTC IP Leak Guard", webrtcGuard) { webrtcGuard = it }
                ProfileToggleRow("Force Dark Pages", forceDark) { forceDark = it }

                Text("Text Scaling: ${textZoom.toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = textZoom,
                    onValueChange = { textZoom = it },
                    valueRange = 60f..180f,
                    steps = 11
                )

                Text("HTTP Cache Quota: ${cacheQuota.toInt()} MB", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = cacheQuota,
                    onValueChange = { cacheQuota = it },
                    valueRange = 20f..500f
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf(0 to "Block Mixed", 2 to "Compatible", 1 to "Allow All").forEach { (mode, label) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (mixedContent == mode) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { mixedContent = mode }
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
                        }
                    }
                }

                OutlinedTextField(
                    value = spoofTz,
                    onValueChange = { spoofTz = it },
                    label = { Text("Spoof Timezone (e.g. America/New_York)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = spoofLang,
                    onValueChange = { spoofLang = it },
                    label = { Text("Spoof Accept-Language (e.g. en-US)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customHeaders,
                    onValueChange = { customHeaders = it },
                    label = { Text("Custom Headers JSON (e.g. {\"X-Dev\":\"1\"})") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    initial.copy(
                        name = name.ifBlank { "Profile" },
                        badgeGlyph = badgeGlyph.ifBlank { "PRF" },
                        colorHex = colorHex,
                        isIncognito = isIncognito,
                        userAgentPreset = uaPreset,
                        customUserAgent = customUa,
                        desktopModeDefault = desktopDefault,
                        proxyId = proxyId,
                        searchEngine = searchEngine,
                        customSearchUrl = customSearch,
                        homeUrl = homeUrl.ifBlank { "https://www.google.com" },
                        javaScriptEnabled = jsEnabled,
                        cookiesEnabled = cookiesEnabled,
                        thirdPartyCookiesEnabled = thirdPartyCookies,
                        doNotTrack = doNotTrack,
                        adBlockEnabled = adBlock,
                        fingerprintProtection = fpGuard,
                        webRtcLeakGuard = webrtcGuard,
                        forceDarkMode = forceDark,
                        mixedContentMode = mixedContent,
                        textZoom = textZoom.toInt(),
                        cacheQuotaMb = cacheQuota.toInt(),
                        spoofTimezone = spoofTz,
                        spoofLanguage = spoofLang,
                        customHeadersJson = customHeaders.ifBlank { "{}" }
                    )
                )
            }) { Text("Save Profile") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ProfileToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
