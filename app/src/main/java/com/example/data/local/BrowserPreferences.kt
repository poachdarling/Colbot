package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.browserDataStore: DataStore<Preferences> by preferencesDataStore(name = "cobalt_prefs")

enum class ThemeMode { SYSTEM, DARK, LIGHT }

data class BrowserUiSettings(
    val activeProfileId: Long = 1L,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val bottomAddressBar: Boolean = true,
    val showTabStrip: Boolean = true,
    val swipeTabsInOmnibox: Boolean = true,
    val pullToRefresh: Boolean = true,
    val customDohServer: String = "https://cloudflare-dns.com/dns-query",
    val globalAdBlockStrict: Boolean = false,
    val keepScreenOnDevTools: Boolean = false,
    val backgroundEngineEnabled: Boolean = true,
    val ultraLowRamMode: Boolean = false,
    val maxLiveWebViews: Int = 12,
    val blockImagesGlobal: Boolean = false,
    val webNotificationsEnabled: Boolean = true,
    val autoHibernateOnBackground: Boolean = false,
    val keepProfileTabsWarm: Boolean = true,
    val mcpServerEnabled: Boolean = true,
    val mcpServerPort: Int = 1026,
    val mcpAllowLan: Boolean = false
)

class BrowserPreferences(private val context: Context) {
    private object Keys {
        val ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BOTTOM_ADDRESS_BAR = booleanPreferencesKey("bottom_address_bar")
        val SHOW_TAB_STRIP = booleanPreferencesKey("show_tab_strip")
        val SWIPE_TABS = booleanPreferencesKey("swipe_tabs")
        val PULL_TO_REFRESH = booleanPreferencesKey("pull_to_refresh")
        val CUSTOM_DOH = stringPreferencesKey("custom_doh")
        val GLOBAL_ADBLOCK_STRICT = booleanPreferencesKey("global_adblock_strict")
        val KEEP_SCREEN_ON_DEVTOOLS = booleanPreferencesKey("keep_screen_on_devtools")
        val BACKGROUND_ENGINE_ENABLED = booleanPreferencesKey("background_engine_enabled")
        val ULTRA_LOW_RAM_MODE = booleanPreferencesKey("ultra_low_ram_mode_v2")
        val MAX_LIVE_WEBVIEWS = intPreferencesKey("max_live_webviews_v2")
        val BLOCK_IMAGES_GLOBAL = booleanPreferencesKey("block_images_global")
        val WEB_NOTIFICATIONS_ENABLED = booleanPreferencesKey("web_notifications_enabled")
        val AUTO_HIBERNATE_ON_BG = booleanPreferencesKey("auto_hibernate_on_bg_v2")
        val KEEP_PROFILE_TABS_WARM = booleanPreferencesKey("keep_profile_tabs_warm")
        val LIVE_WORKSPACE_JSON = stringPreferencesKey("live_workspace_json")
        val MCP_SERVER_ENABLED = booleanPreferencesKey("mcp_server_enabled")
        val MCP_SERVER_PORT = intPreferencesKey("mcp_server_port")
        val MCP_ALLOW_LAN = booleanPreferencesKey("mcp_allow_lan")
    }

