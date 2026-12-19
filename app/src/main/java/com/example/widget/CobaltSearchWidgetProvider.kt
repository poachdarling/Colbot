package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.engine.CobaltBackgroundService
import com.example.engine.CobaltEngineBridge

class CobaltSearchWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, buildRemoteViews(context))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_TRIM_RAM -> {
                CobaltEngineBridge.onTrimRamRequested?.invoke()
                val telemetry = CobaltEngineBridge.readMemoryTelemetry(context)
                CobaltEngineBridge.recordTrimResult("RAM trimmed • ${telemetry.processPssMb} MB")
                updateAll(context)
            }
            ACTION_WIDGET_REFRESH -> {
                updateAll(context)
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_SEARCH = "com.example.widget.ACTION_SEARCH"
        const val ACTION_WIDGET_INCOGNITO = "com.example.widget.ACTION_INCOGNITO"
        const val ACTION_WIDGET_DEVTOOLS = "com.example.widget.ACTION_DEVTOOLS"
        const val ACTION_WIDGET_TRIM_RAM = "com.example.widget.ACTION_TRIM_RAM"
        const val ACTION_WIDGET_REFRESH = "com.example.widget.ACTION_REFRESH"

        fun updateAll(context: Context) {
            runCatching {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, CobaltSearchWidgetProvider::class.java)
                val ids = appWidgetManager.getAppWidgetIds(component)
                if (ids.isNotEmpty()) {
                    val views = buildRemoteViews(context)
                    ids.forEach { appWidgetManager.updateAppWidget(it, views) }
                }
            }
        }

        fun canPinWidget(context: Context): Boolean {
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
        }

        fun requestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val mgr = AppWidgetManager.getInstance(context)
            if (!mgr.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, CobaltSearchWidgetProvider::class.java)
            return mgr.requestPinAppWidget(provider, null, null)
        }

        private fun buildRemoteViews(context: Context): RemoteViews {
            val status = CobaltEngineBridge.status.value
            val views = RemoteViews(context.packageName, R.layout.widget_cobalt_command)

            val tabLabel = if (status.totalTabs == 1) "1 tab" else "${status.totalTabs} tabs"
            views.setTextViewText(
                R.id.widget_status_line,
                "${status.activeProfileName} • $tabLabel • ${status.activeProxySummary}"
            )
            val mcpText = if (status.mcpRunning) {
                "MCP :${status.mcpPort} ON • ${status.ramMb} MB RAM"
            } else {
                "MCP OFF • ${status.ramMb} MB RAM"
            }
            views.setTextViewText(R.id.widget_mcp_line, mcpText)
            views.setTextColor(
                R.id.widget_mcp_line,
                if (status.mcpRunning) 0xFF34D399.toInt() else 0xFF94A3B8.toInt()
            )

            val searchIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_WIDGET_SEARCH
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            views.setOnClickPendingIntent(
                R.id.widget_search_bar,
                PendingIntent.getActivity(
                    context,
                    701,
                    searchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            val newTabIntent = Intent(context, MainActivity::class.java).apply {
                action = CobaltBackgroundService.ACTION_OPEN_NEW_TAB
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_new_tab,
                PendingIntent.getActivity(
                    context,
                    702,
                    newTabIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            val stealthIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_WIDGET_INCOGNITO
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_stealth,
                PendingIntent.getActivity(
                    context,
                    703,
                    stealthIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            val trimIntent = Intent(context, CobaltSearchWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_TRIM_RAM
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_trim,
                PendingIntent.getBroadcast(
                    context,
                    704,
                    trimIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            val devToolsIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_WIDGET_DEVTOOLS
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_devtools,
                PendingIntent.getActivity(
                    context,
                    705,
                    devToolsIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            return views
        }
    }
}
