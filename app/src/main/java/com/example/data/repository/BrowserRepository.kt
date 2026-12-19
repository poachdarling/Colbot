package com.example.data.repository

import com.example.data.local.BrowserPreferences
import com.example.data.local.BrowserUiSettings
import com.example.data.local.BuiltInDefaults
import com.example.data.local.CobaltDatabase
import com.example.data.local.ThemeMode
import com.example.data.model.BookmarkEntity
import com.example.data.model.BrowserProfile
import com.example.data.model.DownloadEntity
import com.example.data.model.ExtensionEntity
import com.example.data.model.ExtensionStorageEntity
import com.example.data.model.HistoryEntity
import com.example.data.model.ProxyConfigEntity
import com.example.data.model.SessionSnapshotEntity
import kotlinx.coroutines.flow.Flow

class BrowserRepository(
    private val db: CobaltDatabase,
    private val prefs: BrowserPreferences
) {
    val profiles: Flow<List<BrowserProfile>> = db.profileDao().observeAll()
    val proxies: Flow<List<ProxyConfigEntity>> = db.proxyDao().observeAll()
    val extensions: Flow<List<ExtensionEntity>> = db.extensionDao().observeAll()
    val allBookmarks: Flow<List<BookmarkEntity>> = db.bookmarkDao().observeAll()
    val sessionSnapshots: Flow<List<SessionSnapshotEntity>> = db.sessionSnapshotDao().observeAll()
    val downloads: Flow<List<DownloadEntity>> = db.downloadDao().observeAll()
    val uiSettings: Flow<BrowserUiSettings> = prefs.settingsFlow
    val liveWorkspaceJson: Flow<String?> = prefs.liveWorkspaceFlow

    suspend fun setLiveWorkspaceJson(json: String) = prefs.setLiveWorkspaceJson(json)

    fun bookmarksForProfile(profileId: Long): Flow<List<BookmarkEntity>> =
        db.bookmarkDao().observeForProfile(profileId)

    fun historyForProfile(profileId: Long): Flow<List<HistoryEntity>> =
        db.historyDao().observeForProfile(profileId)

    suspend fun ensureSeeded(): List<BrowserProfile> {
        if (db.profileDao().count() == 0) {
            val defaults = BuiltInDefaults.defaultProfiles()
            val firstId = db.profileDao().insert(defaults.first())
            defaults.drop(1).forEach { db.profileDao().insert(it) }
            prefs.setActiveProfileId(firstId)
        }
        if (db.extensionDao().count() == 0) {
            BuiltInDefaults.defaultExtensions().forEach { db.extensionDao().insert(it) }
        }
        val existingProxies = db.proxyDao().getAll()
        if (existingProxies.isEmpty()) {
            BuiltInDefaults.defaultProxies().forEach { db.proxyDao().insert(it) }
        } else {
            BuiltInDefaults.defaultProxies().forEach { preset ->
                val alreadyPresent = existingProxies.any {
                    (preset.dohUrl.isNotBlank() && it.dohUrl.equals(preset.dohUrl, ignoreCase = true)) ||
                        it.name.equals(preset.name, ignoreCase = true)
                }
                if (!alreadyPresent) {
                    db.proxyDao().insert(preset)
                }
            }
        }
        return db.profileDao().getAll()
    }

    suspend fun getAllProfiles(): List<BrowserProfile> = db.profileDao().getAll()
    suspend fun getProfileById(id: Long): BrowserProfile? = db.profileDao().getById(id)
    suspend fun saveProfile(profile: BrowserProfile): Long {
        return if (profile.id == 0L) {
            db.profileDao().insert(profile)
        } else {
            db.profileDao().update(profile)
            profile.id
        }
    }
    suspend fun deleteProfile(id: Long) = db.profileDao().deleteById(id)

    suspend fun getAllProxies(): List<ProxyConfigEntity> = db.proxyDao().getAll()
    suspend fun getProxyById(id: Long): ProxyConfigEntity? = db.proxyDao().getById(id)
    suspend fun saveProxy(proxy: ProxyConfigEntity): Long {
        return if (proxy.id == 0L) {
            db.proxyDao().insert(proxy)
        } else {
            db.proxyDao().update(proxy)
            proxy.id
        }
    }
    suspend fun deleteProxy(id: Long) = db.proxyDao().deleteById(id)

    suspend fun getAllExtensions(): List<ExtensionEntity> = db.extensionDao().getAll()
    suspend fun saveExtension(ext: ExtensionEntity): Long {
        return if (ext.id == 0L) {
            db.extensionDao().insert(ext)
        } else {
            db.extensionDao().update(ext)
            ext.id
        }
    }
    suspend fun deleteExtension(id: Long) = db.extensionDao().deleteById(id)

    suspend fun getExtensionStorageValue(extensionId: Long, key: String): String? =
        db.extensionStorageDao().getValue("$extensionId:$key")

    suspend fun setExtensionStorageValue(extensionId: Long, key: String, value: String) {
        db.extensionStorageDao().setValue(
            ExtensionStorageEntity(
                compositeKey = "$extensionId:$key",
                extensionId = extensionId,
                storageKey = key,
                storageValue = value
            )
        )
    }

    suspend fun deleteExtensionStorageValue(extensionId: Long, key: String) {
        db.extensionStorageDao().deleteValue("$extensionId:$key")
    }

    suspend fun listExtensionStorageKeys(extensionId: Long): List<String> =
        db.extensionStorageDao().getAllForExtension(extensionId).map { it.storageKey }

    suspend fun addBookmark(profileId: Long, title: String, url: String, folder: String = "Bookmarks") {
        db.bookmarkDao().insert(
            BookmarkEntity(
                profileId = profileId,
                title = title.ifBlank { url },
                url = url,
                folder = folder
            )
        )
    }

    suspend fun removeBookmarkByUrl(profileId: Long, url: String) =
        db.bookmarkDao().deleteByUrl(url, profileId)

    suspend fun deleteBookmark(id: Long) = db.bookmarkDao().deleteById(id)

    suspend fun recordHistory(profileId: Long, title: String, url: String) {
        if (url.startsWith("about:") || url.startsWith("data:")) return
        db.historyDao().insert(HistoryEntity(profileId = profileId, title = title.ifBlank { url }, url = url))
    }

    suspend fun clearHistory(profileId: Long) = db.historyDao().clearForProfile(profileId)
    suspend fun deleteHistoryEntry(id: Long) = db.historyDao().deleteById(id)

    suspend fun saveSessionSnapshot(snapshot: SessionSnapshotEntity): Long =
        db.sessionSnapshotDao().insert(snapshot)

    suspend fun deleteSessionSnapshot(id: Long) = db.sessionSnapshotDao().deleteById(id)

    suspend fun insertDownload(download: DownloadEntity): Long = db.downloadDao().insert(download)
    suspend fun updateDownload(download: DownloadEntity) = db.downloadDao().update(download)
    suspend fun deleteDownload(id: Long) = db.downloadDao().deleteById(id)
    suspend fun clearFinishedDownloads() = db.downloadDao().clearFinished()

    suspend fun setActiveProfileId(id: Long) = prefs.setActiveProfileId(id)
    suspend fun setThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)
    suspend fun setBottomAddressBar(enabled: Boolean) = prefs.setBottomAddressBar(enabled)
    suspend fun setShowTabStrip(enabled: Boolean) = prefs.setShowTabStrip(enabled)
    suspend fun setSwipeTabs(enabled: Boolean) = prefs.setSwipeTabs(enabled)
    suspend fun setPullToRefresh(enabled: Boolean) = prefs.setPullToRefresh(enabled)
    suspend fun setCustomDohServer(url: String) = prefs.setCustomDohServer(url)
    suspend fun setGlobalAdBlockStrict(enabled: Boolean) = prefs.setGlobalAdBlockStrict(enabled)
    suspend fun setBackgroundEngineEnabled(enabled: Boolean) = prefs.setBackgroundEngineEnabled(enabled)
    suspend fun setUltraLowRamMode(enabled: Boolean) = prefs.setUltraLowRamMode(enabled)
    suspend fun setMaxLiveWebViews(count: Int) = prefs.setMaxLiveWebViews(count)
    suspend fun setBlockImagesGlobal(enabled: Boolean) = prefs.setBlockImagesGlobal(enabled)
    suspend fun setWebNotificationsEnabled(enabled: Boolean) = prefs.setWebNotificationsEnabled(enabled)
    suspend fun setAutoHibernateOnBackground(enabled: Boolean) = prefs.setAutoHibernateOnBackground(enabled)
    suspend fun setKeepProfileTabsWarm(enabled: Boolean) = prefs.setKeepProfileTabsWarm(enabled)
    suspend fun setMcpServerEnabled(enabled: Boolean) = prefs.setMcpServerEnabled(enabled)
    suspend fun setMcpServerPort(port: Int) = prefs.setMcpServerPort(port)
    suspend fun setMcpAllowLan(allow: Boolean) = prefs.setMcpAllowLan(allow)
}
