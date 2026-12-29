package io.github.jgfyyvzss.soarlog.ui.flights

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jgfyyvzss.soarlog.R
import io.github.jgfyyvzss.soarlog.core.ClockTime
import io.github.jgfyyvzss.soarlog.core.Durations
import io.github.jgfyyvzss.soarlog.core.FilterField
import io.github.jgfyyvzss.soarlog.core.FlightFilter
import io.github.jgfyyvzss.soarlog.core.ReleaseHeight
import io.github.jgfyyvzss.soarlog.core.Role
import io.github.jgfyyvzss.soarlog.core.WitnessChoice
import io.github.jgfyyvzss.soarlog.core.reversedRanges
import io.github.jgfyyvzss.soarlog.core.without
import io.github.jgfyyvzss.soarlog.data.Settings
import io.github.jgfyyvzss.soarlog.ui.ColonTransformation
import io.github.jgfyyvzss.soarlog.ui.PickerOption
import io.github.jgfyyvzss.soarlog.ui.appContainer
import io.github.jgfyyvzss.soarlog.ui.gliders.pickerLabel
import io.github.jgfyyvzss.soarlog.ui.label
import io.github.jgfyyvzss.soarlog.ui.launchTypeName
import io.github.jgfyyvzss.soarlog.ui.shortText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * What the filter rows offer and the chips name, from the live lists. Each list's ids are what the filter stores:
 * record ids, glider type keys ([FlightFilter.typeKey]) or pilot names, as pilot in command or P2.
 */
class FilterOptions(
    val gliders: List<PickerOption> = emptyList(),
    /** Registrations, which keep a glider chip short. */
    val gliderShort: Map<String, String> = emptyMap(),
    val gliderTypes: List<PickerOption> = emptyList(),
    val airfields: List<PickerOption> = emptyList(),
    val clubs: List<PickerOption> = emptyList(),
    val launchTypes: List<PickerOption> = emptyList(),
    val pilots: List<PickerOption> = emptyList(),
)

/** The filter options, kept up to date with the logbook. */
@Composable
fun rememberFilterOptions(): FilterOptions {
    val repo = appContainer().repository
    val gliders by remember { repo.observeGliders() }.collectAsStateWithLifecycle(emptyList())
    val airfields by remember { repo.observeAirfields() }.collectAsStateWithLifecycle(emptyList())
    val clubs by remember { repo.observeClubs() }.collectAsStateWithLifecycle(emptyList())
    val launchTypes by remember { repo.observeLaunchTypes() }.collectAsStateWithLifecycle(emptyList())
    val pilots by remember { repo.observePilotNames() }.collectAsStateWithLifecycle(emptyList())
    val launchTypeOptions = launchTypes.map { PickerOption(it.id, launchTypeName(it.id, it.name)) }
    return remember(gliders, airfields, clubs, launchTypeOptions, pilots) {
        FilterOptions(
            gliders = gliders.map { PickerOption(it.id, it.pickerLabel()) },
            gliderShort = gliders.associate { it.id to it.registration },
            // One entry per type, named by the first spelling seen.
            gliderTypes = gliders.filter { it.type.isNotBlank() }.groupBy { FlightFilter.typeKey(it.type) }
                .map { (key, members) -> PickerOption(key, members.first().type.trim()) }.sortedBy { it.label.lowercase() },
            airfields = airfields.map { PickerOption(it.id, it.name) },
            clubs = clubs.map { PickerOption(it.id, it.name) },
            launchTypes = launchTypeOptions,
            pilots = pilots.map { PickerOption(it.name, it.name) },
        )
    }
}

