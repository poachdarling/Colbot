package com.example.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.URLUtil
import androidx.core.content.FileProvider
import com.example.data.model.DownloadEntity
import com.example.data.model.ProxyConfigEntity
import com.example.data.repository.BrowserRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class CobaltDownloadEngine(
    private val context: Context,
    private val repository: BrowserRepository,
    private val cookieManager: CookieSessionManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    fun startDownload(
        profileId: Long,
        profileKey: String,
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?,
        proxy: ProxyConfigEntity?
    ) {
        val guessedName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .ifBlank { "download_${System.currentTimeMillis()}" }

        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        if (!dir.exists()) dir.mkdirs()

        var targetFile = File(dir, guessedName)
        var suffix = 1
        val base = guessedName.substringBeforeLast(".", guessedName)
        val ext = guessedName.substringAfterLast(".", "")
        while (targetFile.exists()) {
            val nextName = if (ext.isNotEmpty() && ext != guessedName) "${base}_$suffix.$ext" else "${base}_$suffix"
            targetFile = File(dir, nextName)
            suffix++
        }

        val initialEntity = DownloadEntity(
            profileId = profileId,
            fileName = targetFile.name,
            url = url,
            mimeType = mimeType ?: "application/octet-stream",
            localPath = targetFile.absolutePath,
            status = "DOWNLOADING"
        )

        scope.launch {
            val id = repository.insertDownload(initialEntity)
            val entity = initialEntity.copy(id = id)
            val job = launch {
                performDownload(entity, profileKey, userAgent, proxy, targetFile)
            }
            activeJobs[id] = job
        }
    }

    private suspend fun performDownload(
        entity: DownloadEntity,
        profileKey: String,
        userAgent: String,
        proxy: ProxyConfigEntity?,
        targetFile: File
    ) {
        try {
            val clientBuilder = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)

            if (proxy != null && !proxy.protocol.equals("DOH_TUNNEL", ignoreCase = true)) {
                val pType = when (proxy.protocol.uppercase()) {
                    "SOCKS4", "SOCKS5" -> Proxy.Type.SOCKS
                    else -> Proxy.Type.HTTP
                }
                clientBuilder.proxy(Proxy(pType, InetSocketAddress(proxy.host, proxy.port)))
                if (proxy.username.isNotBlank() && pType == Proxy.Type.HTTP) {
                    clientBuilder.proxyAuthenticator(Authenticator { _, resp ->
                        resp.request.newBuilder()
                            .header("Proxy-Authorization", Credentials.basic(proxy.username, proxy.password))
                            .build()
                    })
                }
            }

            val cookieHeader = withContext(Dispatchers.Main) {
                runCatching {
                    cookieManager.cookieManagerForProfile(profileKey).getCookie(entity.url).orEmpty()
                }.getOrDefault("")
            }
            val reqBuilder = Request.Builder()
                .url(entity.url)
                .header("User-Agent", userAgent)
            if (cookieHeader.isNotBlank()) {
                reqBuilder.header("Cookie", cookieHeader)
            }

            clientBuilder.build().newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    repository.updateDownload(entity.copy(status = "FAILED"))
                    return
                }
                val body = response.body ?: run {
                    repository.updateDownload(entity.copy(status = "FAILED"))
                    return
                }
                val totalBytes = body.contentLength()
                val buf = ByteArray(16384)
                var downloaded = 0L
                var lastReported = 0L

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (downloaded - lastReported > 65_536L) {
                                lastReported = downloaded
                                repository.updateDownload(
                                    entity.copy(
                                        totalBytes = totalBytes,
                                        downloadedBytes = downloaded,
                                        status = "DOWNLOADING"
                                    )
                                )
                            }
                        }
                    }
                }
                repository.updateDownload(
                    entity.copy(
                        totalBytes = if (totalBytes > 0) totalBytes else downloaded,
                        downloadedBytes = downloaded,
                        status = "COMPLETED"
                    )
                )
            }
        } catch (_: Exception) {
            repository.updateDownload(entity.copy(status = "FAILED"))
        } finally {
            activeJobs.remove(entity.id)
        }
    }

    fun cancelDownload(download: DownloadEntity) {
        activeJobs.remove(download.id)?.cancel()
        scope.launch {
            repository.updateDownload(download.copy(status = "CANCELLED"))
        }
    }

    fun openDownloadedFile(download: DownloadEntity): Boolean {
        val file = File(download.localPath)
        if (!file.exists()) return false
        return runCatching {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, download.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
