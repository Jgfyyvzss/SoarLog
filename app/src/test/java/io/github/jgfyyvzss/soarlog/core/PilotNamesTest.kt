package io.github.jgfyyvzss.soarlog.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PilotNamesTest {
    private val today = LocalDate.of(2026, 12, 29)
    private fun used(name: String, daysAgo: Long) = UsedName(name, today.minusDays(daysAgo))

    @Test fun thePast90DaysComeFirstAndEachGroupIsAlphabetical() {
        val c = PilotNames.choices(
            listOf(used("Zoe", 1), used("adam", 91), used("Bob", 90), used("Carl", 400), used("alice", 30)), "Pat Pilot", today,
        )
        assertEquals(PilotNameChoices(recent = listOf("alice", "Bob", "Zoe"), others = listOf("adam", "Carl")), c)
    }

    @Test fun theOwnerAndBlanksAreLeftOut() {
        val names = listOf(used("pat  pilot", 1), used(" ", 1), used("Sam", 1))
        assertEquals(listOf("Sam"), PilotNames.choices(names, "Pat Pilot", today).recent)
        assertEquals("without a profile name everyone is listed", listOf("pat  pilot", "Sam"), PilotNames.choices(names, "", today).recent)
    }

    @Test fun spellingsOfOneNameAreListedOnceAsLastUsed() {
        val c = PilotNames.choices(listOf(used("SAM SMITH", 200), used("Sam Smith", 5), used("sam  smith", 100)), "", today)
        assertEquals(PilotNameChoices(recent = listOf("Sam Smith")), c)
    }

    @Test fun typingNarrowsBothGroups() {
        val c = PilotNameChoices(recent = listOf("Sam Smith", "Zoe"), others = listOf("Adam", "Bob"))
        assertEquals(PilotNameChoices(listOf("Sam Smith"), listOf("Adam")), c.matching(" AM"))
        assertEquals(c, c.matching("  "))
        assertEquals(PilotNameChoices(), c.matching("xyz"))
    }
}