/** Active filters as removable chips, after a Filter chip that opens the filter sheet. Shared by Flights and Totals. */
@Composable
fun FilterBar(modifier: Modifier = Modifier) {
    val app = appContainer()
    val filter by app.filter.filter.collectAsStateWithLifecycle()
    val settings by app.settings.settings.collectAsStateWithLifecycle(Settings())
    val options = rememberFilterOptions()
    var open by rememberSaveable { mutableStateOf(false) }

    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AssistChip(
            onClick = { open = true },
            label = { Text(stringResource(R.string.filter_button)) },
            leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = null) },
        )
        filterChips(filter, options).forEach { (label, without) ->
            InputChip(
                selected = true,
                onClick = { app.filter.set(without) },
                label = { Text(label) },
                trailingIcon = { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.filter_chip_remove, label)) },
            )
        }
    }

    if (open) {
        FilterSheet(
            initial = filter,
            offered = { it.offered(settings.recordTimes, settings.recordLandingPlace, settings.witnessSignoff, settings.recordReleaseHeight) },
            options = options,
            onApply = { app.filter.set(it); open = false },
            onDismiss = { open = false },
        )
    }
}

/**
 * One chip per field in use, such as "Date: 1/9/26 – 30/9/26" or "Launch type: Aero, Winch": each chip's text and
 * the filter without that field. Also the PDF's filter summary.
 */
@Composable
fun filterChips(filter: FlightFilter, options: FilterOptions): List<Pair<String, FlightFilter>> =
    FilterField.usedBy(filter).map { field -> stringResource(R.string.filter_chip, fieldLabel(field), valueText(field, filter, options)) to filter.without(field) }

@Composable
private fun valueText(field: FilterField, f: FlightFilter, o: FilterOptions): String {
    fun names(options: List<PickerOption>, ids: Set<String>) = options.filter { it.id in ids }.joinToString(", ") { it.label }.ifEmpty { "?" }
    return when (field) {
        FilterField.DATE -> range(f.dateFrom?.shortText(), f.dateTo?.shortText())
        FilterField.GLIDER -> f.gliderIds.mapNotNull { o.gliderShort[it] }.sorted().joinToString(", ").ifEmpty { "?" }
        FilterField.GLIDER_TYPE -> names(o.gliderTypes, f.gliderTypes)
        FilterField.AIRFIELD -> names(o.airfields, f.airfieldIds)
        FilterField.CLUB -> names(o.clubs, f.clubIds)
        FilterField.LAUNCH_TYPE -> names(o.launchTypes, f.launchTypeIds)
        FilterField.ROLE -> Role.entries.filter { it in f.roles }.map { it.label() }.joinToString(", ")
        FilterField.PILOT -> f.pilotNames.sorted().joinToString(", ")
        FilterField.DURATION -> range(f.durationMin?.let(Durations::formatHm), f.durationMax?.let(Durations::formatHm))
        FilterField.RELEASE_HEIGHT -> range(f.releaseMin?.toString(), f.releaseMax?.toString())
        FilterField.LAUNCH_TIME -> range(f.launchFrom?.toString(), f.launchTo?.toString())
        FilterField.LANDING_TIME -> range(f.landingFrom?.toString(), f.landingTo?.toString())
        FilterField.LANDING_AIRFIELD -> names(o.airfields, f.landingAirfieldIds)
        FilterField.LANDING_PLACE -> stringResource(R.string.filter_chip_contains, f.landingPlaceText ?: "")
        FilterField.NOTES -> stringResource(R.string.filter_chip_contains, f.notesText ?: "")
        FilterField.WITNESS -> witnessChoiceLabel(f.witness)
    }
}

@Composable
private fun range(from: String?, to: String?): String = when {
    from != null && to != null -> stringResource(R.string.filter_chip_range, from, to)
    from != null -> stringResource(R.string.filter_chip_from, from)
    else -> stringResource(R.string.filter_chip_to, to ?: "")
}

