package com.example.widgetapp

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.RemoteViews
import android.widget.Toast

class TimeoutWidgetProvider : AppWidgetProvider() {

    companion object {
        private const val ACTION_TOGGLE_TIMEOUT = "com.example.widgetapp.ACTION_TOGGLE_TIMEOUT"

        // Cycle: 30s -> 60s -> 2m -> 5m -> 15m -> Never -> 15s -> 30s ...
        private val TIMEOUTS_MS = listOf(
            30_000,
            60_000,
            120_000,
            300_000,
            900_000,
            Int.MAX_VALUE, // "Never" best-effort
            15_000
        )
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, buildRemoteViews(context, id))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        if (intent.action == ACTION_TOGGLE_TIMEOUT) {

            // Need special permission (user enables it manually in Settings)
            if (!Settings.System.canWrite(context)) {
                Toast.makeText(context, "Enable 'Modify system settings' for this app", Toast.LENGTH_SHORT).show()
                openWriteSettingsScreen(context)
                return
            }

            val current = getScreenOffTimeout(context)
            val next = getNextTimeout(current)

            val ok = Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_OFF_TIMEOUT,
                next
            )

            if (!ok) {
                Toast.makeText(context, "Failed to change timeout (device restricted)", Toast.LENGTH_SHORT).show()
            }

            // Refresh all widget instances
            val mgr = AppWidgetManager.getInstance(context)
            val widgetIds = mgr.getAppWidgetIds(ComponentName(context, TimeoutWidgetProvider::class.java))
            widgetIds.forEach { id ->
                mgr.updateAppWidget(id, buildRemoteViews(context, id))
            }
        }
    }

    private fun buildRemoteViews(context: Context, appWidgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_timeout)

        val current = getScreenOffTimeout(context)
        val label = formatTimeoutLabel(current)
        views.setTextViewText(R.id.tvTimeout, label)

        val clickIntent = Intent(context, TimeoutWidgetProvider::class.java).apply {
            action = ACTION_TOGGLE_TIMEOUT
        }

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getBroadcast(context, appWidgetId, clickIntent, flags)
        views.setOnClickPendingIntent(R.id.root, pi)

        return views
    }

    private fun getScreenOffTimeout(context: Context): Int {
        return try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
        } catch (_: Settings.SettingNotFoundException) {
            30_000
        }
    }

    private fun getNextTimeout(current: Int): Int {
        val exactIndex = TIMEOUTS_MS.indexOfFirst { it == current }
        if (exactIndex >= 0) {
            return TIMEOUTS_MS[(exactIndex + 1) % TIMEOUTS_MS.size]
        }

        // If OEM stores slightly different values, pick the next higher step, else wrap.
        val next = TIMEOUTS_MS.firstOrNull { it > current } ?: TIMEOUTS_MS.first()
        return next
    }

    private fun formatTimeoutLabel(ms: Int): String {
        if (ms >= Int.MAX_VALUE / 2) return "Never"
        return when {
            ms < 60_000 -> "${ms / 1000}s"
            ms % 60_000 == 0 -> "${ms / 60_000}m"
            else -> "${ms / 1000}s"
        }
    }

    private fun openWriteSettingsScreen(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}