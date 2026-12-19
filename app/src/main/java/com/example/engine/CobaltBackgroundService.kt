package com.example.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class CobaltBackgroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                CobaltEngineBridge.setServiceRunning(false)
                CobaltEngineBridge.onBackgroundModeStopped?.invoke()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TRIM_RAM -> {
                CobaltEngineBridge.onTrimRamRequested?.invoke()
                val telemetry = CobaltEngineBridge.readMemoryTelemetry(this)
                CobaltEngineBridge.recordTrimResult("RAM trimmed • ${telemetry.processPssMb} MB")
            }
            ACTION_CREATE_BG_TAB -> {
                CobaltEngineBridge.onCreateBackgroundTabRequested?.invoke(null)
            }
        }

        CobaltEngineBridge.setServiceRunning(true)
        val initialNotification = buildEngineNotification(CobaltEngineBridge.status.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                initialNotification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        if (observerJob == null) {
            observerJob = serviceScope.launch {
                CobaltEngineBridge.status.collectLatest { snapshot ->
                    delay(350)
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIFICATION_ID, buildEngineNotification(snapshot))
                }
            }
        }

        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        CobaltEngineBridge.onSaveWorkspaceRequested?.invoke()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        CobaltEngineBridge.onSaveWorkspaceRequested?.invoke()
        CobaltEngineBridge.setServiceRunning(false)
        observerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildEngineNotification(snapshot: BackgroundEngineStatus): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val openAppPending = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val newTabIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_NEW_TAB
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val newTabPending = PendingIntent.getActivity(
            this,
            101,
            newTabIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val trimIntent = Intent(this, CobaltBackgroundService::class.java).apply {
            action = ACTION_TRIM_RAM
        }
        val trimPending = PendingIntent.getService(
            this,
            102,
            trimIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, CobaltBackgroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            103,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val memLabel = if (snapshot.ramMb > 0) "${snapshot.ramMb} MB RAM" else "Low-RAM active"
        val mcpLabel = if (snapshot.mcpRunning) "MCP :${snapshot.mcpPort}" else "MCP OFF"
        val title = "${snapshot.activeProfileName} • ${snapshot.activeProxySummary} • $mcpLabel"
        val summary = "${snapshot.liveWebViews} live / ${snapshot.hibernatedTabs} sleeping tabs • $memLabel"

        return NotificationCompat.Builder(this, CHANNEL_ENGINE_ID)
            .setSmallIcon(R.drawable.ic_cobalt_notif)
            .setContentTitle(title)
            .setContentText(summary)
            .setSubText("Cobalt Engine + MCP")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppPending)
            .addAction(0, "+ New Tab", newTabPending)
            .addAction(0, "Trim RAM", trimPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ENGINE_ID = "cobalt_background_engine"
        const val CHANNEL_WEB_ALERTS_ID = "cobalt_web_alerts"
        const val NOTIFICATION_ID = 4101
        private var webAlertSeq = 5000

        const val ACTION_START = "com.example.action.START_BG_ENGINE"
        const val ACTION_STOP = "com.example.action.STOP_BG_ENGINE"
        const val ACTION_TRIM_RAM = "com.example.action.TRIM_RAM"
        const val ACTION_CREATE_BG_TAB = "com.example.action.CREATE_BG_TAB"
        const val ACTION_OPEN_NEW_TAB = "com.example.action.OPEN_NEW_TAB"

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ENGINE_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ENGINE_ID,
                        "Cobalt Background Engine",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Keeps proxies, background tabs, and quick tab creation ready"
                        setShowBadge(false)
                    }
                )
            }
            if (nm.getNotificationChannel(CHANNEL_WEB_ALERTS_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_WEB_ALERTS_ID,
                        "Web Page Notifications",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Alerts from websites and tab creation notifications"
                    }
                )
            }
        }

        fun start(context: Context) {
            ensureChannels(context)
            val intent = Intent(context, CobaltBackgroundService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, CobaltBackgroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun postWebAlertNotification(context: Context, title: String, body: String, tabUrl: String? = null) {
            ensureChannels(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val openIntent = Intent(context, MainActivity::class.java).apply {
                if (!tabUrl.isNullOrBlank()) {
                    action = Intent.ACTION_VIEW
                    data = android.net.Uri.parse(tabUrl)
                } else {
                    action = ACTION_OPEN_NEW_TAB
                }
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val pending = PendingIntent.getActivity(
                context,
                ++webAlertSeq,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val newTabPending = PendingIntent.getActivity(
                context,
                ++webAlertSeq,
                Intent(context, MainActivity::class.java).apply {
                    action = ACTION_OPEN_NEW_TAB
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_WEB_ALERTS_ID)
                .setSmallIcon(R.drawable.ic_cobalt_notif)
                .setContentTitle(title.ifBlank { "Cobalt Alert" })
                .setContentText(body.ifBlank { "Tap to open in Cobalt" })
                .setAutoCancel(true)
                .setContentIntent(pending)
                .addAction(0, "+ New Tab", newTabPending)
                .build()
            runCatching {
                nm.notify(webAlertSeq, notif)
            }
        }
    }
}