@Composable
private fun fieldLabel(field: FilterField): String = stringResource(
    when (field) {
        FilterField.DATE -> R.string.common_date
        FilterField.GLIDER -> R.string.flight_glider
        FilterField.GLIDER_TYPE -> R.string.filter_field_glider_type
        FilterField.AIRFIELD -> R.string.flight_airfield
        FilterField.CLUB -> R.string.flight_club
        FilterField.LAUNCH_TYPE -> R.string.flight_launch_type
        FilterField.ROLE -> R.string.totals_role
        FilterField.PILOT -> R.string.filter_field_pilot
        FilterField.DURATION -> R.string.flight_duration
        FilterField.RELEASE_HEIGHT -> R.string.flight_release_height
        FilterField.LAUNCH_TIME -> R.string.filter_field_launch_time
        FilterField.LANDING_TIME -> R.string.filter_field_landing_time
        FilterField.LANDING_AIRFIELD -> R.string.flight_landing_airfield
        FilterField.LANDING_PLACE -> R.string.flight_landing_place
        FilterField.NOTES -> R.string.flight_notes
        FilterField.WITNESS -> R.string.witness_filter
    },
)

/** The typed entries, kept as text until Apply so a half-typed time is not lost; keyed by field and end. */
private enum class Entry { DUR_MIN, DUR_MAX, REL_MIN, REL_MAX, LAUNCH_FROM, LAUNCH_TO, LANDING_FROM, LANDING_TO, LANDING_PLACE, NOTES }

