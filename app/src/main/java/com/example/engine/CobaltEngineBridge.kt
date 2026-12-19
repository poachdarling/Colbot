package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.Process
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

data class MemoryTelemetry(
    val javaHeapUsedMb: Int = 0,
    val javaHeapMaxMb: Int = 0,
    val nativeHeapMb: Int = 0,
    val processPssMb: Int = 0,
    val systemAvailMb: Int = 0,
    val isSystemLowMemory: Boolean = false
)

data class StorageFootprint(
    val totalDataMb: Double = 0.0,
    val cacheMb: Double = 0.0,
    val filesMb: Double = 0.0,
    val webViewMb: Double = 0.0,
    val tabStatesMb: Double = 0.0,
    val legacyLeftoversMb: Double = 0.0
)

data class BackgroundEngineStatus(
    val isRunning: Boolean = false,
    val totalTabs: Int = 1,
    val liveWebViews: Int = 1,
    val hibernatedTabs: Int = 0,
    val activeProfileName: String = "Personal Main",
    val activeProxySummary: String = "DIRECT",
    val ramMb: Int = 0,
    val mcpRunning: Boolean = false,
    val mcpPort: Int = 1026,
    val lastTrimMessage: String? = null
)

object CobaltEngineBridge {
    private val _status = MutableStateFlow(BackgroundEngineStatus())
    val status: StateFlow<BackgroundEngineStatus> = _status.asStateFlow()

    @Volatile
    var onTrimRamRequested: (() -> Unit)? = null

    @Volatile
    var onCreateBackgroundTabRequested: ((String?) -> Unit)? = null

    @Volatile
    var onBackgroundModeStopped: (() -> Unit)? = null

    @Volatile
    var onSaveWorkspaceRequested: (() -> Unit)? = null

    @Volatile
    var onToggleMcpRequested: (() -> Unit)? = null

    fun setServiceRunning(running: Boolean) {
        _status.update { it.copy(isRunning = running) }
    }

    fun updateMcpStatus(running: Boolean, port: Int) {
        _status.update { it.copy(mcpRunning = running, mcpPort = port) }
    }

    fun updateSnapshot(
        totalTabs: Int,
        liveWebViews: Int,
        hibernatedTabs: Int,
        profileName: String,
        proxySummary: String,
        ramMb: Int
    ) {
        _status.update {
            it.copy(
                totalTabs = totalTabs,
                liveWebViews = liveWebViews,
                hibernatedTabs = hibernatedTabs,
                activeProfileName = profileName,
                activeProxySummary = proxySummary,
                ramMb = ramMb
            )
        }
    }

    fun recordTrimResult(message: String) {
        _status.update { it.copy(lastTrimMessage = message) }
    }

    fun readMemoryTelemetry(context: Context): MemoryTelemetry {
        val runtime = Runtime.getRuntime()
        val javaUsedMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)).toInt()
        val javaMaxMb = (runtime.maxMemory() / (1024L * 1024L)).toInt()
        val nativeMb = (Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)).toInt()

        var pssMb = javaUsedMb + nativeMb
        var availMb = 0
        var lowMem = false
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val memInfo = ActivityManager.MemoryInfo()
                am.getMemoryInfo(memInfo)
                availMb = (memInfo.availMem / (1024L * 1024L)).toInt()
                lowMem = memInfo.lowMemory

                val pidInfo = am.getProcessMemoryInfo(intArrayOf(Process.myPid()))
                if (pidInfo.isNotEmpty()) {
                    pssMb = (pidInfo[0].totalPss / 1024).coerceAtLeast(1)
                }
            }
        }

        return MemoryTelemetry(
            javaHeapUsedMb = javaUsedMb,
            javaHeapMaxMb = javaMaxMb,
            nativeHeapMb = nativeMb,
            processPssMb = pssMb,
            systemAvailMb = availMb,
            isSystemLowMemory = lowMem
        )
    }

    fun readStorageFootprint(context: Context): StorageFootprint {
        val dataRoot = context.filesDir.parentFile ?: context.filesDir
        val cacheBytes = dirSizeBytes(context.cacheDir)
        val filesBytes = dirSizeBytes(context.filesDir)
        val tabStatesBytes = dirSizeBytes(File(context.filesDir, "cobalt_tab_states"))
        val webViewBytes = (dataRoot.listFiles() ?: emptyArray())
            .filter { it.name.startsWith("app_webview", ignoreCase = true) }
            .sumOf { dirSizeBytes(it) }
        val legacyBytes = findLegacyArtifactDirs(context).sumOf { dirSizeBytes(it) }
        val totalBytes = dirSizeBytes(dataRoot)
        fun toMb(b: Long) = (b / (1024.0 * 1024.0))
        return StorageFootprint(
            totalDataMb = toMb(totalBytes),
            cacheMb = toMb(cacheBytes),
            filesMb = toMb(filesBytes),
            webViewMb = toMb(webViewBytes),
            tabStatesMb = toMb(tabStatesBytes),
            legacyLeftoversMb = toMb(legacyBytes)
        )
    }

    /**
     * Removes any leftover Ubuntu/PRoot/Craft directories from older builds and trims
     * oversized HTTP/code cache while preserving profiles, cookies, and active tab bundles.
     */
    fun purgeLegacyArtifacts(context: Context): Long {
        var reclaimed = 0L
        findLegacyArtifactDirs(context).forEach { dir ->
            reclaimed += dirSizeBytes(dir)
            runCatching { dir.deleteRecursively() }
        }
        return reclaimed
    }

    fun purgeDiskCacheAndLegacy(context: Context): Long {
        var reclaimed = purgeLegacyArtifacts(context)
        reclaimed += clearCacheDirPreservingCookies(context.cacheDir)
        context.codeCacheDir?.let { cc ->
            reclaimed += dirSizeBytes(cc)
            runCatching { cc.listFiles()?.forEach { it.deleteRecursively() } }
        }
        return reclaimed
    }

    private fun findLegacyArtifactDirs(context: Context): List<File> {
        val roots = listOfNotNull(context.filesDir, context.cacheDir, context.filesDir.parentFile)
        val legacyNames = setOf("ubuntu", "ubuntu-fs", "proot", "proot-tmp", "rootfs", "craft-anything", "termux")
        val matches = mutableListOf<File>()
        roots.forEach { root ->
            root.listFiles()?.forEach { child ->
                val lower = child.name.lowercase()
                if (legacyNames.any { lower == it || lower.startsWith("ubuntu") || lower.startsWith("proot") || lower.startsWith("craft") }) {
                    matches.add(child)
                }
            }
        }
        return matches
    }

    private fun clearCacheDirPreservingCookies(cacheDir: File): Long {
        var freed = 0L
        cacheDir.listFiles()?.forEach { child ->
            if (!child.name.contains("cookie", ignoreCase = true)) {
                freed += dirSizeBytes(child)
                runCatching { child.deleteRecursively() }
            }
        }
        return freed
    }

    private fun dirSizeBytes(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        var total = 0L
        file.listFiles()?.forEach { child ->
            total += dirSizeBytes(child)
        }
        return total
    }
}
