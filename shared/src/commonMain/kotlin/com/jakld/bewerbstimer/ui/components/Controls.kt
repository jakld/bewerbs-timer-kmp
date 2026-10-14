package com.jakld.bewerbstimer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jakld.bewerbstimer.ui.theme.Brand
import com.jakld.bewerbstimer.ui.theme.LocalAppColors

enum class TimerPhase { Idle, Running, Stopped }

/**
 * A single button that cycles through the timer lifecycle:
 *   idle → Start, running → Stopp, stopped → Reset (which returns to idle).
 * While the start signal plays it reads "Abbrechen" and aborts it.
 */
@Composable
fun Controls(
    phase: TimerPhase,
    /** Start signal is playing; the timer has not started yet. */
    arming: Boolean,
    /** Small variant (used in landscape to free up the timer). */
    compact: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onReset: () -> Unit,
    /** Aborts the start signal (the button stays active while it plays). */
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val onClick = when {
        arming -> onCancel
        phase == TimerPhase.Running -> onStop
        phase == TimerPhase.Stopped -> onReset
        else -> onStart
    }
    val (bg, fg) = when {
        arming -> colors.ink to colors.onInk
        phase == TimerPhase.Idle -> Brand.red to Brand.white
        phase == TimerPhase.Running -> colors.ink to colors.onInk
        else -> colors.bg to colors.ink
    }
    val label = when (phase) {
        TimerPhase.Idle -> "Start"
        TimerPhase.Running -> "Stopp"
        TimerPhase.Stopped -> "Reset"
    }
    val shape = RoundedCornerShape(if (compact) 16.dp else 24.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Box(
        modifier = modifier
            .then(
                if (compact) Modifier.widthIn(min = 200.dp).height(52.dp)
                else Modifier.fillMaxWidth().heightIn(min = 96.dp),
            )
            // graphicsLayer rather than alpha(): alpha() clips to the bounds and would cut the shadow off square.
            .graphicsLayer { alpha = if (pressed) 0.85f else 1f }
            // A soft drop shadow reads on white; on black it would just be noise.
            .then(if (colors.dark) Modifier else Modifier.shadow(6.dp, shape, ambientColor = Color.Black, spotColor = Color.Black))
            .clip(shape)
            .background(bg)
            .then(if (phase == TimerPhase.Stopped && !arming) Modifier.border(2.dp, colors.ink, shape) else Modifier)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 36.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        val textStyle = TextStyle(
            color = fg,
            fontSize = if (compact) 20.sp else 30.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp,
        )
        if (arming) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(color = fg, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
                BasicText("Abbrechen", style = textStyle)
            }
        } else {
            BasicText(label, style = textStyle)
        }
    }
}
