package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "profiles")
data class BrowserProfile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileKey: String,
    val name: String,
    val colorHex: Long = 0xFF00E5FFL,
    val badgeGlyph: String = "MAIN",
    val isIncognito: Boolean = false,
    val userAgentPreset: String = UserAgentPresets.ANDROID_CHROME,
    val customUserAgent: String = "",
    val desktopModeDefault: Boolean = false,
    val proxyId: Long? = null,
    val searchEngine: String = SearchEngines.GOOGLE,
    val customSearchUrl: String = "",
    val homeUrl: String = "https://www.google.com",
    val javaScriptEnabled: Boolean = true,
    val cookiesEnabled: Boolean = true,
    val thirdPartyCookiesEnabled: Boolean = true,
    val doNotTrack: Boolean = true,
    val adBlockEnabled: Boolean = true,
    val fingerprintProtection: Boolean = false,
    val webRtcLeakGuard: Boolean = true,
    val forceDarkMode: Boolean = false,
    val mixedContentMode: Int = 2, // 0=NEVER_ALLOW, 1=ALWAYS_ALLOW, 2=COMPATIBILITY_MODE
    val textZoom: Int = 100,
    val cacheQuotaMb: Int = 100,
    val customHeadersJson: String = "{}",
    val spoofTimezone: String = "",
    val spoofLanguage: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "proxies")
data class ProxyConfigEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val protocol: String = "HTTP", // HTTP, HTTPS, SOCKS4, SOCKS5
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = "",
    val bypassRules: String = "localhost,127.0.0.1,*.local",
    val reverseBypass: Boolean = false,
    val useLocalBridge: Boolean = true,
    val dohEnabled: Boolean = false,
    val dohUrl: String = "https://cloudflare-dns.com/dns-query",
    val lastLatencyMs: Long? = null,
    val lastExitIp: String? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "extensions")
data class ExtensionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val namespace: String = "cobalt.local",
    val version: String = "1.0.0",
    val description: String = "",
    val iconGlyph: String = "JS",
    val isEnabled: Boolean = true,
    val profileScope: String = "ALL", // "ALL" or comma-separated profile IDs
    val runAt: String = "document-end", // document-start, document-end, document-idle
    val matchPatterns: String = "*://*/*",
    val excludePatterns: String = "",
    val grants: String = "GM_addStyle,GM_getValue,GM_setValue",
    val scriptCode: String = "",
    val cssCode: String = "",
    val blockDomains: String = "",
    val isBuiltIn: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "extension_storage")
data class ExtensionStorageEntity(
    @PrimaryKey val compositeKey: String, // "$extensionId:$storageKey"
    val extensionId: Long,
    val storageKey: String,
    val storageValue: String
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val title: String,
    val url: String,
    val folder: String = "Bookmarks",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "session_snapshots")
data class SessionSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val profileId: Long,
    val tabsJson: String,
    val cookiesJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val fileName: String,
    val url: String,
    val mimeType: String = "application/octet-stream",
    val localPath: String = "",
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val status: String = "DOWNLOADING", // DOWNLOADING, COMPLETED, FAILED, CANCELLED
    val createdAt: Long = System.currentTimeMillis()
)

object UserAgentPresets {
    const val SYSTEM_WEBVIEW = "SYSTEM_WEBVIEW"
    const val ANDROID_CHROME = "ANDROID_CHROME"
    const val DESKTOP_CHROME_WIN = "DESKTOP_CHROME_WIN"
    const val DESKTOP_CHROME_MAC = "DESKTOP_CHROME_MAC"
    const val DESKTOP_LINUX = "DESKTOP_LINUX"
    const val IPHONE_SAFARI = "IPHONE_SAFARI"
    const val GOOGLEBOT = "GOOGLEBOT"
    const val CUSTOM = "CUSTOM"

    val allPresets = listOf(
        SYSTEM_WEBVIEW to "System WebView (Matching Client Hints)",
        ANDROID_CHROME to "Android Chrome Mobile",
        DESKTOP_CHROME_WIN to "Windows Chrome 134 Desktop",
        DESKTOP_CHROME_MAC to "macOS Chrome 134 Desktop",
        DESKTOP_LINUX to "Linux Chrome 134 Desktop",
        IPHONE_SAFARI to "iPhone iOS 18 Safari",
        GOOGLEBOT to "Googlebot Crawler",
        CUSTOM to "Custom User-Agent"
    )

    fun resolve(
        preset: String,
        customUa: String,
        desktopOverride: Boolean,
        systemDefaultUa: String? = null
    ): String {
        if (preset == CUSTOM && customUa.isNotBlank()) return customUa
        if (preset == SYSTEM_WEBVIEW && !desktopOverride && !systemDefaultUa.isNullOrBlank()) {
            return systemDefaultUa
        }
        if (desktopOverride && (preset == ANDROID_CHROME || preset == SYSTEM_WEBVIEW)) {
            return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        }
        return when (preset) {
            DESKTOP_CHROME_WIN -> "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
            DESKTOP_CHROME_MAC -> "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
            DESKTOP_LINUX -> "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
            IPHONE_SAFARI -> "Mozilla/5.0 (iPhone; CPU iPhone OS 18_3 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Mobile/15E148 Safari/604.1"
            GOOGLEBOT -> "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)"
            SYSTEM_WEBVIEW -> systemDefaultUa?.takeIf { it.isNotBlank() }
                ?: "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.6998.135 Mobile Safari/537.36"
            else -> "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.6998.135 Mobile Safari/537.36"
        }
    }
}

object SearchEngines {
    const val GOOGLE = "GOOGLE"
    const val DUCKDUCKGO = "DUCKDUCKGO"
    const val BRAVE = "BRAVE"
    const val BING = "BING"
    const val STARTPAGE = "STARTPAGE"
    const val CUSTOM = "CUSTOM"

    val allEngines = listOf(
        GOOGLE to "Google",
        DUCKDUCKGO to "DuckDuckGo",
        BRAVE to "Brave Search",
        BING to "Bing",
        STARTPAGE to "Startpage",
        CUSTOM to "Custom Template"
    )

    fun buildQueryUrl(engine: String, customTemplate: String, query: String): String {
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        return when (engine) {
            DUCKDUCKGO -> "https://duckduckgo.com/?q=$encoded"
            BRAVE -> "https://search.brave.com/search?q=$encoded"
            BING -> "https://www.bing.com/search?q=$encoded"
            STARTPAGE -> "https://www.startpage.com/sp/search?query=$encoded"
            CUSTOM -> if (customTemplate.contains("%s")) {
                customTemplate.replace("%s", encoded)
            } else {
                "https://www.google.com/search?q=$encoded"
            }
            else -> "https://www.google.com/search?q=$encoded"
        }
    }
}
