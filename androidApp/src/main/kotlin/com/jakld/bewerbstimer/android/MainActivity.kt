package com.jakld.bewerbstimer.android

import android.app.UiModeManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.jakld.bewerbstimer.AndroidPlatform
import com.jakld.bewerbstimer.AppGraph
import com.jakld.bewerbstimer.protocol.WS_URL
import com.jakld.bewerbstimer.settings.ThemeMode
import com.jakld.bewerbstimer.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Keep the screen on the whole time the app is open so the timer stays visible.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        AndroidPlatform.init(this)
        // Debug builds can point at the fake ESP: adb shell am start -n ... --es wsUrl ws://10.0.2.2:8080/ws
        val url = intent.getStringExtra("wsUrl")?.takeIf { BuildConfig.DEBUG } ?: WS_URL
        val graph = AppGraph.get(url)
        setContent {
            App(graph, onThemeApplied = ::applyTheme)
        }
    }

    private fun applyTheme(mode: ThemeMode, dark: Boolean) {
        // Status/navigation bar icons: dark on white, light on black.
        val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        // Persist the app-level night mode so the splash screen on the next launch matches too.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val nightMode = when (mode) {
                ThemeMode.System -> UiModeManager.MODE_NIGHT_AUTO
                ThemeMode.Light -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.Dark -> UiModeManager.MODE_NIGHT_YES
            }
            getSystemService(UiModeManager::class.java).setApplicationNightMode(nightMode)
        }
    }
}
