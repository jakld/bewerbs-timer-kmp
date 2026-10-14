package com.jakld.bewerbstimer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jakld.bewerbstimer.AppGraph
import com.jakld.bewerbstimer.history.DateFilter
import com.jakld.bewerbstimer.history.HistoryEntry
import com.jakld.bewerbstimer.history.filterBy
import com.jakld.bewerbstimer.history.groupByDay
import com.jakld.bewerbstimer.resources.Res
import com.jakld.bewerbstimer.resources.ic_delete
import com.jakld.bewerbstimer.timer.RunSource
import com.jakld.bewerbstimer.ui.components.BackButton
import com.jakld.bewerbstimer.ui.components.ConfirmDialog
import com.jakld.bewerbstimer.ui.components.HeaderBar
import com.jakld.bewerbstimer.ui.theme.Brand
import com.jakld.bewerbstimer.ui.theme.LocalAppColors
import com.jakld.bewerbstimer.util.formatElapsed
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun HistoryScreen(graph: AppGraph, onBack: () -> Unit) {
    val colors = LocalAppColors.current
    val entries by graph.history.entries.collectAsState()
    var filter by remember { mutableStateOf<DateFilter>(DateFilter.All) }
    var pickingRange by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val zone = remember { TimeZone.currentSystemDefault() }
    val today = Clock.System.todayIn(zone)
    val shown = entries.filterBy(filter, today, zone)

    Box(Modifier.fillMaxSize().background(colors.bg).edgeSwipeBack(onBack)) {
        Column(Modifier.fillMaxSize()) {
            HeaderBar(horizontalPadding = 12.dp, bottomPadding = 8.dp) {
                // Equal-width sides keep the title centred although "Alle löschen" is wider than "Zurück".
                Box(Modifier.weight(1f)) { BackButton(onBack) }
                BasicText("Verlauf", style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.ink))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (entries.isNotEmpty()) {
                        BasicText(
                            "Alle löschen",
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) { confirmClear = true }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Brand.red),
                        )
                    }
                }
            }

            FilterChips(filter, today, onSelect = { filter = it }, onPickRange = { pickingRange = true })

            val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom).asPaddingValues()
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(sides).padding(24.dp), contentAlignment = Alignment.Center) {
                    BasicText(
                        if (entries.isEmpty()) "Noch keine Läufe" else "Keine Läufe im gewählten Zeitraum",
                        style = TextStyle(fontSize = 16.sp, color = colors.muted),
                    )
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 4.dp, bottom = sides.calculateBottomPadding() + 24.dp),
                ) {
                    item(key = "summary") { Summary(shown) }
                    shown.groupByDay(zone).forEach { (day, dayEntries) ->
                        item(key = "day-$day") { DayHeader(day, today) }
                        items(dayEntries, key = { it.id }) { entry ->
                            EntryRow(entry, zone) {
                                graph.history.delete(entry.id)
                                scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    val result = snackbar.showSnackbar("Lauf gelöscht", actionLabel = "Rückgängig", duration = SnackbarDuration.Short)
                                    if (result == SnackbarResult.ActionPerformed) graph.history.restore(entry)
                                }
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(12.dp),
        ) { data ->
            // Inverted like the theme (white on black / black on white) with the red brand action.
            Snackbar(data, containerColor = colors.ink, contentColor = colors.bg, actionColor = Brand.red)
        }

        if (confirmClear) {
            val n = entries.size
            ConfirmDialog(
                title = "Gesamten Verlauf löschen?",
                message = if (n == 1) "1 Lauf wird gelöscht." else "$n Läufe werden gelöscht.",
                confirmLabel = "Löschen",
                onConfirm = {
                    graph.history.clearAll()
                    confirmClear = false
                },
                onDismiss = { confirmClear = false },
            )
        }
    }

    if (pickingRange) {
        RangePickerDialog(
            onDismiss = { pickingRange = false },
            onConfirm = { start, end ->
                filter = DateFilter.Range(start, end)
                pickingRange = false
            },
        )
    }
}

