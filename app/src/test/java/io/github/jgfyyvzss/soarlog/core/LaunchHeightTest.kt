package io.github.jgfyyvzss.soarlog.core

import io.github.jgfyyvzss.soarlog.english
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The launch height's digit entry and its place in flight validation (Appendix F, build-order step 14). */
class LaunchHeightTest {
    @Test fun theFieldTakesDigitsOnlyAndAtMostFive() {
        listOf("", "0", "1000", "2500", "99999", "00500").forEach { assertTrue(it, LaunchHeight.acceptsEntry(it)) }
        assertFalse("a sixth digit is not accepted", LaunchHeight.acceptsEntry("100000"))
        listOf("1,000", "2 000", "-5", "1500.5", "610m", "ft").forEach { assertFalse(it, LaunchHeight.acceptsEntry(it)) }
    }

    @Test fun parsesWholeFeet() {
        assertEquals(0, LaunchHeight.parse("0"))
        assertEquals(1000, LaunchHeight.parse("1000"))
        assertEquals(2500, LaunchHeight.parse(" 2500 "))
        assertEquals(99_999, LaunchHeight.parse("99999"))
        assertEquals(500, LaunchHeight.parse("00500"))
        listOf("", " ", "100000", "-5", "1500.5", "610m").forEach { assertNull(it, LaunchHeight.parse(it)) }
    }

    @Test fun storedRangeIsZeroTo99999() {
        assertTrue(LaunchHeight.isValid(0))
        assertTrue(LaunchHeight.isValid(99_999))
        assertFalse(LaunchHeight.isValid(-1))
        assertFalse(LaunchHeight.isValid(100_000))
    }

    private val complete = FlightDraft(
        logNoText = "340", date = LocalDate.of(2026, 10, 17), durationText = "4:31", gliderId = "g", airfieldId = "a",
        launchTypeId = "lt", role = Role.PIC, picName = "Pat Pilot",
    )
    private val noClubs = FlightContext(airfieldClubCount = 0, logNoHeldBy = null)

    @Test fun flightStoresTheHeightInFeetAndBlankAsNone() {
        fun height(text: String) = (FlightRules.validate(complete.copy(launchHeightText = text), noClubs) as FlightValidation.Valid).flight.launchHeightFt
        assertNull(height(""))
        assertEquals(0, height("0"))
        assertEquals(2000, height("2000"))
        assertEquals(99_999, height("99999"))
    }

    @Test fun noWarningsForAnyHeight() {
        listOf("0", "50", "99999").forEach {
            val v = FlightRules.validate(complete.copy(launchHeightText = it), noClubs) as FlightValidation.Valid
            assertTrue(it, v.warnings.isEmpty())
        }
    }

    @Test fun anUnreadableHeightIsAnError() {
        // The form never lets this through; validation still guards against it.
        val e = (FlightRules.validate(complete.copy(launchHeightText = "12a"), noClubs) as FlightValidation.Invalid).errors
        assertEquals(setOf(FlightField.LAUNCH_HEIGHT), e.keys)
        assertEquals("Enter the height in whole feet, up to 5 digits, for example 2000", e.getValue(FlightField.LAUNCH_HEIGHT).english())
    }
}
