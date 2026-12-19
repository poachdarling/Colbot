package com.example.engine

import android.graphics.Bitmap
import android.webkit.ConsoleMessage
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val profileId: Long,
    val url: String = "https://www.google.com",
    val title: String = "New Tab",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val isIncognito: Boolean = false,
    val favicon: Bitmap? = null,
    val sslInfo: SslCertInfo? = null,
    val blockedCount: Int = 0,
    val lastActiveAt: Long = System.currentTimeMillis(),
    val rendererVersion: Int = 0,
    val rendererCrashCount: Int = 0,
    val rendererError: String? = null,
    val safeMode: Boolean = false,
    val useSoftwareRendering: Boolean = false,
    val isHibernated: Boolean = false,
    val isPinnedKeepAlive: Boolean = false,
    val isMuted: Boolean = false,
    val isReaderMode: Boolean = false,
    val blockImages: Boolean = false,
    val textZoom: Int = 100,
    val forceDark: Boolean = false,
    val compatibilityMode: Boolean = false,
    val verificationPrompt: String? = null
)

data class SslCertInfo(
    val isHttps: Boolean,
    val issuedTo: String = "",
    val issuedBy: String = "",
    val validNotBefore: String = "",
    val validNotAfter: String = "",
    val hasError: Boolean = false
)

data class ConsoleEntry(
    val id: String = UUID.randomUUID().toString(),
    val level: ConsoleMessage.MessageLevel,
    val message: String,
    val sourceId: String,
    val lineNumber: Int,
    val timestamp: Long = System.currentTimeMillis()
)

data class NetworkRequestLog(
    val id: String = UUID.randomUUID().toString(),
    val method: String,
    val url: String,
    val isMainFrame: Boolean,
    val wasBlocked: Boolean,
    val headersSummary: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

sealed interface WebDialogRequest {
    data class JsAlert(
        val tabId: String,
        val url: String,
        val message: String,
        val result: JsResult
    ) : WebDialogRequest

    data class JsConfirm(
        val tabId: String,
        val url: String,
        val message: String,
        val result: JsResult
    ) : WebDialogRequest

    data class JsPrompt(
        val tabId: String,
        val url: String,
        val message: String,
        val defaultValue: String,
        val result: JsPromptResult
    ) : WebDialogRequest

    data class HttpAuth(
        val tabId: String,
        val host: String,
        val realm: String,
        val handler: HttpAuthHandler
    ) : WebDialogRequest

    data class WebPermission(
        val tabId: String,
        val origin: String,
        val resources: Array<String>,
        val request: PermissionRequest
    ) : WebDialogRequest
}
