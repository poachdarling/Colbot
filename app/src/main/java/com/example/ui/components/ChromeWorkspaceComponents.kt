package com.example.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BookmarkEntity
import com.example.data.model.BrowserProfile
import com.example.engine.BrowserTab
import com.example.ui.screens.AppDestination
import com.example.ui.theme.CobaltIcons
import com.example.ui.theme.CobaltIncognito
import com.example.ui.theme.CobaltSuccess
import com.example.ui.theme.CobaltWarning

private data class SpeedDialSite(
    val title: String,
    val badge: String,
    val url: String,
    val accent: Color
)

private val defaultSpeedDialSites = listOf(
    SpeedDialSite("Google", "G", "https://www.google.com", Color(0xFF3B82F6)),
    SpeedDialSite("YouTube", "YT", "https://m.youtube.com", Color(0xFFEF4444)),
    SpeedDialSite("GitHub", "GH", "https://github.com", Color(0xFF8B5CF6)),
    SpeedDialSite("Wikipedia", "W", "https://en.m.wikipedia.org", Color(0xFF06B6D4)),
    SpeedDialSite("DuckDuckGo", "DDG", "https://duckduckgo.com", Color(0xFFF59E0B)),
    SpeedDialSite("Reddit", "RD", "https://www.reddit.com", Color(0xFFF97316)),
    SpeedDialSite("BBC News", "BBC", "https://www.bbc.com/news", Color(0xFF10B981)),
    SpeedDialSite("IP Check", "IP", "https://ifconfig.me", Color(0xFF22D3EE))
)

