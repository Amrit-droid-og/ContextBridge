package com.contextbridge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.contextbridge.capture.CaptureService
import com.contextbridge.capture.CaptureState
import com.contextbridge.handoff.AppHandoff
import com.contextbridge.model.KnownApps
import com.contextbridge.model.Transcript
import com.contextbridge.model.TranscriptStore
import com.contextbridge.pro.Pro
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(nav: Nav) {
    val ctx = LocalContext.current
    val status by CaptureState.status.collectAsState()
    val captures by TranscriptStore.all.collectAsState()
    val tick by UiSignals.resumeTick.collectAsState()
    val enabled = remember(tick, status.serviceConnected) { status.serviceConnected || isServiceEnabled(ctx) }
    val proUnlocked by Pro.unlocked.collectAsState()

    // Filters: keyword (title and message text), app (chatbot) and capture date.
    var query by rememberSaveable { mutableStateOf("") }
    var appFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var dateFilter by remember { mutableStateOf(DateRange.ANY) }
    var pickingDates by remember { mutableStateOf(false) }
    val apps = remember(captures) { captures.map { it.sourcePackage }.distinct() }
    val shown = captures.filter { (appFilter == null || it.sourcePackage == appFilter) && dateFilter.contains(it) && it.matches(query) }
    val filtering = query.isNotBlank() || appFilter != null || dateFilter != DateRange.ANY

    // Selection: long-press a capture, then tap others or slide a finger over them (like a photo gallery).
    var selected by remember { mutableStateOf(setOf<Long>()) }
    val selecting = selected.isNotEmpty()
    var confirmDelete by remember { mutableStateOf<List<Long>?>(null) }
    var deleteByDate by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(captures) { selected = selected intersect captures.map { it.id }.toSet() }
    BackHandler(enabled = selecting) { selected = emptySet() }

    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val drag = remember { DragSelect() }
    val shownNow by rememberUpdatedState(shown)
    var viewportHeight by remember { mutableFloatStateOf(0f) }
    val edge = with(LocalDensity.current) { 72.dp.toPx() }

    /** Capture under the finger at [y] (relative to the list), or null. */
    fun idAt(y: Float): Long? {
        val info = listState.layoutInfo
        val inContent = y + info.viewportStartOffset
        return info.visibleItemsInfo.firstOrNull { inContent >= it.offset && inContent < it.offset + it.size }?.key as? Long
    }

    /** Selection = what was selected before the drag + everything between the first capture and the one under the finger. */
    fun dragTo(y: Float) {
        val id = idAt(y) ?: return
        val list = shownNow.map { it.id }
        val a = list.indexOf(drag.anchor)
        val b = list.indexOf(id)
        if (a < 0 || b < 0) return
        selected = drag.base + list.subList(minOf(a, b), maxOf(a, b) + 1)
    }

    // While sliding near the top or bottom edge, scroll so the selection can keep growing.
    LaunchedEffect(drag.active) {
        while (drag.active) {
            val speed = when {
                drag.y < edge -> -(edge - drag.y) / 3
                drag.y > viewportHeight - edge -> (drag.y - (viewportHeight - edge)) / 3
                else -> 0f
            }
            if (speed != 0f) { listState.scrollBy(speed); dragTo(drag.y) }
            delay(16)
        }
    }

    Screen(
        title = if (selecting) "${selected.size} selected" else "ContextBridge",
        onBack = if (selecting) ({ selected = emptySet() }) else null,
        actions = {
            if (selecting) {
                val allShown = shown.map { it.id }.toSet()
                TextButton(onClick = { selected = if (selected.containsAll(allShown)) emptySet() else selected + allShown }) {
                    Text(if (selected.containsAll(allShown)) "None" else "All")
                }
                IconButton(onClick = { confirmDelete = selected.toList() }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete selected")
                }
            } else {
                if (Pro.available && captures.isNotEmpty()) IconButton(onClick = {
                    if (!proUnlocked) nav.go("pro")
                    else if (!AppHandoff.exportAll(ctx, captures)) toast(ctx, "No app to share with")
                }) { Icon(Icons.Filled.Share, contentDescription = "Export all captures") }
                IconButton(onClick = { nav.go("settings") }) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
                if (captures.isNotEmpty()) {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Select captures") }, onClick = {
                            menu = false; shown.firstOrNull()?.let { selected = setOf(it.id) }
                        })
                        DropdownMenuItem(text = { Text("Delete by date…") }, onClick = { menu = false; deleteByDate = true })
                    }
                }
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad)
                .onSizeChanged { viewportHeight = it.height.toFloat() }
                // Long-press a capture to select it; keep the finger down and slide to select more.
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { o ->
                            idAt(o.y)?.let { id ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                selected = selected + id
                                drag.anchor = id; drag.base = selected; drag.y = o.y; drag.active = true
                            }
                        },
                        onDrag = { change, _ -> if (drag.active) { change.consume(); drag.y = change.position.y; dragTo(drag.y) } },
                        onDragEnd = { drag.active = false },
                        onDragCancel = { drag.active = false },
                    )
                },
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "status") {
                if (!enabled || !status.serviceConnected) {
                    SectionCard("Finish setup", MaterialTheme.colorScheme.primaryContainer) {
                        Text("Turn on ContextBridge in Accessibility to start capturing chats.")
                        Button(onClick = { nav.go("guide") }) { Text("Open setup guide") }
                    }
                } else {
                    SectionCard("Ready to capture", MaterialTheme.colorScheme.primaryContainer) {
                        Text("Show the floating button, open a chat in Claude, ChatGPT, DeepSeek or another AI app, then tap " +
                            "\"Capture chat\".")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (status.overlayVisible) {
                                OutlinedButton(onClick = { CaptureService.instance?.hideOverlay() }) { Text("Hide button") }
                            } else {
                                Button(onClick = { CaptureService.instance?.showOverlay() }) { Text("Show capture button") }
                            }
                        }
                        if (status.running) Text("Capturing... ${status.captured} blocks", style = MaterialTheme.typography.bodySmall)
                        else if (status.message != "Idle" && status.message != "Service connected") {
                            Text(status.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (Pro.available && !proUnlocked) item(key = "pro") { ProBanner { nav.go("pro") } }
            item(key = "header") {
                Text(
                    if (filtering) "Your captures (${shown.size} of ${captures.size})" else "Your captures",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (captures.isEmpty()) item(key = "empty") {
                Text("Nothing captured yet. Captures are stored only on this phone.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (captures.size >= 2) item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search words in captures") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("Clear") } },
                    )
                    if (apps.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = appFilter == null, onClick = { appFilter = null }, label = { Text("All apps") })
                        apps.forEach { pkg ->
                            FilterChip(selected = appFilter == pkg, onClick = { appFilter = if (appFilter == pkg) null else pkg },
                                label = { Text(KnownApps.label(ctx, pkg), maxLines = 1) })
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DateRange.presets().forEach { r ->
                            FilterChip(selected = dateFilter.label == r.label, onClick = { dateFilter = r }, label = { Text(r.label) })
                        }
                        val custom = dateFilter.label !in DateRange.presets().map { it.label }
                        FilterChip(selected = custom, onClick = { pickingDates = true },
                            label = { Text(if (custom) dateFilter.label else "Pick dates…", maxLines = 1) })
                    }
                    if (filtering) TextButton(onClick = { query = ""; appFilter = null; dateFilter = DateRange.ANY }) {
                        Text("Clear filters")
                    }
                }
            }
            if (captures.isNotEmpty() && shown.isEmpty()) item(key = "nomatch") {
                Text("No captures match.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(shown, key = { it.id }) { t ->
                CaptureCard(
                    t = t,
                    selecting = selecting,
                    checked = t.id in selected,
                    onClick = {
                        if (selecting) selected = if (t.id in selected) selected - t.id else selected + t.id
                        else nav.go("transcript/${t.id}")
                    },
                )
            }
            item(key = "privacy") {
                TextButton(onClick = { nav.go("privacy") }) { Text("Private by design: nothing leaves your phone unless you send it") }
            }
        }
    }

    if (pickingDates) DateRangeDialog(onDismiss = { pickingDates = false }) { dateFilter = it; pickingDates = false }
    if (deleteByDate) DeleteByDateDialog(captures, onDismiss = { deleteByDate = false }) { ids ->
        deleteByDate = false; confirmDelete = null
        TranscriptStore.deleteMany(ctx, ids)
        toast(ctx, "Deleted ${ids.size} capture${if (ids.size == 1) "" else "s"}")
    }
    confirmDelete?.let { ids ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${ids.size} capture${if (ids.size == 1) "" else "s"}?") },
            text = { Text("They are removed from this phone. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    TranscriptStore.deleteMany(ctx, ids)
                    selected = emptySet(); confirmDelete = null
                    toast(ctx, "Deleted ${ids.size} capture${if (ids.size == 1) "" else "s"}")
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

/** State of a slide-to-select gesture. */
private class DragSelect {
    var active by mutableStateOf(false)
    var anchor: Long = 0
    var base: Set<Long> = emptySet()
    var y = 0f
}

@Composable
private fun CaptureCard(t: Transcript, selecting: Boolean, checked: Boolean, onClick: () -> Unit) {
    val ctx = LocalContext.current
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = if (checked) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else CardDefaults.cardColors(),
        border = if (checked) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (selecting) {
                if (checked) Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp))
                else Box(Modifier.size(26.dp).padding(2.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t.title?.takeIf { it.isNotBlank() } ?: KnownApps.label(ctx, t.sourcePackage),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(t.messages.firstOrNull()?.text?.take(90)?.replace('\n', ' ').orEmpty(), maxLines = 2,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    (if (t.title.isNullOrBlank()) "" else KnownApps.label(ctx, t.sourcePackage) + " · ") +
                        "${t.messages.size} messages · ~${approxTokens(t.charCount)} · " +
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(t.capturedAt)) +
                        (if (t.handoff != null) " · handoff ready" else "") + (if (t.partial) " · partial" else ""),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
