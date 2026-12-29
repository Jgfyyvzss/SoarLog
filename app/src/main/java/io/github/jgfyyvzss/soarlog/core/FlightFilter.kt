package io.github.jgfyyvzss.soarlog.core

import java.time.LocalDate

/**
 * The filter shared by the Flights list, Totals and the logbook PDF (spec: Flight filter). Fields combine with AND.
 * Every bound is inclusive and null means no restriction. A set takes any number of choices: a flight matches any one
 * of them, and an empty set means no restriction. A text is matched anywhere, ignoring case for plain letters.
 */
data class FlightFilter(
    val gliderIds: Set<String> = emptySet(),
    /** Glider types as [typeKey] gives them, so "ASK 21" and "ask 21" are one type. */
    val gliderTypes: Set<String> = emptySet(),
    val airfieldIds: Set<String> = emptySet(),
    val clubIds: Set<String> = emptySet(),
    val launchTypeIds: Set<String> = emptySet(),
    val dateFrom: LocalDate? = null,
    val dateTo: LocalDate? = null,
    val roles: Set<Role> = emptySet(),
    /** Names matched as either the pilot in command or the P2 (both since 2026-12-29). */
    val pilotNames: Set<String> = emptySet(),
    val durationMin: Int? = null,
    val durationMax: Int? = null,
    /** At least and at most, in the pilot's own unit; only offered when the Record release height Setting is on. */
    val releaseMin: Int? = null,
    val releaseMax: Int? = null,
    val launchFrom: ClockTime? = null,
    val launchTo: ClockTime? = null,
    val landingFrom: ClockTime? = null,
    val landingTo: ClockTime? = null,
    val landingAirfieldIds: Set<String> = emptySet(),
    val landingPlaceText: String? = null,
    val notesText: String? = null,
    /** Witnessed, not witnessed, or changed since witnessed; only offered when the witness Setting is on. */
    val witness: WitnessChoice = WitnessChoice.ANY,
    /**
     * Not chosen by the pilot: the flights whose witness seal no longer matches, filled in just before a query
     * when [witness] needs it, because SQL cannot work out a SHA-256 seal.
     */
    val changedIds: Set<String> = emptySet(),
) {
    val isActive: Boolean get() = copy(changedIds = emptySet()) != FlightFilter()

    /** Whether [changedIds] must be filled in before this filter is used. */
    val needsChangedIds: Boolean get() = witness == WitnessChoice.WITNESSED || witness == WitnessChoice.CHANGED

    /** This filter without the fields whose setting is off, so nothing hidden keeps restricting the flights. */
    fun withoutHidden(times: Boolean, place: Boolean, witnessOn: Boolean, releaseHeight: Boolean): FlightFilter {
        var f = this
        if (!times) f = f.copy(launchFrom = null, launchTo = null, landingFrom = null, landingTo = null)
        if (!releaseHeight) f = f.copy(releaseMin = null, releaseMax = null)
        if (!place) f = f.copy(landingAirfieldIds = emptySet(), landingPlaceText = null)
        if (!witnessOn) f = f.copy(witness = WitnessChoice.ANY, changedIds = emptySet())
        return f
    }

    companion object {
        /**
         * A glider type for matching: trimmed, with A to Z in lower case. Only plain letters are folded, exactly as
         * SQLite's LOWER does, so the key made here and the one the query makes always agree.
         */
        fun typeKey(type: String): String =
            type.trim().map { if (it in 'A'..'Z') it + ('a' - 'A') else it }.joinToString("")
    }
}

enum class WitnessChoice { ANY, WITNESSED, NOT_WITNESSED, CHANGED }

/** The filter sheet's rows, in the order the Add filter list offers them. Each appears at most once. */
enum class FilterField {
    DATE, GLIDER, GLIDER_TYPE, AIRFIELD, CLUB, LAUNCH_TYPE, ROLE, PILOT, DURATION, RELEASE_HEIGHT,
    LAUNCH_TIME, LANDING_TIME, LANDING_AIRFIELD, LANDING_PLACE, NOTES, WITNESS;

    /**
     * Whether the settings allow this field: Times for the two times, Record landing place, Witness sign-off and
     * Record release height.
     */
    fun offered(times: Boolean, place: Boolean, witnessOn: Boolean, releaseHeight: Boolean): Boolean = when (this) {
        LAUNCH_TIME, LANDING_TIME -> times
        LANDING_AIRFIELD, LANDING_PLACE -> place
        WITNESS -> witnessOn
        RELEASE_HEIGHT -> releaseHeight
        else -> true
    }

    /** Whether [filter] restricts this field. */
    fun inUse(filter: FlightFilter): Boolean = filter.without(this) != filter

    companion object {
        /** The fields [filter] restricts, in sheet order. */
        fun usedBy(filter: FlightFilter): List<FilterField> = entries.filter { it.inUse(filter) }
    }
}

