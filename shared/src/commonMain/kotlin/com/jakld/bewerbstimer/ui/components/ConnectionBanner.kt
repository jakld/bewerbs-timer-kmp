package com.jakld.bewerbstimer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jakld.bewerbstimer.timer.Connection
import com.jakld.bewerbstimer.ui.theme.Brand
import com.jakld.bewerbstimer.ui.theme.LocalAppColors

/**
 * Compact status pill. When disconnected it becomes a tappable button that
 * opens the connection help dialog.
 */
@Composable
fun ConnectionBanner(
    connection: Connection,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Web app in a browser tab: the ESP is only used by the installed app; the pill offers installing. */
    installRequired: Boolean = false,
) {
    val colors = LocalAppColors.current
    if (installRequired) {
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        Pill(
            colors.surface,
            colors.muted,
            "Für ESP-Verbindung: App installieren",
            colors.ink,
            FontWeight.Bold,
            modifier
                .alpha(if (pressed) 0.7f else 1f)
                .clip(CircleShape)
                .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        )
        return
    }
    when (connection) {
        Connection.Connected -> Pill(colors.connectedPill, Brand.green, "Mit Timer verbunden", colors.ink, FontWeight.SemiBold, modifier)
        Connection.Connecting -> Pill(colors.surface, colors.muted, "Verbinde …", colors.ink, FontWeight.SemiBold, modifier)
        Connection.Disconnected -> {
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            Pill(
                colors.disconnectedPill,
                Brand.red,
                "Nicht verbunden – ESP verbinden",
                Brand.red,
                FontWeight.Bold,
                modifier
                    .alpha(if (pressed) 0.7f else 1f)
                    .clip(CircleShape)
                    .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
            )
        }
    }
}

@Composable
private fun Pill(bg: Color, dot: Color, text: String, textColor: Color, weight: FontWeight, modifier: Modifier) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .padding(vertical = 8.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
        BasicText(text, style = TextStyle(fontSize = 14.sp, fontWeight = weight, color = textColor), maxLines = 1)
    }
}
