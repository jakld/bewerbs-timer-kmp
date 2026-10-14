package com.jakld.bewerbstimer.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** iOS-style "swipe right from the left edge" to go back (iOS has no system back). */
fun Modifier.edgeSwipeBack(onBack: () -> Unit): Modifier = pointerInput(onBack) {
    val edge = 24.dp.toPx()
    val threshold = 80.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.position.x > edge) return@awaitEachGesture
        var dx = 0f
        horizontalDrag(down.id) { change -> dx += change.position.x - change.previousPosition.x }
        if (dx > threshold) onBack()
    }
}
