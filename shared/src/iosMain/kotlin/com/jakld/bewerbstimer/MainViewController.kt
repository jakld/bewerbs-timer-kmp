package com.jakld.bewerbstimer

import androidx.compose.ui.window.ComposeUIViewController
import com.jakld.bewerbstimer.settings.ThemeMode
import com.jakld.bewerbstimer.ui.App
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

fun MainViewController(): UIViewController {
    // Keep the screen on the whole time the app is open so the timer stays visible.
    UIApplication.sharedApplication.idleTimerDisabled = true
    return ComposeUIViewController {
        App(onThemeApplied = { mode, _ -> applyInterfaceStyle(mode) })
    }
}

/** Forces light/dark on the window (status bar, keyboard) or follows the system. */
private fun applyInterfaceStyle(mode: ThemeMode) {
    val style = when (mode) {
        ThemeMode.System -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
        ThemeMode.Light -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
        ThemeMode.Dark -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
    }
    UIApplication.sharedApplication.connectedScenes.forEach { scene ->
        (scene as? UIWindowScene)?.windows?.forEach { (it as? UIWindow)?.overrideUserInterfaceStyle = style }
    }
}
