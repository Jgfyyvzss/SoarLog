package io.github.jgfyyvzss.soarlog.core

import io.github.jgfyyvzss.soarlog.english
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The release height's digit entry and its place in flight validation (Appendix F, build-order step 14). */
class ReleaseHeightTest {
    @Test fun theFieldTakesDigitsOnlyAndAtMostFive() {
        listOf("", "0", "1000", "2500", "99999", "00500").forEach { assertTrue(it, ReleaseHeight.acceptsEntry(it)) }
        assertFalse("a sixth digit is not accepted", ReleaseHeight.acceptsEntry("100000"))
        listOf("1,000", "2 000", "-5", "1500.5", "610m", "ft").forEach { assertFalse(it, ReleaseHeight.acceptsEntry(it)) }
    }

    @Test fun parsesAWholeNumberWithNoUnit() {
        assertEquals(0, ReleaseHeight.parse("0"))
        assertEquals(1000, ReleaseHeight.parse("1000"))
        assertEquals(2500, ReleaseHeight.parse(" 2500 "))
        assertEquals(99_999, ReleaseHeight.parse("99999"))
        assertEquals(500, ReleaseHeight.parse("00500"))
        listOf("", " ", "100000", "-5", "1500.5", "610m", "2000ft").forEach { assertNull(it, ReleaseHeight.parse(it)) }
    }

    @Test fun storedRangeIsZeroTo99999() {
        assertTrue(ReleaseHeight.isValid(0))
        assertTrue(ReleaseHeight.isValid(99_999))
        assertFalse(ReleaseHeight.isValid(-1))
        assertFalse(ReleaseHeight.isValid(100_000))
    }

    private val complete = FlightDraft(
        logNoText = "340", date = LocalDate.of(2026, 10, 17), durationText = "4:31", gliderId = "g", airfieldId = "a",
        launchTypeId = "lt", role = Role.PIC, picName = "Pat Pilot",
    )
    private val noClubs = FlightContext(airfieldClubCount = 0, logNoHeldBy = null)

    @Test fun flightStoresTheNumberAsTypedAndBlankAsNone() {
        fun height(text: String) = (FlightRules.validate(complete.copy(releaseHeightText = text), noClubs) as FlightValidation.Valid).flight.releaseHeight
        assertNull(height(""))
        assertEquals(0, height("0"))
        assertEquals(2000, height("2000"))
        assertEquals("metres are stored as typed, unconverted", 610, height("610"))
        assertEquals(99_999, height("99999"))
    }

    @Test fun noWarningsForAnyHeight() {
        listOf("0", "50", "99999").forEach {
            val v = FlightRules.validate(complete.copy(releaseHeightText = it), noClubs) as FlightValidation.Valid
            assertTrue(it, v.warnings.isEmpty())
        }
    }

    @Test fun anUnreadableHeightIsAnError() {
        // The form never lets this through; validation still guards against it.
        val e = (FlightRules.validate(complete.copy(releaseHeightText = "12a"), noClubs) as FlightValidation.Invalid).errors
        assertEquals(setOf(FlightField.RELEASE_HEIGHT), e.keys)
        assertEquals("Enter the height as a whole number, up to 5 digits, for example 2000", e.getValue(FlightField.RELEASE_HEIGHT).english())
    }
}
