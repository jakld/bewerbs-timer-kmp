package com.jakld.bewerbstimer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jakld.bewerbstimer.InstallSupport
import com.jakld.bewerbstimer.PlatformBackHandler
import com.jakld.bewerbstimer.ui.theme.Brand
import com.jakld.bewerbstimer.ui.theme.LocalAppColors

/**
 * Web app in a browser tab: explains that the ESP connection only works in the
 * installed app and offers installing (Chrome's prompt, or instructions).
 */
@Composable
fun InstallDialog(install: InstallSupport, onClose: () -> Unit) {
    val colors = LocalAppColors.current
    val canPrompt by install.canPrompt.collectAsState()
    PlatformBackHandler(enabled = true, onBack = onClose)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .safeDrawingPadding()
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(if (colors.dark) colors.surface else Brand.white)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText("App installieren", style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.red))
            val body = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = colors.ink)
            BasicText(
                "Die Verbindung zum ESP funktioniert nur in der installierten App. Hier im Browser " +
                    "kannst du BewerbsTimer als Stoppuhr ohne ESP verwenden.",
                style = body,
            )
            when {
                canPrompt -> DialogButton("Installieren", filled = true) {
                    install.prompt()
                    onClose()
                }
                install.isIos -> BasicText("In Safari auf „Teilen“ tippen und „Zum Home-Bildschirm“ wählen.", style = body)
                else -> BasicText("Im Browser-Menü (⋮) „App installieren“ wählen.", style = body)
            }
            BasicText(
                "Steht dort „kann nicht installiert werden“: in den Website-Einstellungen dieser Seite " +
                    "„Löschen & zurücksetzen“ wählen und die Seite neu öffnen.",
                style = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, color = colors.muted),
            )
            DialogButton("Schließen", filled = false, onClick = onClose)
        }
    }
}
