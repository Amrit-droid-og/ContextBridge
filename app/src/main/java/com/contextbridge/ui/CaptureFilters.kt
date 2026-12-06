package com.contextbridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.contextbridge.model.Transcript
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

/** A capture-date range: [from] inclusive, [to] exclusive, epoch millis. Null ends are open. */
data class DateRange(val label: String, val from: Long?, val to: Long?) {
    fun contains(t: Transcript) = (from == null || t.capturedAt >= from) && (to == null || t.capturedAt < to)

    companion object {
        val ANY = DateRange("Any time", null, null)
        private const val DAY = 24L * 60 * 60 * 1000

        private fun startOfToday(): Long = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        /** Filters shown on the home screen. */
        fun presets(): List<DateRange> {
            val today = startOfToday()
            return listOf(
                ANY,
                DateRange("Today", today, null),
                DateRange("Yesterday", today - DAY, today),
                DateRange("Last 7 days", today - 6 * DAY, null),
                DateRange("Last 30 days", today - 29 * DAY, null),
            )
        }

        /** Choices for "Delete by date". */
        fun olderThan(): List<DateRange> {
            val today = startOfToday()
            return listOf(
                DateRange("Older than 7 days", null, today - 6 * DAY),
                DateRange("Older than 30 days", null, today - 29 * DAY),
                DateRange("Older than 90 days", null, today - 89 * DAY),
            )
        }

        /** A picked range (the picker gives UTC midnights) turned into local whole days. */
        fun picked(startUtc: Long, endUtc: Long?): DateRange {
            fun localMidnight(utc: Long): Long {
                val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
                return Calendar.getInstance().apply {
                    clear(); set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH))
                }.timeInMillis
            }
            val from = localMidnight(startUtc)
            val to = localMidnight(endUtc ?: startUtc) + DAY
            val f = DateFormat.getDateInstance(DateFormat.MEDIUM)
            val label = if (endUtc == null || endUtc == startUtc) f.format(Date(from)) else "${f.format(Date(from))} – ${f.format(Date(to - 1))}"
            return DateRange(label, from, to)
        }
    }
}

/** Calendar to pick one day or a range of days. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangeDialog(onDismiss: () -> Unit, onPicked: (DateRange) -> Unit) {
    val state = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = state.selectedStartDateMillis != null, onClick = {
                state.selectedStartDateMillis?.let { onPicked(DateRange.picked(it, state.selectedEndDateMillis)) }
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(state = state, modifier = Modifier.height(500.dp),
            title = { Text("Pick a day or a range", Modifier.padding(start = 24.dp, top = 16.dp)) })
    }
}

/** "Delete by date": pick an age or a range, see how many captures match, confirm. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeleteByDateDialog(all: List<Transcript>, onDismiss: () -> Unit, onDelete: (List<Long>) -> Unit) {
    var range by remember { mutableStateOf<DateRange?>(null) }
    var picking by remember { mutableStateOf(false) }
    val matches = range?.let { r -> all.filter(r::contains) }.orEmpty()

    if (picking) {
        DateRangeDialog(onDismiss = { picking = false }) { range = it; picking = false }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete by date") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateRange.olderThan().forEach { r ->
                        FilterChip(selected = range?.label == r.label, onClick = { range = r }, label = { Text(r.label) })
                    }
                    FilterChip(selected = range != null && range!!.from != null, onClick = { picking = true },
                        label = { Text(if (range?.from != null) range!!.label else "Pick dates…") })
                }
                Text(
                    when {
                        range == null -> "Choose which captures to delete."
                        matches.isEmpty() -> "No captures in this range."
                        else -> "${matches.size} capture${if (matches.size == 1) "" else "s"} will be deleted. This can't be undone."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = matches.isNotEmpty(), onClick = { onDelete(matches.map { it.id }) }) {
                Text(if (matches.isEmpty()) "Delete" else "Delete ${matches.size}", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