/**
 * The filter sheet: one row per field in use, or one empty row; Add filter adds another. Rows combine with AND, the
 * choices inside a row with OR, and each field appears at most once (spec: Flight filter).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    initial: FlightFilter,
    offered: (FilterField) -> Boolean,
    options: FilterOptions,
    onApply: (FlightFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    // A null row is one whose field has not been chosen yet.
    val rows = remember { mutableStateListOf<FilterField?>().apply { addAll(FilterField.usedBy(initial).ifEmpty { listOf(null) }) } }
    val entries = remember {
        mutableStateMapOf(
            Entry.DUR_MIN to (initial.durationMin?.let(Durations::formatHm) ?: ""),
            Entry.DUR_MAX to (initial.durationMax?.let(Durations::formatHm) ?: ""),
            Entry.REL_MIN to (initial.releaseMin?.toString() ?: ""),
            Entry.REL_MAX to (initial.releaseMax?.toString() ?: ""),
            Entry.LAUNCH_FROM to (initial.launchFrom?.toString() ?: ""),
            Entry.LAUNCH_TO to (initial.launchTo?.toString() ?: ""),
            Entry.LANDING_FROM to (initial.landingFrom?.toString() ?: ""),
            Entry.LANDING_TO to (initial.landingTo?.toString() ?: ""),
            Entry.LANDING_PLACE to (initial.landingPlaceText ?: ""),
            Entry.NOTES to (initial.notesText ?: ""),
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    var pickDate by remember { mutableStateOf<String?>(null) } // "from" or "to"
    val available = FilterField.entries.filter { offered(it) && it !in rows }

    val badTime = stringResource(R.string.filter_bad_time)
    val badDuration = stringResource(R.string.filter_bad_duration)
    val badReleaseHeight = stringResource(R.string.filter_bad_release_height)
    val reversed = FilterField.entries.associateWith { stringResource(R.string.filter_range_reversed, fieldLabel(it)) }

    fun remove(index: Int) {
        rows.removeAt(index)?.let { field ->
            draft = draft.without(field)
            entriesOf(field).forEach { entries[it] = "" }
        }
        if (rows.isEmpty()) rows += null
        error = null
    }

    /** The filter from the rows, or null with [error] set when an entry cannot be read. */
    fun build(): FlightFilter? {
        var f = draft
        // Only fields with a row count; anything else is cleared.
        FilterField.entries.filter { it !in rows }.forEach { f = f.without(it) }
        fun time(e: Entry): Any? = entries[e].orEmpty().let { if (it.isBlank()) null else ClockTime.parseFormEntry(it) ?: Unreadable }
        fun duration(e: Entry): Any? = entries[e].orEmpty().let { if (it.isBlank()) null else Durations.parseFormEntry(it) ?: Unreadable }
        fun height(e: Entry): Any? = entries[e].orEmpty().let { if (it.isBlank()) null else ReleaseHeight.parse(it) ?: Unreadable }
        fun text(e: Entry): String? = entries[e]?.trim()?.takeIf { it.isNotEmpty() }
        if (FilterField.DURATION in rows) {
            val min = duration(Entry.DUR_MIN)
            val max = duration(Entry.DUR_MAX)
            if (min == Unreadable || max == Unreadable) { error = badDuration; return null }
            f = f.copy(durationMin = min as Int?, durationMax = max as Int?)
        }
        if (FilterField.RELEASE_HEIGHT in rows) {
            val min = height(Entry.REL_MIN)
            val max = height(Entry.REL_MAX)
            if (min == Unreadable || max == Unreadable) { error = badReleaseHeight; return null }
            f = f.copy(releaseMin = min as Int?, releaseMax = max as Int?)
        }
        if (FilterField.LAUNCH_TIME in rows || FilterField.LANDING_TIME in rows) {
            val times = listOf(Entry.LAUNCH_FROM, Entry.LAUNCH_TO, Entry.LANDING_FROM, Entry.LANDING_TO).associateWith(::time)
            if (Unreadable in times.values) { error = badTime; return null }
            if (FilterField.LAUNCH_TIME in rows) f = f.copy(launchFrom = times[Entry.LAUNCH_FROM] as ClockTime?, launchTo = times[Entry.LAUNCH_TO] as ClockTime?)
            if (FilterField.LANDING_TIME in rows) f = f.copy(landingFrom = times[Entry.LANDING_FROM] as ClockTime?, landingTo = times[Entry.LANDING_TO] as ClockTime?)
        }
        if (FilterField.LANDING_PLACE in rows) f = f.copy(landingPlaceText = text(Entry.LANDING_PLACE))
        if (FilterField.NOTES in rows) f = f.copy(notesText = text(Entry.NOTES))
        f.reversedRanges().firstOrNull()?.let { error = reversed.getValue(it); return null }
        return f
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.filter_title), style = MaterialTheme.typography.titleMedium)
            rows.forEachIndexed { index, field ->
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (field == null) {
                            ChooseField(available) { chosen -> rows[index] = chosen; error = null }
                        } else {
                            Text(fieldLabel(field), style = MaterialTheme.typography.titleSmall)
                            RowInput(field, draft, { draft = it; error = null }, entries, { e, v -> entries[e] = v; error = null }, options) { pickDate = it }
                        }
                    }
                    IconButton(onClick = { remove(index) }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.filter_remove_row))
                    }
                }
                HorizontalDivider()
            }
            if (null !in rows && available.isNotEmpty()) {
                TextButton(onClick = { rows += null }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text(stringResource(R.string.filter_add))
                }
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onApply(FlightFilter()) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.filter_clear_all)) }
                Button(onClick = { build()?.let(onApply) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.filter_apply)) }
            }
        }
    }

    pickDate?.let { which ->
        val current = if (which == "from") draft.dateFrom else draft.dateTo
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (current ?: LocalDate.now()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = null },
            confirmButton = {
                TextButton(onClick = {
                    val d = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    draft = if (which == "from") draft.copy(dateFrom = d) else draft.copy(dateTo = d)
                    error = null
                    pickDate = null
                }) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    draft = if (which == "from") draft.copy(dateFrom = null) else draft.copy(dateTo = null)
                    pickDate = null
                }) { Text(stringResource(R.string.common_any)) }
            },
        ) { DatePicker(state) }
    }
}

