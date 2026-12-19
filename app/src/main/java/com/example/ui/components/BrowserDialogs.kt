package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import com.example.ui.theme.CobaltIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BrowserProfile
import com.example.data.model.ProxyConfigEntity
import com.example.engine.BrowserTab
import com.example.engine.WebDialogRequest
import com.example.ui.theme.CobaltDanger
import com.example.ui.theme.CobaltSuccess
import com.example.ui.theme.CobaltWarning

@Composable
fun WebEngineDialogHost(
    request: WebDialogRequest?,
    onDismiss: () -> Unit,
    onGrantWebPermission: (WebDialogRequest.WebPermission) -> Unit
) {
    if (request == null) return
    when (request) {
        is WebDialogRequest.JsAlert -> {
            AlertDialog(
                onDismissRequest = {
                    request.result.cancel()
                    onDismiss()
                },
                title = { Text("Page Alert", style = MaterialTheme.typography.titleMedium) },
                text = {
                    Column {
                        Text(request.url, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(8.dp))
                        Text(request.message, style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        request.result.confirm()
                        onDismiss()
                    }) { Text("OK") }
                }
            )
        }
        is WebDialogRequest.JsConfirm -> {
            AlertDialog(
                onDismissRequest = {
                    request.result.cancel()
                    onDismiss()
                },
                title = { Text("Confirm Action", style = MaterialTheme.typography.titleMedium) },
                text = {
                    Column {
                        Text(request.url, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(8.dp))
                        Text(request.message, style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        request.result.confirm()
                        onDismiss()
                    }) { Text("Confirm") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        request.result.cancel()
                        onDismiss()
                    }) { Text("Cancel") }
                }
            )
        }
        is WebDialogRequest.JsPrompt -> {
            var input by remember(request) { mutableStateOf(request.defaultValue) }
            AlertDialog(
                onDismissRequest = {
                    request.result.cancel()
                    onDismiss()
                },
                title = { Text("Page Prompt", style = MaterialTheme.typography.titleMedium) },
                text = {
                    Column {
                        Text(request.message, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        request.result.confirm(input)
                        onDismiss()
                    }) { Text("Submit") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        request.result.cancel()
                        onDismiss()
                    }) { Text("Cancel") }
                }
            )
        }
        is WebDialogRequest.HttpAuth -> {
            var user by remember(request) { mutableStateOf("") }
            var pass by remember(request) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = {
                    request.handler.cancel()
                    onDismiss()
                },
                title = { Text("Authentication Required", style = MaterialTheme.typography.titleMedium) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "${request.host} (${request.realm})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = user,
                            onValueChange = { user = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        request.handler.proceed(user, pass)
                        onDismiss()
                    }) { Text("Sign In") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        request.handler.cancel()
                        onDismiss()
                    }) { Text("Cancel") }
                }
            )
        }
        is WebDialogRequest.WebPermission -> {
            AlertDialog(
                onDismissRequest = {
                    request.request.deny()
                    onDismiss()
                },
                title = { Text("Site Permission", style = MaterialTheme.typography.titleMedium) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${request.origin} requests access to:")
                        request.resources.forEach { res ->
                            Text("• ${res.substringAfterLast('.')}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onGrantWebPermission(request)
                        onDismiss()
                    }) { Text("Allow") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        request.request.deny()
                        onDismiss()
                    }) { Text("Deny") }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteSecurityInspectorSheet(
    tab: BrowserTab,
    profile: BrowserProfile?,
    cookieCount: Int,
    onDismiss: () -> Unit,
    onOpenCookies: () -> Unit,
    onClearSiteData: () -> Unit
) {
    val context = LocalContext.current
    val ssl = tab.sslInfo
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (ssl?.isHttps == true) Icons.Default.Lock else CobaltIcons.LockOpen,
                    contentDescription = "Connection Security",
                    tint = if (ssl?.isHttps == true) CobaltSuccess else CobaltWarning,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (ssl?.isHttps == true) "Encrypted HTTPS Connection" else "Unencrypted HTTP / Local",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = tab.url,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("URL", tab.url))
                }) {
                    Icon(CobaltIcons.ContentCopy, contentDescription = "Copy URL")
                }
            }

            HorizontalDivider()

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(CobaltIcons.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Privacy & Shield Telemetry", style = MaterialTheme.typography.titleSmall)
                    }
                    Text("Active Profile: ${profile?.name ?: "Default"} (${profile?.badgeGlyph ?: "MAIN"})", style = MaterialTheme.typography.bodySmall)
                    Text("Trackers Blocked This Page: ${tab.blockedCount}", style = MaterialTheme.typography.bodySmall)
                    Text("Active Site Cookies: $cookieCount", style = MaterialTheme.typography.bodySmall)
                }
            }

            if (ssl?.isHttps == true && ssl.issuedTo.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(CobaltIcons.Security, contentDescription = null, tint = CobaltSuccess, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("TLS Certificate", style = MaterialTheme.typography.titleSmall)
                        }
                        Text("Issued To: ${ssl.issuedTo}", style = MaterialTheme.typography.labelSmall)
                        Text("Issued By: ${ssl.issuedBy}", style = MaterialTheme.typography.labelSmall)
                        Text("Valid: ${ssl.validNotBefore} -> ${ssl.validNotAfter}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        onDismiss()
                        onOpenCookies()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Inspect Cookies ($cookieCount)")
                }
                OutlinedButton(
                    onClick = {
                        onClearSiteData()
                        onDismiss()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CobaltDanger),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear Site Data")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickProfileSwitcherSheet(
    profiles: List<BrowserProfile>,
    activeProfileId: Long,
    onDismiss: () -> Unit,
    onSelectProfile: (Long) -> Unit,
    onOpenProfileStudio: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Switch Browser Profile", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = {
                    onDismiss()
                    onOpenProfileStudio()
                }) {
                    Text("Manage Profiles")
                }
            }
            profiles.forEach { profile ->
                val isSelected = profile.id == activeProfileId
                val accent = Color(profile.colorHex)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isSelected) 1.5.dp else 0.dp,
                            color = if (isSelected) accent else Color.Transparent,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onSelectProfile(profile.id)
                            onDismiss()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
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
                            Text(profile.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                buildString {
                                    append(if (profile.isIncognito) "Incognito • " else "Isolated Data • ")
                                    append(profile.userAgentPreset.replace("_", " "))
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickProxySwitcherSheet(
    proxies: List<ProxyConfigEntity>,
    activeProxyId: Long?,
    isSyncing: Boolean,
    onDismiss: () -> Unit,
    onSelectProxy: (Long?) -> Unit,
    onSyncPublicProxies: () -> Unit,
    onOpenProxyCenter: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Profile Proxy Routing", style = MaterialTheme.typography.titleLarge)
                Row {
                    TextButton(
                        onClick = onSyncPublicProxies,
                        enabled = !isSyncing
                    ) {
                        Text(if (isSyncing) "Syncing..." else "Fetch Live")
                    }
                    TextButton(onClick = {
                        onDismiss()
                        onOpenProxyCenter()
                    }) {
                        Text("Engine")
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (activeProxyId == null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onSelectProxy(null)
                        onDismiss()
                    }
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Direct Connection (No Proxy)", style = MaterialTheme.typography.titleSmall)
                        Text("Standard device network stack", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (activeProxyId == null) {
                        Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = CobaltSuccess)
                    }
                }
            }

            proxies.forEach { proxy ->
                val isSelected = activeProxyId == proxy.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onSelectProxy(proxy.id)
                            onDismiss()
                        }
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(proxy.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (proxy.protocol == "DOH_TUNNEL") {
                                    "Built-in DoH Tunnel • Encrypted DNS"
                                } else {
                                    "${proxy.protocol} ${proxy.host}:${proxy.port}" +
                                        (proxy.lastLatencyMs?.let { " • ${it}ms" } ?: "") +
                                        (proxy.lastExitIp?.let { " • IP $it" } ?: "")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}
