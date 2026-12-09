package io.github.jgfyyvzss.soarlog.core

import java.time.LocalDate

/**
 * Rules for the pilot profile's date of birth (added 2026-12-08), which GFA requires in a pilot logbook. It is
 * optional, backed up with the profile, printed in the PDF header, and offered as the starting value when the WeGlide
 * account is first entered.
 */
object PilotProfile {
    /**
     * Whether the profile still lacks the name or the date of birth, so the app suggests adding them when it starts
     * (a reminder only: nothing is blocked; added 2026-12-09). A name of only spaces counts as missing.
     */
    fun missingDetails(name: String, dateOfBirth: LocalDate?): Boolean = name.isBlank() || dateOfBirth == null

    /** A stored or backed-up date (YYYY-MM-DD), or null when blank or unreadable, so a bad value is simply dropped. */
    fun parseDateOfBirth(text: String?): LocalDate? =
        text?.trim()?.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /**
     * The PDF header's pilot line: the name, the date of birth as [dateOfBirthText] (already labelled and formatted in
     * the pilot's language, or null), then each identifier as label and value. Blank parts are left out.
     */
    fun pilotLine(name: String, dateOfBirthText: String?, identifiers: List<Pair<String, String>>): String =
        (listOf(name.trim(), dateOfBirthText.orEmpty().trim()) +
            identifiers.filter { it.second.isNotBlank() }.map { (label, value) -> "${label.trim()} ${value.trim()}".trim() })
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
}