@Composable
fun ChromeStartPage(
    activeProfile: BrowserProfile?,
    proxyLabel: String,
    isProxyActive: Boolean,
    proxyCount: Int,
    ramMb: Int,
    mcpRunning: Boolean,
    mcpPort: Int,
    mcpRequests: Int,
    bookmarks: List<BookmarkEntity>,
    onNavigateUrl: (String) -> Unit,
    onOpenProxyCenter: () -> Unit,
    onOpenProfileSwitcher: () -> Unit,
    onOpenMcpConsole: () -> Unit,
    onOpenBookmarks: () -> Unit
) {
    var searchInput by remember { mutableStateOf("") }
    val accent = activeProfile?.let { Color(it.colorHex) } ?: MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        MaterialTheme.colorScheme.background
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Spacer(Modifier.height(6.dp))

            // Hero Header
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier
                        .size(56.dp)
                        .border(1.5.dp, accent, CircleShape)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = CobaltIcons.Public,
                            contentDescription = "Cobalt Browser",
                            tint = accent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Text(
                    text = if (activeProfile?.isIncognito == true) "Cobalt Stealth" else "Cobalt Chrome",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${activeProfile?.name ?: "Personal Main"} • ${activeProfile?.searchEngine ?: "GOOGLE"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Interactive Search Bar Pill
            OutlinedTextField(
                value = searchInput,
                onValueChange = { searchInput = it },
                placeholder = { Text("Search Google or type URL...") },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (searchInput.isNotBlank()) {
                        IconButton(onClick = { onNavigateUrl(searchInput) }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Go",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (searchInput.isNotBlank()) {
                            onNavigateUrl(searchInput)
                        }
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("start_page_search_input")
            )

            // Live Status Chips (Profile, Free Proxy Tunnel, RAM)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenProfileSwitcher() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Person, null, tint = accent, modifier = Modifier.size(16.dp))
                        Text(
                            activeProfile?.badgeGlyph ?: "MAIN",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isProxyActive) CobaltSuccess.copy(alpha = 0.2f) else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .border(
                            1.dp,
                            if (isProxyActive) CobaltSuccess else MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(14.dp)
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenProxyCenter() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            CobaltIcons.VpnKey,
                            null,
                            tint = if (isProxyActive) CobaltSuccess else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            if (isProxyActive) proxyLabel else "$proxyCount Free Proxies",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isProxyActive) CobaltSuccess else MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (mcpRunning) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .border(
                            1.dp,
                            if (mcpRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(14.dp)
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenMcpConsole() }
                        .testTag("start_page_mcp_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            CobaltIcons.Hub,
                            null,
                            tint = if (mcpRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            if (mcpRunning) "MCP :$mcpPort ($mcpRequests)" else "MCP OFF",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(CobaltIcons.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(
                            "$ramMb MB RAM",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Speed Dial 4x2 Grid
            Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Speed Dial",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                defaultSpeedDialSites.chunked(4).forEach { rowSites ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowSites.forEach { site ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onNavigateUrl(site.url) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(site.accent.copy(alpha = 0.2f))
                                            .border(1.2.dp, site.accent, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = site.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = site.accent,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = site.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Saved Bookmarks Quick Access
            if (bookmarks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Bookmarks",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onOpenBookmarks) {
                            Text("View All")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        bookmarks.take(8).forEach { bm ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .widthIn(max = 180.dp)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onNavigateUrl(bm.url) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        CobaltIcons.Bookmark,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = bm.title.ifBlank { bm.url },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Built-in Free Proxy Callout Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onOpenProxyCenter() }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            CobaltIcons.VpnKey,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Free Encrypted Proxy & DoH Nodes Ready",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "$proxyCount built-in free tunnels + live public proxy sync",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChromePowerMenuSheet(
    currentTab: BrowserTab?,
    isBookmarked: Boolean,
    backgroundEngineEnabled: Boolean,
    mcpRunning: Boolean,
    mcpPort: Int,
    proxyCount: Int,
    ramMb: Int,
    onDismiss: () -> Unit,
    onForward: () -> Unit,
    onToggleBookmark: () -> Unit,
    onShare: () -> Unit,
    onTranslate: () -> Unit,
    onReloadOrStop: () -> Unit,
    onZoomDelta: (Int) -> Unit,
    onZoomReset: () -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onToggleDesktop: () -> Unit,
    onToggleForceDark: () -> Unit,
    onFindInPage: () -> Unit,
    onToggleReaderMode: () -> Unit,
    onElementZapper: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleNoImages: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleCompatMode: () -> Unit,
    onOpenExternalBrowser: () -> Unit,
    onExportPdf: () -> Unit,
    onToggleBgEngine: () -> Unit,
    onHibernateIdle: () -> Unit,
    onOpenDevTools: () -> Unit,
    onOpenMcpConsole: () -> Unit,
    onPinHomeWidget: () -> Unit,
    onNavigate: (AppDestination) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.testTag("chrome_power_menu_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Chrome Top Quick Icon Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(18.dp))
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChromeTopMenuIcon(
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    label = "Forward",
                    enabled = currentTab?.canGoForward == true,
                    onClick = {
                        onForward()
                        onDismiss()
                    }
                )
                ChromeTopMenuIcon(
                    icon = if (isBookmarked) CobaltIcons.Bookmark else CobaltIcons.BookmarkBorder,
                    label = if (isBookmarked) "Saved" else "Save",
                    highlighted = isBookmarked,
                    onClick = {
                        onToggleBookmark()
                        onDismiss()
                    }
                )
                ChromeTopMenuIcon(
                    icon = Icons.Default.Share,
                    label = "Share",
                    onClick = {
                        onDismiss()
                        onShare()
                    }
                )
                ChromeTopMenuIcon(
                    icon = CobaltIcons.Translate,
                    label = "Translate",
                    onClick = {
                        onDismiss()
                        onTranslate()
                    }
                )
                ChromeTopMenuIcon(
                    icon = Icons.Default.Refresh,
                    label = "Reload",
                    onClick = {
                        onDismiss()
                        onReloadOrStop()
                    }
                )
            }

            // Text Zoom Control Strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Page Text Zoom", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { onZoomDelta(-10) }) {
                            Icon(CobaltIcons.ZoomOut, contentDescription = "Zoom Out")
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onZoomReset() }
                        ) {
                            Text(
                                "${currentTab?.textZoom ?: 100}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        IconButton(onClick = { onZoomDelta(10) }) {
                            Icon(CobaltIcons.ZoomIn, contentDescription = "Zoom In")
                        }
                    }
                }
            }

            // Quick Feature Grid
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ChromeMenuTile(
                    icon = Icons.Default.Add,
                    label = "New Tab",
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onNewTab() }
                )
                ChromeMenuTile(
                    icon = CobaltIcons.VisibilityOff,
                    label = "Stealth Tab",
                    tint = CobaltIncognito,
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onNewIncognitoTab() }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ChromeMenuTile(
                    icon = CobaltIcons.DesktopWindows,
                    label = if (currentTab?.isDesktopMode == true) "Desktop: ON" else "Desktop Site",
                    active = currentTab?.isDesktopMode == true,
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onToggleDesktop() }
                )
                ChromeMenuTile(
                    icon = CobaltIcons.DarkMode,
                    label = if (currentTab?.forceDark == true) "Dark Web: ON" else "Force Dark Web",
                    active = currentTab?.forceDark == true,
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onToggleForceDark() }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ChromeMenuTile(
                    icon = CobaltIcons.FindInPage,
                    label = "Find in Page",
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onFindInPage() }
                )
                ChromeMenuTile(
                    icon = CobaltIcons.MenuBook,
                    label = if (currentTab?.isReaderMode == true) "Exit Reader" else "Reader Mode",
                    active = currentTab?.isReaderMode == true,
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onToggleReaderMode() }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ChromeMenuTile(
                    icon = CobaltIcons.AutoFixHigh,
                    label = "Element Zapper",
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onElementZapper() }
                )
                ChromeMenuTile(
                    icon = if (currentTab?.isMuted == true) CobaltIcons.VolumeUp else CobaltIcons.VolumeOff,
                    label = if (currentTab?.isMuted == true) "Unmute Audio" else "Mute Audio",
                    active = currentTab?.isMuted == true,
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onToggleMute() }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ChromeMenuTile(
                    icon = CobaltIcons.HideImage,
                    label = if (currentTab?.blockImages == true) "Images: OFF" else "Lite No-Images",
                    active = currentTab?.blockImages == true,
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onToggleNoImages() }
                )
                ChromeMenuTile(
                    icon = CobaltIcons.PushPin,
                    label = if (currentTab?.isPinnedKeepAlive == true) "Pinned Live" else "Pin Keep-Alive",
                    active = currentTab?.isPinnedKeepAlive == true,
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onTogglePin() }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ChromeMenuTile(
                    icon = CobaltIcons.VerifiedUser,
                    label = if (currentTab?.compatibilityMode == true) "Compat: ON" else "Compat Mode",
                    active = currentTab?.compatibilityMode == true,
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onToggleCompatMode() }
                )
                ChromeMenuTile(
                    icon = CobaltIcons.Public,
                    label = "System Browser",
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onOpenExternalBrowser() }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ChromeMenuTile(
                    icon = CobaltIcons.PictureAsPdf,
                    label = "Export PDF",
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onExportPdf() }
                )
                ChromeMenuTile(
                    icon = CobaltIcons.Code,
                    label = "DevTools Pro",
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onOpenDevTools() }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Engine & Workspaces
            ChromeMenuRow(
                icon = CobaltIcons.Hub,
                title = "MCP Agent Server (Port $mcpPort)",
                subtitle = "Streamable HTTP, SSE & Stdio for AI agents",
                badge = if (mcpRunning) "ON :$mcpPort" else "OFF",
                onClick = { onDismiss(); onOpenMcpConsole() }
            )
            ChromeMenuRow(
                icon = CobaltIcons.Widgets,
                title = "Add Home Screen Command Widget",
                subtitle = "Quick Search, Stealth, Trim RAM & MCP launcher",
                badge = "WIDGET",
                onClick = { onDismiss(); onPinHomeWidget() }
            )
            ChromeMenuRow(
                icon = CobaltIcons.VpnKey,
                title = "Free Proxy & DoH Tunnel Engine",
                subtitle = "$proxyCount built-in & live free nodes available",
                badge = "FREE",
                onClick = { onDismiss(); onNavigate(AppDestination.PROXIES) }
            )
            ChromeMenuRow(
                icon = Icons.Default.Person,
                title = "Multi-Profile Studio",
                subtitle = "Isolated cookies, user-agents & persistent tabs",
                onClick = { onDismiss(); onNavigate(AppDestination.PROFILES) }
            )
            ChromeMenuRow(
                icon = CobaltIcons.Download,
                title = "Bookmarks, History & Downloads",
                subtitle = "Library & download manager",
                onClick = { onDismiss(); onNavigate(AppDestination.LIBRARY) }
            )
            ChromeMenuRow(
                icon = CobaltIcons.Extension,
                title = "Extensions & Userscripts",
                subtitle = "Tampermonkey JS/CSS injectors & tracker shield",
                onClick = { onDismiss(); onNavigate(AppDestination.EXTENSIONS) }
            )
            ChromeMenuRow(
                icon = CobaltIcons.Cookie,
                title = "Session & Cookie Vault",
                subtitle = "Inspect, export cookies & save full sessions",
                onClick = { onDismiss(); onNavigate(AppDestination.COOKIES) }
            )
            ChromeMenuRow(
                icon = CobaltIcons.NotificationsActive,
                title = if (backgroundEngineEnabled) "Background Engine Running ($ramMb MB)" else "Enable Background Engine",
                subtitle = if (backgroundEngineEnabled) "Keeps tabs alive when Recents cleared" else "Start sticky service + quick tab notifications",
                onClick = { onDismiss(); onToggleBgEngine() }
            )
            ChromeMenuRow(
                icon = CobaltIcons.CleaningServices,
                title = "Hibernate Idle Tabs",
                subtitle = "Free unused memory while preserving active profile tabs",
                onClick = { onDismiss(); onHibernateIdle() }
            )
            ChromeMenuRow(
                icon = Icons.Default.Settings,
                title = "Browser & Engine Settings",
                subtitle = "Themes, storage cleaner, MCP :$mcpPort & warm tabs",
                onClick = { onDismiss(); onNavigate(AppDestination.SETTINGS) }
            )
        }
    }
}

@Composable
private fun ChromeTopMenuIcon(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(
                    when {
                        highlighted -> MaterialTheme.colorScheme.primary
                        enabled -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainer
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    highlighted -> MaterialTheme.colorScheme.onPrimary
                    enabled -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                },
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun ChromeMenuTile(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    tint: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .border(
                width = if (active) 1.dp else 0.dp,
                color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
            )
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint ?: if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChromeMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (badge != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CobaltSuccess.copy(alpha = 0.2f)
                ) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = CobaltSuccess,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