private fun entriesOf(field: FilterField): List<Entry> = when (field) {
    FilterField.DURATION -> listOf(Entry.DUR_MIN, Entry.DUR_MAX)
    FilterField.RELEASE_HEIGHT -> listOf(Entry.REL_MIN, Entry.REL_MAX)
    FilterField.LAUNCH_TIME -> listOf(Entry.LAUNCH_FROM, Entry.LAUNCH_TO)
    FilterField.LANDING_TIME -> listOf(Entry.LANDING_FROM, Entry.LANDING_TO)
    FilterField.LANDING_PLACE -> listOf(Entry.LANDING_PLACE)
    FilterField.NOTES -> listOf(Entry.NOTES)
    else -> emptyList()
}

/** A row whose field is not chosen yet: a button that lists the fields not in use. */
@Composable
private fun ChooseField(available: List<FilterField>, onChoose: (FilterField) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, enabled = available.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.filter_choose_field))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            available.forEach { f ->
                DropdownMenuItem(text = { Text(fieldLabel(f)) }, onClick = { open = false; onChoose(f) })
            }
        }
    }
}

/** The input for one field: a list to tick, a From–To pair, chips, or a text to look for. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowInput(
    field: FilterField,
    draft: FlightFilter,
    onDraft: (FlightFilter) -> Unit,
    entries: Map<Entry, String>,
    onEntry: (Entry, String) -> Unit,
    options: FilterOptions,
    onPickDate: (String) -> Unit,
) {
    val numeric = KeyboardOptions(keyboardType = KeyboardType.Number)
    @Composable
    fun pair(
        from: Entry, to: Entry, fromLabel: Int, toLabel: Int, hintFrom: String, hintTo: String,
        // Times and durations show a colon as typed; a release height is a plain number of up to five digits.
        colon: Boolean = true, accepts: (String) -> Boolean = { true },
    ) {
        val shown = if (colon) ColonTransformation else VisualTransformation.None
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(entries[from].orEmpty(), { if (accepts(it)) onEntry(from, it) }, label = { Text(stringResource(fromLabel)) },
                placeholder = { Text(hintFrom) }, singleLine = true, keyboardOptions = numeric, visualTransformation = shown, modifier = Modifier.weight(1f))
            OutlinedTextField(entries[to].orEmpty(), { if (accepts(it)) onEntry(to, it) }, label = { Text(stringResource(toLabel)) },
                placeholder = { Text(hintTo) }, singleLine = true, keyboardOptions = numeric, visualTransformation = shown, modifier = Modifier.weight(1f))
        }
    }
    @Composable
    fun text(entry: Entry) {
        OutlinedTextField(entries[entry].orEmpty(), { onEntry(entry, it) }, label = { Text(stringResource(R.string.filter_contains)) },
            singleLine = true, modifier = Modifier.fillMaxWidth())
    }
    when (field) {
        FilterField.DATE -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateField(stringResource(R.string.filter_from), draft.dateFrom, Modifier.weight(1f)) { onPickDate("from") }
            DateField(stringResource(R.string.filter_to), draft.dateTo, Modifier.weight(1f)) { onPickDate("to") }
        }
        FilterField.GLIDER -> MultiPickerField(fieldLabel(field), draft.gliderIds, options.gliders) { onDraft(draft.copy(gliderIds = it)) }
        FilterField.GLIDER_TYPE -> MultiPickerField(fieldLabel(field), draft.gliderTypes, options.gliderTypes) { onDraft(draft.copy(gliderTypes = it)) }
        FilterField.AIRFIELD -> MultiPickerField(fieldLabel(field), draft.airfieldIds, options.airfields) { onDraft(draft.copy(airfieldIds = it)) }
        FilterField.CLUB -> MultiPickerField(fieldLabel(field), draft.clubIds, options.clubs) { onDraft(draft.copy(clubIds = it)) }
        FilterField.LAUNCH_TYPE -> MultiPickerField(fieldLabel(field), draft.launchTypeIds, options.launchTypes) { onDraft(draft.copy(launchTypeIds = it)) }
        FilterField.PILOT -> MultiPickerField(fieldLabel(field), draft.pilotNames, options.pilots) { onDraft(draft.copy(pilotNames = it)) }
        FilterField.LANDING_AIRFIELD -> MultiPickerField(fieldLabel(field), draft.landingAirfieldIds, options.airfields) { onDraft(draft.copy(landingAirfieldIds = it)) }
        FilterField.ROLE -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Any clears the choice; each role chip adds or removes that role.
            FilterChip(draft.roles.isEmpty(), { onDraft(draft.copy(roles = emptySet())) }, label = { Text(stringResource(R.string.common_any)) })
            Role.entries.forEach { r ->
                FilterChip(r in draft.roles, { onDraft(draft.copy(roles = if (r in draft.roles) draft.roles - r else draft.roles + r)) }, label = { Text(r.label()) })
            }
        }
        FilterField.WITNESS -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WitnessChoice.entries.forEach { w ->
                FilterChip(draft.witness == w, { onDraft(draft.copy(witness = w)) }, label = { Text(witnessChoiceLabel(w)) })
            }
        }
        FilterField.DURATION -> pair(Entry.DUR_MIN, Entry.DUR_MAX, R.string.filter_at_least, R.string.filter_at_most, "1:00", "3:00")
        FilterField.RELEASE_HEIGHT -> pair(
            Entry.REL_MIN, Entry.REL_MAX, R.string.filter_at_least, R.string.filter_at_most, "1000", "3000",
            colon = false, accepts = ReleaseHeight::acceptsEntry,
        )
        FilterField.LAUNCH_TIME -> pair(Entry.LAUNCH_FROM, Entry.LAUNCH_TO, R.string.filter_from, R.string.filter_to, "10:00", "12:00")
        FilterField.LANDING_TIME -> pair(Entry.LANDING_FROM, Entry.LANDING_TO, R.string.filter_from, R.string.filter_to, "14:00", "18:00")
        FilterField.LANDING_PLACE -> text(Entry.LANDING_PLACE)
        FilterField.NOTES -> text(Entry.NOTES)
    }
}

/** A read-only field listing the chosen options, or Any, that opens a list with a tick box for each. */
@Composable
private fun MultiPickerField(label: String, selected: Set<String>, options: List<PickerOption>, onChange: (Set<String>) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val shown = options.filter { it.id in selected }.joinToString(", ") { it.label }.ifEmpty { stringResource(R.string.common_any) }
    Box {
        OutlinedTextField(shown, {}, readOnly = true, singleLine = true, modifier = Modifier.fillMaxWidth())
        Box(Modifier.matchParentSize().clickable { open = true })
    }
    if (open) {
        var ticked by remember { mutableStateOf(selected) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                if (options.isEmpty()) {
                    Text(stringResource(R.string.picker_empty))
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(options, key = { it.id }) { o ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .clickable { ticked = if (o.id in ticked) ticked - o.id else ticked + o.id },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = o.id in ticked, onCheckedChange = null)
                                Text(o.label, Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { onChange(ticked); open = false }) { Text(stringResource(R.string.common_ok)) } },
            dismissButton = { TextButton(onClick = { onChange(emptySet()); open = false }) { Text(stringResource(R.string.common_any)) } },
        )
    }
}

@Composable
private fun witnessChoiceLabel(w: WitnessChoice): String = when (w) {
    WitnessChoice.ANY -> stringResource(R.string.common_any)
    WitnessChoice.WITNESSED -> stringResource(R.string.witness_filter_witnessed)
    WitnessChoice.NOT_WITNESSED -> stringResource(R.string.witness_filter_not)
    WitnessChoice.CHANGED -> stringResource(R.string.witness_filter_changed)
}

/** An entry that could not be read. */
private object Unreadable

@Composable
private fun DateField(label: String, date: LocalDate?, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier) {
        OutlinedTextField(date?.shortText() ?: "", {}, readOnly = true, label = { Text(label) }, placeholder = { Text(stringResource(R.string.common_any)) },
            modifier = Modifier.fillMaxWidth())
        Box(Modifier.matchParentSize().clickable(onClick = onClick))
    }
}
