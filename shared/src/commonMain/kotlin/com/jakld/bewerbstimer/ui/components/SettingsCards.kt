package com.jakld.bewerbstimer.ui.components

import androidx.compose.foundation.background
import com.jakld.bewerbstimer.util.lipoPercent
import com.jakld.bewerbstimer.util.LOW_BATTERY_PERCENT
import com.jakld.bewerbstimer.timer.Connection
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jakld.bewerbstimer.settings.ThemeMode
import com.jakld.bewerbstimer.timer.PrerollSync
import com.jakld.bewerbstimer.ui.theme.Brand
import com.jakld.bewerbstimer.ui.theme.LocalAppColors

@Composable
internal fun SettingsCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = LocalAppColors.current
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surface)
            .padding(vertical = 14.dp, horizontal = 18.dp),
    ) { content() }
}

@Composable
internal fun CardTitle(text: String) {
    BasicText(text, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.ink))
}

/** Entry to the run history: "Verlauf  N Läufe  ›". */
@Composable
fun HistoryCard(count: Int, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    SettingsCard(Modifier.clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                CardTitle("Verlauf")
                BasicText(
                    if (count == 1) "1 Lauf" else "$count Läufe",
                    modifier = Modifier.padding(top = 2.dp),
                    style = TextStyle(fontSize = 13.sp, color = colors.muted),
                )
            }
            BasicText("›", style = TextStyle(fontSize = 28.sp, color = colors.muted))
        }
    }
}

/** "Startsignal" switch; the setting only counts once the ESP has confirmed it. */
@Composable
fun StartSignalToggle(value: Boolean, onChange: (Boolean) -> Unit, sync: PrerollSync) {
    val colors = LocalAppColors.current
    val subtitle = when {
        sync == PrerollSync.Pending -> "Synchronisiere …"
        sync == PrerollSync.Failed -> "Nicht synchronisiert – Verbindung prüfen"
        value -> "Ton abspielen, dann starten"
        else -> "Sofort starten"
    }
    SettingsCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                CardTitle("Startsignal")
                BasicText(
                    subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = if (sync == PrerollSync.Failed) {
                        TextStyle(fontSize = 13.sp, color = Brand.red, fontWeight = FontWeight.SemiBold)
                    } else {
                        TextStyle(fontSize = 13.sp, color = colors.muted)
                    },
                )
            }
            Switch(
                checked = value,
                onCheckedChange = onChange,
                enabled = sync != PrerollSync.Pending,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = Brand.red,
                    checkedThumbColor = Brand.white,
                    checkedBorderColor = Color.Transparent,
                    uncheckedTrackColor = colors.border,
                    uncheckedThumbColor = Brand.white,
                    uncheckedBorderColor = Color.Transparent,
                    disabledCheckedTrackColor = Brand.red.copy(alpha = 0.5f),
                    disabledCheckedThumbColor = Brand.white,
                    disabledUncheckedTrackColor = colors.border.copy(alpha = 0.5f),
                    disabledUncheckedThumbColor = Brand.white,
                    disabledUncheckedBorderColor = Color.Transparent,
                ),
            )
        }
    }
}

/** The timer's battery (polled every 30 s while connected). */
@Composable
fun BatteryCard(connection: Connection, batteryMv: Int?) {
    val colors = LocalAppColors.current
    val percent = batteryMv?.let(::lipoPercent)
    val low = percent != null && percent <= LOW_BATTERY_PERCENT
    val subtitle = when {
        connection != Connection.Connected -> "Nicht verbunden"
        batteryMv == null -> "Wird abgefragt …"
        else -> "$percent % · ${formatVolts(batteryMv)}"
    }
    SettingsCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                CardTitle("Akku Timer")
                BasicText(
                    if (low) "$subtitle – bald laden" else subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = if (low) {
                        TextStyle(fontSize = 13.sp, color = Brand.red, fontWeight = FontWeight.SemiBold)
                    } else {
                        TextStyle(fontSize = 13.sp, color = colors.muted)
                    },
                )
            }
            BatteryIcon(percent, low)
        }
    }
}

/** Battery outline with a fill proportional to [percent] (empty when unknown). */
@Composable
private fun BatteryIcon(percent: Int?, low: Boolean) {
    val colors = LocalAppColors.current
    val fill = if (low) Brand.red else Brand.green
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(width = 40.dp, height = 20.dp)
                .border(2.dp, colors.ink.copy(alpha = if (percent == null) 0.35f else 1f), RoundedCornerShape(5.dp))
                .padding(3.dp),
        ) {
            if (percent != null && percent > 0) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(percent / 100f)
                        .clip(RoundedCornerShape(2.dp))
                        .background(fill),
                )
            }
        }
        Box(
            Modifier
                .size(width = 3.dp, height = 8.dp)
                .clip(RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp))
                .background(colors.ink.copy(alpha = if (percent == null) 0.35f else 1f)),
        )
    }
}

private fun formatVolts(mv: Int): String {
    val centi = (mv + 5) / 10 // round to 0.01 V
    return "${centi / 100},${(centi % 100).toString().padStart(2, '0')} V"
}

/** Appearance: follow the system, or force light / dark. */
@Composable
fun ThemeSelector(mode: ThemeMode, onChange: (ThemeMode) -> Unit) {
    val colors = LocalAppColors.current
    SettingsCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CardTitle("Design")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.border.copy(alpha = if (colors.dark) 0.6f else 1f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                listOf(ThemeMode.System to "System", ThemeMode.Light to "Hell", ThemeMode.Dark to "Dunkel").forEach { (m, label) ->
                    val selected = m == mode
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Brand.red else Color.Transparent)
                            .clickable(role = Role.Tab) { onChange(m) }
                            .semantics { this.selected = selected }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            label,
                            style = TextStyle(
                                fontSize = 15.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (selected) Brand.white else colors.ink,
                            ),
                        )
                    }
                }
            }
        }
    }
}