    val settingsFlow: Flow<BrowserUiSettings> = context.browserDataStore.data.map { prefs ->
        BrowserUiSettings(
            activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: 1L,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            bottomAddressBar = prefs[Keys.BOTTOM_ADDRESS_BAR] ?: true,
            showTabStrip = prefs[Keys.SHOW_TAB_STRIP] ?: true,
            swipeTabsInOmnibox = prefs[Keys.SWIPE_TABS] ?: true,
            pullToRefresh = prefs[Keys.PULL_TO_REFRESH] ?: true,
            customDohServer = prefs[Keys.CUSTOM_DOH] ?: "https://cloudflare-dns.com/dns-query",
            globalAdBlockStrict = prefs[Keys.GLOBAL_ADBLOCK_STRICT] ?: false,
            keepScreenOnDevTools = prefs[Keys.KEEP_SCREEN_ON_DEVTOOLS] ?: false,
            backgroundEngineEnabled = prefs[Keys.BACKGROUND_ENGINE_ENABLED] ?: true,
            ultraLowRamMode = prefs[Keys.ULTRA_LOW_RAM_MODE] ?: false,
            maxLiveWebViews = (prefs[Keys.MAX_LIVE_WEBVIEWS] ?: 12).coerceIn(1, 16),
            blockImagesGlobal = prefs[Keys.BLOCK_IMAGES_GLOBAL] ?: false,
            webNotificationsEnabled = prefs[Keys.WEB_NOTIFICATIONS_ENABLED] ?: true,
            autoHibernateOnBackground = prefs[Keys.AUTO_HIBERNATE_ON_BG] ?: false,
            keepProfileTabsWarm = prefs[Keys.KEEP_PROFILE_TABS_WARM] ?: true,
            mcpServerEnabled = prefs[Keys.MCP_SERVER_ENABLED] ?: true,
            mcpServerPort = (prefs[Keys.MCP_SERVER_PORT] ?: 1026).coerceIn(1024, 65535),
            mcpAllowLan = prefs[Keys.MCP_ALLOW_LAN] ?: false
        )
    }

    val liveWorkspaceFlow: Flow<String?> = context.browserDataStore.data.map { prefs ->
        prefs[Keys.LIVE_WORKSPACE_JSON]
    }

    suspend fun setLiveWorkspaceJson(json: String) {
        context.browserDataStore.edit { it[Keys.LIVE_WORKSPACE_JSON] = json }
    }

    suspend fun setActiveProfileId(id: Long) {
        context.browserDataStore.edit { it[Keys.ACTIVE_PROFILE_ID] = id }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.browserDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setBottomAddressBar(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.BOTTOM_ADDRESS_BAR] = enabled }
    }

    suspend fun setShowTabStrip(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.SHOW_TAB_STRIP] = enabled }
    }

    suspend fun setSwipeTabs(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.SWIPE_TABS] = enabled }
    }

    suspend fun setPullToRefresh(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.PULL_TO_REFRESH] = enabled }
    }

    suspend fun setCustomDohServer(url: String) {
        context.browserDataStore.edit { it[Keys.CUSTOM_DOH] = url }
    }

    suspend fun setGlobalAdBlockStrict(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.GLOBAL_ADBLOCK_STRICT] = enabled }
    }

    suspend fun setBackgroundEngineEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.BACKGROUND_ENGINE_ENABLED] = enabled }
    }

    suspend fun setUltraLowRamMode(enabled: Boolean) {
        context.browserDataStore.edit {
            it[Keys.ULTRA_LOW_RAM_MODE] = enabled
        }
    }

    suspend fun setMaxLiveWebViews(count: Int) {
        context.browserDataStore.edit { it[Keys.MAX_LIVE_WEBVIEWS] = count.coerceIn(1, 16) }
    }

    suspend fun setBlockImagesGlobal(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.BLOCK_IMAGES_GLOBAL] = enabled }
    }

    suspend fun setWebNotificationsEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.WEB_NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setAutoHibernateOnBackground(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.AUTO_HIBERNATE_ON_BG] = enabled }
    }

    suspend fun setKeepProfileTabsWarm(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.KEEP_PROFILE_TABS_WARM] = enabled }
    }

    suspend fun setMcpServerEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.MCP_SERVER_ENABLED] = enabled }
    }

    suspend fun setMcpServerPort(port: Int) {
        context.browserDataStore.edit { it[Keys.MCP_SERVER_PORT] = port.coerceIn(1024, 65535) }
    }

    suspend fun setMcpAllowLan(allow: Boolean) {
        context.browserDataStore.edit { it[Keys.MCP_ALLOW_LAN] = allow }
    }
}