@Composable
private fun FilterChips(filter: DateFilter, today: LocalDate, onSelect: (DateFilter) -> Unit, onPickRange: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(DateFilter.Today to "Heute", DateFilter.Last7 to "7 Tage", DateFilter.Last30 to "30 Tage", DateFilter.All to "Alle")
            .forEach { (f, label) -> Chip(label, selected = filter == f) { onSelect(f) } }
        val range = filter as? DateFilter.Range
        Chip(
            if (range == null) "Zeitraum…" else rangeLabel(range, today),
            selected = range != null,
            onClick = onPickRange,
        )
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    BasicText(
        label,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Brand.red else colors.surface)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        style = TextStyle(
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (selected) Brand.white else colors.ink,
        ),
    )
}

@Composable
private fun Summary(shown: List<HistoryEntry>) {
    val colors = LocalAppColors.current
    val best = shown.minOf { it.resultUs }
    val count = if (shown.size == 1) "1 Lauf" else "${shown.size} Läufe"
    BasicText(
        "$count · Bestzeit ${formatElapsed(best)}",
        modifier = Modifier.padding(bottom = 4.dp),
        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.muted),
    )
}

@Composable
private fun DayHeader(day: LocalDate, today: LocalDate) {
    BasicText(
        dayLabel(day, today),
        modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
        style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = LocalAppColors.current.ink),
    )
}

@Composable
private fun EntryRow(entry: HistoryEntry, zone: TimeZone, onDelete: () -> Unit) {
    val colors = LocalAppColors.current
    val time = Instant.fromEpochMilliseconds(entry.finishedAtMs).toLocalDateTime(zone)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            formatElapsed(entry.resultUs),
            modifier = Modifier.weight(1f),
            style = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum",
                fontSize = 24.sp,
                color = colors.ink,
            ),
        )
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(horizontal = 10.dp)) {
            BasicText("${pad(time.hour)}:${pad(time.minute)}", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.ink))
            BasicText(
                if (entry.source == RunSource.Esp) "ESP" else "Lokal",
                style = TextStyle(fontSize = 12.sp, color = colors.muted),
            )
        }
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onDelete)
                .semantics { contentDescription = "Lauf löschen" },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(Res.drawable.ic_delete),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colors.muted),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangePickerDialog(onDismiss: () -> Unit, onConfirm: (LocalDate, LocalDate) -> Unit) {
    val state = rememberDateRangePickerState()
    // The picker works in UTC-midnight millis.
    fun Long.toDate() = Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZone.UTC).date
    val start = state.selectedStartDateMillis?.toDate()
    val end = state.selectedEndDateMillis?.toDate()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { start?.let { onConfirm(it, end ?: it) } }, enabled = start != null) { Text("Übernehmen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    ) {
        DateRangePicker(
            state = state,
            title = { Text("Zeitraum wählen", Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)) },
            headline = {
                Text(
                    "${start?.let(::shortDate) ?: "Von"} – ${end?.let(::shortDate) ?: "Bis"}",
                    Modifier.padding(start = 24.dp, end = 12.dp, bottom = 12.dp),
                    fontSize = 22.sp,
                )
            },
            showModeToggle = false,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun pad(n: Int) = n.toString().padStart(2, '0')

private fun shortDate(d: LocalDate) = "${pad(d.day)}.${pad(d.month.ordinal + 1)}."

private val weekdays = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

internal fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Heute"
    today.minus(DatePeriod(days = 1)) -> "Gestern"
    else -> "${weekdays[day.dayOfWeek.ordinal]}, ${shortDate(day)}${day.year}"
}

private fun rangeLabel(range: DateFilter.Range, today: LocalDate): String {
    val (a, b) = minOf(range.start, range.end) to maxOf(range.start, range.end)
    val sameYear = a.year == today.year && b.year == today.year
    fun fmt(d: LocalDate) = if (sameYear) shortDate(d) else "${shortDate(d)}${d.year}"
    return if (a == b) fmt(a) else "${fmt(a)}–${fmt(b)}"
}
