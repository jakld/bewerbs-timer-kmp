package com.jakld.bewerbstimer.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.jakld.bewerbstimer.ui.theme.Brand
import com.jakld.bewerbstimer.ui.theme.LocalAppColors
import com.jakld.bewerbstimer.util.formatElapsed

/**
 * The big M:SS.cc readout. While [running] it repaints every frame from
 * [elapsedUsAt] (the COSMETIC, phone-local tick — UI feedback only); once
 * stopped it shows the authoritative ESP result. [fontSize] is the preferred
 * size; it shrinks to fit the available space.
 */
@Composable
fun TimerDisplay(
    running: Boolean,
    nowMs: () -> Long,
    elapsedUsAt: (Long) -> Long,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    var frameNowMs by remember { mutableLongStateOf(nowMs()) }
    LaunchedEffect(running) {
        frameNowMs = nowMs()
        while (running) {
            withFrameMillis { frameNowMs = nowMs() }
        }
    }
    val text = formatElapsed(elapsedUsAt(frameNowMs))

    val colors = LocalAppColors.current
    val baseStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.ExtraBold,
        fontFeatureSettings = "tnum",
        letterSpacing = 1.sp,
        textAlign = TextAlign.Center,
        color = if (running) Brand.red else colors.ink,
    )
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // Measure with every digit as "0" so the fitted size only changes when
        // the layout of the string does (e.g. a second minute digit), not per frame.
        val template = text.map { if (it.isDigit()) '0' else it }.joinToString("")
        val measured = measurer.measure(template, baseStyle.copy(fontSize = fontSize), maxLines = 1, softWrap = false).size
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val scale = minOf(
            1f,
            if (measured.width > 0) maxW / measured.width else 1f,
            if (measured.height > 0 && constraints.hasBoundedHeight) maxH / measured.height else 1f,
        )
        val fitted = with(density) { (fontSize.toPx() * scale * 0.98f).toSp() }
        BasicText(text, style = baseStyle.copy(fontSize = fitted), maxLines = 1, softWrap = false)
    }
}
