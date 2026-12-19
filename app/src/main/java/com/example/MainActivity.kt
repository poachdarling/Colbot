package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.PermissionRequest
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ThemeMode
import com.example.engine.CobaltBackgroundService
import com.example.engine.WebDialogRequest
import com.example.ui.BrowserViewModel
import com.example.ui.components.WebEngineDialogHost
import com.example.ui.screens.AppDestination
import com.example.ui.screens.BrowserWorkspaceScreen
import com.example.ui.screens.DevToolsSheet
import com.example.ui.screens.ExtensionsScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ProfilesScreen
import com.example.ui.screens.ProxyScreen
import com.example.ui.screens.SessionCookiesScreen
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CobaltTheme
import com.example.widget.CobaltSearchWidgetProvider

class MainActivity : ComponentActivity() {
    private val viewModel: BrowserViewModel by viewModels()
    private val widgetDevToolsTrigger = mutableStateOf(0)
    private val widgetInitialDevTab = mutableStateOf(0)
    private val widgetResetToBrowserTrigger = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.attachActivity(this)
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            CobaltBrowserRoot(
                viewModel = viewModel,
                widgetDevToolsTrigger = widgetDevToolsTrigger.value,
                widgetInitialDevTab = widgetInitialDevTab.value,
                widgetResetToBrowserTrigger = widgetResetToBrowserTrigger.value
            )
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.attachActivity(this)
    }

    override fun onStop() {
        super.onStop()
        viewModel.persistWorkspaceNow()
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            viewModel.detachActivityHost()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        viewModel.onOsTrimMemory(level)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            CobaltBackgroundService.ACTION_OPEN_NEW_TAB -> {
                viewModel.openNewTab(inBackground = false)
                widgetResetToBrowserTrigger.value++
            }
            CobaltSearchWidgetProvider.ACTION_WIDGET_SEARCH -> {
                viewModel.openNewTab(url = "cobalt://home", inBackground = false)
                widgetResetToBrowserTrigger.value++
            }
            CobaltSearchWidgetProvider.ACTION_WIDGET_INCOGNITO -> {
                viewModel.openStealthTab()
                widgetResetToBrowserTrigger.value++
            }
            CobaltSearchWidgetProvider.ACTION_WIDGET_DEVTOOLS -> {
                widgetInitialDevTab.value = 6
                widgetDevToolsTrigger.value++
                widgetResetToBrowserTrigger.value++
            }
            Intent.ACTION_VIEW -> {
                val url = intent.dataString
                if (!url.isNullOrBlank()) {
                    viewModel.openNewTab(url = url, inBackground = false)
                    widgetResetToBrowserTrigger.value++
                }
            }
        }
    }
}

@Composable
private fun CobaltBrowserRoot(
    viewModel: BrowserViewModel,
    widgetDevToolsTrigger: Int = 0,
    widgetInitialDevTab: Int = 0,
    widgetResetToBrowserTrigger: Int = 0
) {
    val uiSettings by viewModel.uiSettings.collectAsStateWithLifecycle()
    val activeDialog by viewModel.activeDialog.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var currentDestination by remember { mutableStateOf(AppDestination.BROWSER) }
    var showDevTools by remember { mutableStateOf(false) }
    var devToolsInitialTab by remember { mutableStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(widgetResetToBrowserTrigger) {
        if (widgetResetToBrowserTrigger > 0) {
            currentDestination = AppDestination.BROWSER
        }
    }

    LaunchedEffect(widgetDevToolsTrigger) {
        if (widgetDevToolsTrigger > 0) {
            devToolsInitialTab = widgetInitialDevTab
            showDevTools = true
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.showBanner("Background engine running (grant Notifications permission to see controls)")
        }
    }

    fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // File upload launchers for WebChromeClient.onShowFileChooser
    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        viewModel.pendingFileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        viewModel.pendingFileCallback = null
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        viewModel.pendingFileCallback?.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
        viewModel.pendingFileCallback = null
    }

    // Runtime permission bridge for WebRTC Camera / Microphone requests
    var pendingWebPermRequest by remember { mutableStateOf<WebDialogRequest.WebPermission?>(null) }
    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val req = pendingWebPermRequest
        pendingWebPermRequest = null
        if (req != null) {
            if (results.values.any { it }) {
                req.request.grant(req.resources)
            } else {
                req.request.deny()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.pendingFileRequestCallback = { acceptTypes, multiple ->
            val mimeTypes = acceptTypes.filter { it.contains("/") }.toTypedArray().ifEmpty { arrayOf("*/*") }
            if (multiple) {
                multiFileLauncher.launch(mimeTypes)
            } else {
                singleFileLauncher.launch(mimeTypes)
            }
        }
    }

    LaunchedEffect(uiSettings.backgroundEngineEnabled) {
        if (uiSettings.backgroundEngineEnabled) {
            requestNotificationsIfNeeded()
        }
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    val useDark = when (uiSettings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    CobaltTheme(darkTheme = useDark) {
        Box(modifier = Modifier.fillMaxSize()) {
            BrowserWorkspaceScreen(
                viewModel = viewModel,
                isBrowserActive = currentDestination == AppDestination.BROWSER,
                onNavigate = { currentDestination = it },
                onOpenDevTools = { initialTab ->
                    devToolsInitialTab = initialTab
                    showDevTools = true
                }
            )

            if (currentDestination != AppDestination.BROWSER) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize()
                ) {
                    when (currentDestination) {
                        AppDestination.BROWSER -> Unit
                        AppDestination.PROFILES -> ProfilesScreen(
                            viewModel = viewModel,
                            onBack = { currentDestination = AppDestination.BROWSER }
                        )
                        AppDestination.PROXIES -> ProxyScreen(
                            viewModel = viewModel,
                            onBack = { currentDestination = AppDestination.BROWSER }
                        )
                        AppDestination.EXTENSIONS -> ExtensionsScreen(
                            viewModel = viewModel,
                            onBack = { currentDestination = AppDestination.BROWSER }
                        )
                        AppDestination.COOKIES -> SessionCookiesScreen(
                            viewModel = viewModel,
                            onBack = { currentDestination = AppDestination.BROWSER }
                        )
                        AppDestination.LIBRARY -> LibraryScreen(
                            viewModel = viewModel,
                            onBack = { currentDestination = AppDestination.BROWSER },
                            onOpenUrl = { url ->
                                viewModel.navigateToInput(url)
                                currentDestination = AppDestination.BROWSER
                            }
                        )
                        AppDestination.SETTINGS -> SettingsScreen(
                            viewModel = viewModel,
                            onBack = { currentDestination = AppDestination.BROWSER },
                            onOpenMcpConsole = {
                                devToolsInitialTab = 6
                                showDevTools = true
                            }
                        )
                    }
                }
            }

            if (showDevTools) {
                DevToolsSheet(
                    viewModel = viewModel,
                    initialTab = devToolsInitialTab,
                    onDismiss = { showDevTools = false }
                )
            }

            WebEngineDialogHost(
                request = activeDialog,
                onDismiss = { viewModel.dismissDialog() },
                onGrantWebPermission = { permReq ->
                    val androidPerms = mutableListOf<String>()
                    permReq.resources.forEach { r ->
                        when (r) {
                            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> androidPerms.add(Manifest.permission.CAMERA)
                            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> androidPerms.add(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                    if (androidPerms.isNotEmpty()) {
                        pendingWebPermRequest = permReq
                        runtimePermLauncher.launch(androidPerms.toTypedArray())
                    } else {
                        permReq.request.grant(permReq.resources)
                    }
                }
            )

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp)
            )
        }
    }
}
