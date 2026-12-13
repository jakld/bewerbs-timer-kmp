package com.jakld.bewerbstimer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jakld.bewerbstimer.PlatformBackHandler
import com.jakld.bewerbstimer.protocol.AP_PASS
import com.jakld.bewerbstimer.protocol.AP_SSID
import com.jakld.bewerbstimer.ui.theme.Brand
import com.jakld.bewerbstimer.ui.theme.LocalAppColors

/** Help pop-up for connecting to the timer's Wi-Fi, with a retry button. */
@Composable
fun ConnectionDialog(onClose: () -> Unit, onReconnect: () -> Unit, localNetworkHint: Boolean = false) {
    val colors = LocalAppColors.current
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
                // Swallow taps so only the backdrop closes the dialog.
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText("Nicht verbunden", style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.red))
            val bold = SpanStyle(fontWeight = FontWeight.ExtraBold, color = Brand.red)
            BasicText(
                buildAnnotatedString {
                    append("Öffne die WLAN-Einstellungen deines Handys und verbinde dich mit dem Netzwerk ")
                    withStyle(bold) { append(AP_SSID) }
                    append(" (Standard-Passwort: ")
                    withStyle(bold) { append(AP_PASS) }
                    append("). Komm danach in die App zurück.")
                },
                style = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = colors.ink),
            )
            if (localNetworkHint) {
                BasicText(
                    "Beim ersten Verbinden fragt der Browser, ob die App auf Geräte im lokalen Netzwerk zugreifen darf – bitte erlauben.",
                    style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.muted),
                )
            }
            DialogButton(
                "Erneut versuchen",
                filled = true,
                onClick = {
                    onReconnect()
                    onClose()
                },
            )
            DialogButton("Schließen", filled = false, onClick = onClose)
        }
    }
}

@Composable
internal fun DialogButton(label: String, filled: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = if (filled) 4.dp else 0.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(if (filled) Modifier.background(if (pressed) Brand.redDark else Brand.red) else Modifier.alpha(if (pressed) 0.5f else 1f))
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(vertical = if (filled) 12.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = if (filled) {
                TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Brand.white)
            } else {
                TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.muted)
            },
        )
    }
}
