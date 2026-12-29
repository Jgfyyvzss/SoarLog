package io.github.jgfyyvzss.soarlog.core

import io.github.jgfyyvzss.soarlog.core.witness.WitnessChecks
import java.time.LocalDate

/** A pilot in command or P2 name as written on live flights, with the date of the latest one. */
data class UsedName(val name: String, val lastFlight: LocalDate)

/** The names the flight form offers: those flown with lately, then everyone else, each in alphabetical order. */
data class PilotNameChoices(val recent: List<String> = emptyList(), val others: List<String> = emptyList()) {
    /** Both groups narrowed to names containing [text], ignoring case; blank text keeps them all. */
    fun matching(text: String): PilotNameChoices {
        val t = text.trim()
        if (t.isEmpty()) return this
        return PilotNameChoices(recent.filter { it.contains(t, ignoreCase = true) }, others.filter { it.contains(t, ignoreCase = true) })
    }
}

object PilotNames {
    /** Names on a flight dated within this many days before today come first. */
    const val RECENT_DAYS = 90L

    /**
     * The choices from every name used before, leaving out the logbook's owner. Spellings that differ only in case or
     * spaces are one name, written as on its latest flight.
     */
    fun choices(used: List<UsedName>, profileName: String, today: LocalDate): PilotNameChoices {
        val since = today.minusDays(RECENT_DAYS)
        val names = used.filter { it.name.isNotBlank() && !PicName.isOwner(it.name, profileName) }
            .groupBy { WitnessChecks.nameKey(it.name) }.toSortedMap().values
            .map { spellings -> spellings.sortedBy { it.name }.maxBy { it.lastFlight } }
        val (recent, others) = names.partition { !it.lastFlight.isBefore(since) }
        return PilotNameChoices(recent.map { it.name.trim() }, others.map { it.name.trim() })
    }
}
