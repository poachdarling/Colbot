package com.example.engine

import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.webkit.ProfileStore
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject

data class CookieItem(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val secure: Boolean = false,
    val httpOnly: Boolean = false,
    val sameSite: String = "Lax"
)

data class TabSnapshotItem(
    val title: String,
    val url: String,
    val desktopMode: Boolean
)

class CookieSessionManager {
    fun isMultiProfileSupported(): Boolean =
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    fun cookieManagerForProfile(profileKey: String): CookieManager {
        return if (isMultiProfileSupported()) {
            runCatching {
                ProfileStore.getInstance().getOrCreateProfile(profileKey).cookieManager
            }.getOrElse { CookieManager.getInstance() }
        } else {
            CookieManager.getInstance()
        }
    }

    fun getCookiesForUrl(profileKey: String, url: String): List<CookieItem> {
        if (url.isBlank() || url.startsWith("about:") || url.startsWith("data:")) return emptyList()
        val cm = cookieManagerForProfile(profileKey)
        val raw = cm.getCookie(url).orEmpty()
        if (raw.isBlank()) return emptyList()
        val domain = extractHost(url)
        val isHttps = url.startsWith("https://", ignoreCase = true)
        return raw.split(";")
            .map { it.trim() }
            .filter { it.contains("=") }
            .map { pair ->
                val idx = pair.indexOf('=')
                CookieItem(
                    name = pair.substring(0, idx).trim(),
                    value = pair.substring(idx + 1).trim(),
                    domain = domain,
                    path = "/",
                    secure = isHttps
                )
            }
    }

    fun setCookie(profileKey: String, url: String, item: CookieItem) {
        val cm = cookieManagerForProfile(profileKey)
        cm.setAcceptCookie(true)
        val cookieHeader = buildString {
            append("${item.name}=${item.value}")
            if (item.domain.isNotBlank()) append("; Domain=${item.domain}")
            append("; Path=${item.path.ifBlank { "/" }}")
            if (item.secure) append("; Secure")
            if (item.httpOnly) append("; HttpOnly")
            if (item.sameSite.isNotBlank()) append("; SameSite=${item.sameSite}")
        }
        val targetUrl = if (url.startsWith("http")) url else "https://${item.domain.trimStart('.')}/"
        cm.setCookie(targetUrl, cookieHeader)
        cm.flush()
    }

    fun deleteCookie(profileKey: String, url: String, cookieName: String) {
        val cm = cookieManagerForProfile(profileKey)
        val domain = extractHost(url)
        cm.setCookie(url, "$cookieName=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
        if (domain.isNotBlank()) {
            cm.setCookie(url, "$cookieName=; Domain=$domain; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
        }
        cm.flush()
    }

    fun clearSiteData(profileKey: String, url: String) {
        val cookies = getCookiesForUrl(profileKey, url)
        cookies.forEach { deleteCookie(profileKey, url, it.name) }
        val host = extractHost(url)
        if (host.isNotBlank() && WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            runCatching {
                val storage = if (isMultiProfileSupported()) {
                    ProfileStore.getInstance().getOrCreateProfile(profileKey).webStorage
                } else {
                    WebStorage.getInstance()
                }
                WebStorageCompat.deleteBrowsingDataForSite(storage, host, {})
            }
        }
    }

    fun clearAllProfileCookies(profileKey: String) {
        val cm = cookieManagerForProfile(profileKey)
        cm.removeAllCookies { cm.flush() }
    }

    fun exportCookiesAsJson(cookies: List<CookieItem>): String {
        val arr = JSONArray()
        cookies.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("name", c.name)
                    put("value", c.value)
                    put("domain", c.domain)
                    put("path", c.path)
                    put("secure", c.secure)
                    put("httpOnly", c.httpOnly)
                    put("sameSite", c.sameSite)
                }
            )
        }
        return arr.toString(2)
    }

    fun exportCookiesAsNetscape(cookies: List<CookieItem>): String = buildString {
        appendLine("# Netscape HTTP Cookie File - Cobalt Export")
        val expiry = (System.currentTimeMillis() / 1000L) + 31_536_000L
        cookies.forEach { c ->
            val domain = if (c.domain.startsWith(".")) c.domain else ".${c.domain}"
            appendLine("$domain\tTRUE\t${c.path.ifBlank { "/" }}\t${c.secure.toString().uppercase()}\t$expiry\t${c.name}\t${c.value}")
        }
    }

    fun importCookies(profileKey: String, fallbackUrl: String, payload: String): Int {
        val trimmed = payload.trim()
        if (trimmed.isEmpty()) return 0
        var count = 0
        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray().apply { put(JSONObject(trimmed)) }
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name")
                if (name.isBlank()) continue
                val value = obj.optString("value")
                val domain = obj.optString("domain").ifBlank { extractHost(fallbackUrl) }
                val path = obj.optString("path", "/")
                val secure = obj.optBoolean("secure", true)
                val httpOnly = obj.optBoolean("httpOnly", false)
                val sameSite = obj.optString("sameSite", "Lax")
                val url = if (domain.isNotBlank()) "https://${domain.trimStart('.')}$path" else fallbackUrl
                setCookie(
                    profileKey,
                    url,
                    CookieItem(name, value, domain, path, secure, httpOnly, sameSite)
                )
                count++
            }
        } else {
            // Try Netscape cookies.txt or raw "k=v; k2=v2" header string
            val lines = trimmed.lines().filter { it.isNotBlank() && !it.startsWith("#") }
            if (lines.any { it.contains("\t") }) {
                lines.forEach { line ->
                    val cols = line.split("\t")
                    if (cols.size >= 7) {
                        val domain = cols[0]
                        val path = cols[2]
                        val secure = cols[3].equals("TRUE", ignoreCase = true)
                        val name = cols[5]
                        val value = cols[6]
                        val url = "http${if (secure) "s" else ""}://${domain.trimStart('.')}$path"
                        setCookie(profileKey, url, CookieItem(name, value, domain, path, secure))
                        count++
                    }
                }
            } else {
                val host = extractHost(fallbackUrl)
                trimmed.split(";").map { it.trim() }.filter { it.contains("=") }.forEach { kv ->
                    val idx = kv.indexOf('=')
                    val name = kv.substring(0, idx).trim()
                    val value = kv.substring(idx + 1).trim()
                    setCookie(profileKey, fallbackUrl, CookieItem(name, value, host))
                    count++
                }
            }
        }
        return count
    }

    fun serializeTabs(tabs: List<TabSnapshotItem>): String {
        val arr = JSONArray()
        tabs.forEach { tab ->
            arr.put(
                JSONObject().apply {
                    put("title", tab.title)
                    put("url", tab.url)
                    put("desktopMode", tab.desktopMode)
                }
            )
        }
        return arr.toString()
    }

    fun deserializeTabs(json: String): List<TabSnapshotItem> {
        val list = mutableListOf<TabSnapshotItem>()
        runCatching {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    TabSnapshotItem(
                        title = o.optString("title", "Tab"),
                        url = o.optString("url", "https://www.google.com"),
                        desktopMode = o.optBoolean("desktopMode", false)
                    )
                )
            }
        }
        return list
    }

    fun extractHost(url: String): String {
        return runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("")
    }
}
