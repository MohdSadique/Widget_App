package com.example.widgetapp

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {

    companion object {
        // Cycle: 30s -> 60s -> 2m -> 5m -> 15m -> Never -> 15s -> 30s ...
        private val TIMEOUTS_MS = listOf(
            30_000,
            60_000,
            120_000,
            300_000,
            900_000,
            Int.MAX_VALUE, // "Never"
            15_000
        )
    }

    private lateinit var tvCurrentTimeout: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        tvCurrentTimeout = findViewById(R.id.tvCurrentTimeout)
        val btnToggle = findViewById<Button>(R.id.btnToggle)

        btnToggle.setOnClickListener {
            toggleTimeout()
        }
    }

    override fun onResume() {
        super.onResume()
        updateUI()
    }

    private fun updateUI() {
        val current = getScreenOffTimeout()
        tvCurrentTimeout.text = "Current: ${formatTimeoutLabel(current)}"
    }

    private fun toggleTimeout() {
        if (!Settings.System.canWrite(this)) {
            Toast.makeText(this, "Enable 'Modify system settings'", Toast.LENGTH_SHORT).show()
            openWriteSettingsScreen()
            return
        }

        val current = getScreenOffTimeout()
        val next = getNextTimeout(current)

        val ok = Settings.System.putInt(
            contentResolver,
            Settings.System.SCREEN_OFF_TIMEOUT,
            next
        )

        if (ok) {
            updateUI()
            refreshWidgets()
        } else {
            Toast.makeText(this, "Failed to change timeout", Toast.LENGTH_SHORT).show()
        }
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

    private fun openWriteSettingsScreen() {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
        }
        startActivity(intent)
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