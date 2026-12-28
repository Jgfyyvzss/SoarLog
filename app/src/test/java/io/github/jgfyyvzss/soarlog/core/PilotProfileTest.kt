package io.github.jgfyyvzss.soarlog.core

import io.github.jgfyyvzss.soarlog.core.weglide.WeGlideCredentials
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pilot profile's date of birth: reading it, the PDF pilot line, the WeGlide starting value and the start-up reminder. */
class PilotProfileTest {
    private val dob = LocalDate.of(1960, 1, 2)

    @Test fun aStoredDateIsReadAndABadOneIsDropped() {
        assertEquals(dob, PilotProfile.parseDateOfBirth("1960-01-02"))
        assertEquals(dob, PilotProfile.parseDateOfBirth(" 1960-01-02 "))
        assertNull(PilotProfile.parseDateOfBirth(null))
        assertNull(PilotProfile.parseDateOfBirth(""))
        assertNull(PilotProfile.parseDateOfBirth("2/1/60"))
        assertNull(PilotProfile.parseDateOfBirth("1960-13-40"))
    }

    @Test fun thePilotLineHasTheNameThenTheDateOfBirthThenTheNumbers() {
        assertEquals(
            "Pat Pilot · DOB 2 Jan 1960 · Membership 12345",
            PilotProfile.pilotLine(" Pat Pilot ", "DOB 2 Jan 1960", listOf("Membership" to " 12345 ")),
        )
    }

    @Test fun blankPartsAreLeftOut() {
        assertEquals("Pat Pilot · ARN 123456", PilotProfile.pilotLine("Pat Pilot", null, listOf("Licence" to " ", "ARN" to "123456")))
        assertEquals("DOB 2 Jan 1960", PilotProfile.pilotLine("", "DOB 2 Jan 1960", emptyList()))
        assertEquals("", PilotProfile.pilotLine(" ", null, emptyList()))
    }

    @Test fun theReminderIsDueUntilBothTheNameAndTheDateOfBirthAreSet() {
        assertTrue("an empty profile", PilotProfile.missingDetails("", null))
        assertTrue("no date of birth", PilotProfile.missingDetails("Pat Pilot", null))
        assertTrue("no name", PilotProfile.missingDetails("", dob))
        assertTrue("a name of only spaces", PilotProfile.missingDetails(" \t ", dob))
        assertFalse("both set", PilotProfile.missingDetails(" Pat Pilot ", dob))
    }

    @Test fun weGlideStartsFromTheProfileOnlyWhenNothingIsSaved() {
        val saved = WeGlideCredentials("12345", LocalDate.of(1970, 1, 2))
        assertEquals(dob, WeGlideCredentials.startingDateOfBirth(null, dob))
        assertEquals("a saved WeGlide date is kept", LocalDate.of(1970, 1, 2), WeGlideCredentials.startingDateOfBirth(saved, dob))
        assertNull(WeGlideCredentials.startingDateOfBirth(null, null))
    }
}