/** This filter with [field] no longer restricting anything. */
fun FlightFilter.without(field: FilterField): FlightFilter = when (field) {
    FilterField.DATE -> copy(dateFrom = null, dateTo = null)
    FilterField.GLIDER -> copy(gliderIds = emptySet())
    FilterField.GLIDER_TYPE -> copy(gliderTypes = emptySet())
    FilterField.AIRFIELD -> copy(airfieldIds = emptySet())
    FilterField.CLUB -> copy(clubIds = emptySet())
    FilterField.LAUNCH_TYPE -> copy(launchTypeIds = emptySet())
    FilterField.ROLE -> copy(roles = emptySet())
    FilterField.PILOT -> copy(pilotNames = emptySet())
    FilterField.DURATION -> copy(durationMin = null, durationMax = null)
    FilterField.RELEASE_HEIGHT -> copy(releaseMin = null, releaseMax = null)
    FilterField.LAUNCH_TIME -> copy(launchFrom = null, launchTo = null)
    FilterField.LANDING_TIME -> copy(landingFrom = null, landingTo = null)
    FilterField.LANDING_AIRFIELD -> copy(landingAirfieldIds = emptySet())
    FilterField.LANDING_PLACE -> copy(landingPlaceText = null)
    FilterField.NOTES -> copy(notesText = null)
    FilterField.WITNESS -> copy(witness = WitnessChoice.ANY, changedIds = emptySet())
}

/** The fields whose From is later than their To; such a filter is not applied. */
fun FlightFilter.reversedRanges(): List<FilterField> = buildList {
    fun <T : Comparable<T>> check(field: FilterField, from: T?, to: T?) { if (from != null && to != null && from > to) add(field) }
    check(FilterField.DATE, dateFrom, dateTo)
    check(FilterField.DURATION, durationMin, durationMax)
    check(FilterField.RELEASE_HEIGHT, releaseMin, releaseMax)
    check(FilterField.LAUNCH_TIME, launchFrom?.minuteOfDay, launchTo?.minuteOfDay)
    check(FilterField.LANDING_TIME, landingFrom?.minuteOfDay, landingTo?.minuteOfDay)
}

/** A SQL condition with its bound arguments, in order. */
data class SqlCondition(val sql: String, val args: List<Any>)

object FilterSql {
    /**
     * The WHERE condition for live flights matching [filter], for a query that names the flight table `f`.
     * A time range leaves out flights without that time, and a text search leaves out flights without that text.
     */
    fun where(filter: FlightFilter): SqlCondition {
        val parts = mutableListOf("f.deleted_at IS NULL")
        val args = mutableListOf<Any>()
        fun add(sql: String, vararg values: Any) {
            parts += sql
            args.addAll(values)
        }
        fun anyOf(column: String, values: Collection<String>) {
            if (values.isNotEmpty()) add("$column IN (${values.joinToString(",") { "?" }})", *values.sorted().toTypedArray())
        }
        fun contains(column: String, text: String?) {
            val t = text?.trim()?.takeIf { it.isNotEmpty() } ?: return
            val escaped = t.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            add("$column LIKE ? ESCAPE '\\'", "%$escaped%")
        }
        anyOf("f.glider_id", filter.gliderIds)
        if (filter.gliderTypes.isNotEmpty()) {
            add(
                "f.glider_id IN (SELECT id FROM glider WHERE LOWER(TRIM(type)) IN (${filter.gliderTypes.joinToString(",") { "?" }}))",
                *filter.gliderTypes.sorted().toTypedArray(),
            )
        }
        anyOf("f.airfield_id", filter.airfieldIds)
        anyOf("f.club_id", filter.clubIds)
        anyOf("f.launch_type_id", filter.launchTypeIds)
        filter.dateFrom?.let { add("f.date >= ?", it.toString()) }
        filter.dateTo?.let { add("f.date <= ?", it.toString()) }
        anyOf("f.role", filter.roles.map { it.name })
        if (filter.pilotNames.isNotEmpty()) {
            val names = filter.pilotNames.sorted()
            val marks = names.joinToString(",") { "?" }
            add("(f.pic_name IN ($marks) OR f.p2_name IN ($marks))", *(names + names).toTypedArray())
        }
        filter.durationMin?.let { add("f.duration_minutes >= ?", it) }
        filter.durationMax?.let { add("f.duration_minutes <= ?", it) }
        // Like a time range, a release height range leaves out flights without a release height.
        filter.releaseMin?.let { add("f.release_height >= ?", it) }
        filter.releaseMax?.let { add("f.release_height <= ?", it) }
        filter.launchFrom?.let { add("f.launch_time >= ?", it.toString()) }
        filter.launchTo?.let { add("f.launch_time <= ?", it.toString()) }
        filter.landingFrom?.let { add("f.landing_time >= ?", it.toString()) }
        filter.landingTo?.let { add("f.landing_time <= ?", it.toString()) }
        anyOf("f.landing_airfield_id", filter.landingAirfieldIds)
        contains("f.landing_place", filter.landingPlaceText)
        contains("f.notes", filter.notesText)
        when (filter.witness) {
            WitnessChoice.ANY -> Unit
            WitnessChoice.NOT_WITNESSED -> add("f.witness_signoff_id IS NULL")
            WitnessChoice.WITNESSED -> {
                add("f.witness_signoff_id IS NOT NULL")
                if (filter.changedIds.isNotEmpty()) {
                    add("f.id NOT IN (${filter.changedIds.joinToString(",") { "?" }})", *filter.changedIds.sorted().toTypedArray())
                }
            }
            WitnessChoice.CHANGED ->
                if (filter.changedIds.isEmpty()) add("0")
                else add("f.id IN (${filter.changedIds.joinToString(",") { "?" }})", *filter.changedIds.sorted().toTypedArray())
        }
        return SqlCondition(parts.joinToString(" AND "), args)
    }
}
