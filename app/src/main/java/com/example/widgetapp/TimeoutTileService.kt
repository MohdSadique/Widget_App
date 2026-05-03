package com.example.widgetapp

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class TimeoutTileService : TileService() {

    companion object {
        private val TIMEOUTS_MS = listOf(
            15_000,
            30_000,
            60_000,
            120_000,
            300_000,
            900_000,
            Int.MAX_VALUE
        )
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()

        if (!Settings.System.canWrite(this)) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivityAndCollapse(intent)
            return
        }

        val current = getScreenOffTimeout()
        val next = getNextTimeout(current)

        Settings.System.putInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, next)
        
        updateTile()
        refreshWidgets()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val current = getScreenOffTimeout()
        tile.label = "Timeout: ${formatTimeoutLabel(current)}"
        tile.state = Tile.STATE_ACTIVE
        tile.updateTile()
    }

    private fun getScreenOffTimeout(): Int {
        return try {
            Settings.System.getInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
        } catch (_: Settings.SettingNotFoundException) {
            30_000
        }
    }

    private fun getNextTimeout(current: Int): Int {
        val exactIndex = TIMEOUTS_MS.indexOfFirst { it == current }
        if (exactIndex >= 0) {
            return TIMEOUTS_MS[(exactIndex + 1) % TIMEOUTS_MS.size]
        }
        return TIMEOUTS_MS.firstOrNull { it > current } ?: TIMEOUTS_MS.first()
    }

    private fun formatTimeoutLabel(ms: Int): String {
        if (ms >= Int.MAX_VALUE / 2) return "Never"
        return when {
            ms < 60_000 -> "${ms / 1000}s"
            ms % 60_000 == 0 -> "${ms / 60_000}m"
            else -> "${ms / 1000}s"
        }
    }

    private fun refreshWidgets() {
        val intent = Intent(this, TimeoutWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
        }
        val ids = AppWidgetManager.getInstance(application)
            .getAppWidgetIds(ComponentName(application, TimeoutWidgetProvider::class.java))
        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        sendBroadcast(intent)
    }
}