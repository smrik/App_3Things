package com.example

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.ui.MainScreen
import com.example.ui.TaskViewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private val viewModel: TaskViewModel by viewModels()
    private var pendingShares by mutableStateOf<List<String>>(emptyList())

    private var todayRequested by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            receiveShare(intent)
        } else {
            todayRequested = savedInstanceState.getBoolean("todayRequested")
            pendingShares = savedInstanceState.getStringArrayList("pendingShares").orEmpty()
        }
        val preferences = getSharedPreferences("appearance", MODE_PRIVATE)
        val initialDark = preferences.getBoolean("dark", preferences.getBoolean("oled_dark", false))
        applySystemBars(initialDark)

        AppNotifier.createNotificationChannel(this)

        setContent {
            var dark by remember { mutableStateOf(initialDark) }
            MyApplicationTheme(darkTheme = dark) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(
                        viewModel = viewModel,
                        dark = dark,
                        onToggleTheme = {
                            dark = !dark
                            preferences.edit().putBoolean("dark", dark).apply()
                            applySystemBars(dark)
                        },
                        todayRequested = todayRequested,
                        onTodayShown = { todayRequested = false },
                        sharedText = pendingShares.firstOrNull(),
                        onShareConsumed = { pendingShares = pendingShares.drop(1) },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ACTION_TODAY) todayRequested = true
        receiveShare(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // An empty queue also matters. Android can replay the launch intent on recreation.
        outState.putBoolean("todayRequested", todayRequested)
        outState.putStringArrayList("pendingShares", ArrayList(pendingShares))
    }

    private fun receiveShare(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
        val text = shared?.toString() ?: return
        if (text.isBlank() || text in pendingShares) return
        // Android shares a limited transaction buffer across the activity's entire saved state.
        if (text.length + pendingShares.sumOf { it.length } > MAX_DRAFT_CHARS) {
            Toast.makeText(this, "Too much text to share at once. Try a shorter selection.", Toast.LENGTH_LONG).show()
            return
        }
        pendingShares = pendingShares + text
    }

    private fun applySystemBars(dark: Boolean) {
        val clear = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}

internal const val MAX_DRAFT_CHARS = 65_536

private const val ACTION_TODAY = "com.example.OPEN_TODAY"

internal fun openToday(context: android.content.Context) =
    Intent(context, MainActivity::class.java).apply {
        action = ACTION_TODAY
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
