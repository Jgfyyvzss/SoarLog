package io.github.jgfyyvzss.soarlog.core

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterAndTotalsTest {
    @Test fun emptyFilterSelectsLiveFlightsOnly() {
        assertFalse(FlightFilter().isActive)
        assertEquals(SqlCondition("f.deleted_at IS NULL", emptyList()), FilterSql.where(FlightFilter()))
    }

    @Test fun everyCriterionBecomesAnInclusiveCondition() {
        val f = FlightFilter(
            gliderIds = setOf("g"), gliderTypes = setOf("ask 21"), airfieldIds = setOf("a"), clubIds = setOf("c"), launchTypeIds = setOf("lt"),
            dateFrom = LocalDate.of(2026, 1, 1), dateTo = LocalDate.of(2026, 12, 31),
            roles = setOf(Role.INSTRUCTOR), pilotNames = setOf("Pat"), durationMin = 30, durationMax = 300,
            releaseMin = 1000, releaseMax = 2500,
            launchFrom = ClockTime.parse("10:00"), launchTo = ClockTime.parse("12:30"),
            landingFrom = ClockTime.parse("13:00"), landingTo = ClockTime.parse("18:00"),
            landingAirfieldIds = setOf("la"), landingPlaceText = "paddock", notesText = "ridge",
        )
        assertTrue(f.isActive)
        val w = FilterSql.where(f)
        assertEquals(
            "f.deleted_at IS NULL AND f.glider_id IN (?) AND f.glider_id IN (SELECT id FROM glider WHERE LOWER(TRIM(type)) IN (?)) AND " +
                "f.airfield_id IN (?) AND f.club_id IN (?) AND f.launch_type_id IN (?) AND f.date >= ? AND f.date <= ? AND " +
                "f.role IN (?) AND (f.pic_name IN (?) OR f.p2_name IN (?)) AND f.duration_minutes >= ? AND f.duration_minutes <= ? AND " +
                "f.release_height >= ? AND f.release_height <= ? AND " +
                "f.launch_time >= ? AND f.launch_time <= ? AND f.landing_time >= ? AND f.landing_time <= ? AND " +
                "f.landing_airfield_id IN (?) AND f.landing_place LIKE ? ESCAPE '\\' AND f.notes LIKE ? ESCAPE '\\'",
            w.sql,
        )
        assertEquals(
            listOf("g", "ask 21", "a", "c", "lt", "2026-01-01", "2026-12-31", "INSTRUCTOR", "Pat", "Pat", 30, 300, 1000, 2500,
                "10:00", "12:30", "13:00", "18:00", "la", "%paddock%", "%ridge%"),
            w.args,
        )
    }

    @Test fun aTextSearchEscapesWildcardsAndIgnoresBlank() {
        val w = FilterSql.where(FlightFilter(notesText = " 50%_off\\ "))
        assertEquals(listOf<Any>("%50\\%\\_off\\\\%"), w.args)
        assertEquals("f.deleted_at IS NULL", FilterSql.where(FlightFilter(notesText = "  ")).sql)
    }

    @Test fun glidersTypesMatchIgnoringPlainLetterCase() {
        assertEquals("ask 21", FlightFilter.typeKey("  ASK 21 "))
        // Only A to Z are folded, as SQLite's LOWER does, so both sides agree.
        assertEquals("Ä-ka 6", FlightFilter.typeKey("Ä-Ka 6"))
    }

    @Test fun eachFieldIsInUseUntilRemoved() {
        val f = FlightFilter(dateTo = LocalDate.of(2026, 3, 1), launchTypeIds = setOf("lt"), notesText = "ridge", witness = WitnessChoice.CHANGED)
        assertEquals(listOf(FilterField.DATE, FilterField.LAUNCH_TYPE, FilterField.NOTES, FilterField.WITNESS), FilterField.usedBy(f))
        assertEquals(listOf(FilterField.DATE, FilterField.NOTES, FilterField.WITNESS), FilterField.usedBy(f.without(FilterField.LAUNCH_TYPE)))
        FilterField.entries.forEach { field -> assertFalse("$field", field.inUse(FlightFilter())) }
        assertEquals(FlightFilter(), FilterField.entries.fold(f) { acc, field -> acc.without(field) })
    }

    @Test fun reversedRangesAreFound() {
        val f = FlightFilter(
            dateFrom = LocalDate.of(2026, 3, 2), dateTo = LocalDate.of(2026, 3, 1),
            durationMin = 60, durationMax = 60,
            releaseMin = 2000, releaseMax = 1999,
            launchFrom = ClockTime.parse("12:00"), launchTo = ClockTime.parse("11:59"),
            landingFrom = ClockTime.parse("14:00"),
        )
        assertEquals(listOf(FilterField.DATE, FilterField.RELEASE_HEIGHT, FilterField.LAUNCH_TIME), f.reversedRanges())
    }

    @Test fun fieldsWhoseSettingIsOffAreDropped() {
        val f = FlightFilter(
            gliderIds = setOf("g"), launchFrom = ClockTime.parse("10:00"), landingTo = ClockTime.parse("18:00"),
            landingAirfieldIds = setOf("la"), landingPlaceText = "paddock", witness = WitnessChoice.NOT_WITNESSED,
            releaseMin = 1000,
        )
        assertEquals(
            FlightFilter(gliderIds = setOf("g")),
            f.withoutHidden(times = false, place = false, witnessOn = false, releaseHeight = false),
        )
        assertEquals(f, f.withoutHidden(times = true, place = true, witnessOn = true, releaseHeight = true))
        assertEquals(f.copy(releaseMin = null), f.withoutHidden(times = true, place = true, witnessOn = true, releaseHeight = false))
        assertFalse(FilterField.LANDING_TIME.offered(times = false, place = true, witnessOn = true, releaseHeight = true))
        assertTrue(FilterField.NOTES.offered(times = false, place = false, witnessOn = false, releaseHeight = false))
        assertFalse("only with Record release height on", FilterField.RELEASE_HEIGHT.offered(times = true, place = true, witnessOn = true, releaseHeight = false))
        assertTrue(FilterField.RELEASE_HEIGHT.offered(times = false, place = false, witnessOn = false, releaseHeight = true))
    }

    @Test fun severalChoicesMatchAnyOfThem() {
        val w = FilterSql.where(FlightFilter(gliderIds = setOf("g2", "g1"), roles = setOf(Role.STUDENT, Role.PIC)))
        assertEquals("f.deleted_at IS NULL AND f.glider_id IN (?,?) AND f.role IN (?,?)", w.sql)
        assertEquals(listOf("g1", "g2", "PIC", "STUDENT"), w.args)
        assertFalse(FlightFilter(gliderIds = emptySet()).isActive)
    }

    @Test fun releaseHeightTakesAtLeastAndAtMost() {
        val f = FlightFilter(releaseMin = 0)
        assertTrue("0 is a real bound", f.isActive)
        assertEquals(listOf(FilterField.RELEASE_HEIGHT), FilterField.usedBy(f))
        assertEquals("f.deleted_at IS NULL AND f.release_height >= ?", FilterSql.where(f).sql)
        assertEquals("f.deleted_at IS NULL AND f.release_height <= ?", FilterSql.where(FlightFilter(releaseMax = 1500)).sql)
        assertEquals(FlightFilter(), FlightFilter(releaseMin = 1000, releaseMax = 2000).without(FilterField.RELEASE_HEIGHT))
    }

    @Test fun singleCriterionHasOneArgument() {
        val w = FilterSql.where(FlightFilter(durationMax = 50))
        assertEquals("f.deleted_at IS NULL AND f.duration_minutes <= ?", w.sql)
        assertEquals(listOf<Any>(50), w.args)
    }

    @Test fun witnessChoicesBecomeConditions() {
        val live = "f.deleted_at IS NULL"
        assertEquals("$live AND f.witness_signoff_id IS NULL", FilterSql.where(FlightFilter(witness = WitnessChoice.NOT_WITNESSED)).sql)

        val changed = setOf("f2", "f1")
        val witnessed = FilterSql.where(FlightFilter(witness = WitnessChoice.WITNESSED, changedIds = changed))
        assertEquals("$live AND f.witness_signoff_id IS NOT NULL AND f.id NOT IN (?,?)", witnessed.sql)
        assertEquals(listOf("f1", "f2"), witnessed.args)
        assertEquals(
            "with nothing changed, every witnessed flight matches",
            "$live AND f.witness_signoff_id IS NOT NULL", FilterSql.where(FlightFilter(witness = WitnessChoice.WITNESSED)).sql,
        )

        val onlyChanged = FilterSql.where(FlightFilter(witness = WitnessChoice.CHANGED, changedIds = changed))
        assertEquals("$live AND f.id IN (?,?)", onlyChanged.sql)
        assertEquals(listOf("f1", "f2"), onlyChanged.args)
        assertEquals("nothing changed matches nothing", "$live AND 0", FilterSql.where(FlightFilter(witness = WitnessChoice.CHANGED)).sql)
    }

    @Test fun theChangedFlightsDoNotMakeAFilterActive() {
        assertFalse(FlightFilter(changedIds = setOf("f1")).isActive)
        assertTrue(FlightFilter(witness = WitnessChoice.CHANGED).isActive)
        assertTrue(FlightFilter(witness = WitnessChoice.CHANGED).needsChangedIds)
        assertTrue(FlightFilter(witness = WitnessChoice.WITNESSED).needsChangedIds)
        assertFalse(FlightFilter(witness = WitnessChoice.NOT_WITNESSED).needsChangedIds)
    }

    private val flights = mapOf(
        Role.PIC to RoleTotal(600, 10),
        Role.STUDENT to RoleTotal(120, 4),
        Role.INSTRUCTOR to RoleTotal(90, 6),
        Role.COACH to RoleTotal(30, 1),
    )
    private val openings = mapOf(
        Role.PIC to RoleTotal(6000, 300),
        Role.STUDENT to RoleTotal(1200, 80),
        Role.MUTUAL to RoleTotal(60, 2),
    )

    @Test fun noFilterAddsOpeningBalances() {
        val t = Totals.table(flights, openings, filterActive = false, instructionCountsAsPic = false)
        assertEquals(RoleTotal(6600, 310), t.rows[Role.PIC])
        assertEquals(RoleTotal(1320, 84), t.rows[Role.STUDENT])
        assertEquals(RoleTotal(90, 6), t.rows[Role.INSTRUCTOR])
        assertEquals(RoleTotal(60, 2), t.rows[Role.MUTUAL])
        assertEquals(RoleTotal(600 + 120 + 90 + 30 + 6000 + 1200 + 60, 10 + 4 + 6 + 1 + 300 + 80 + 2), t.combined)
        assertTrue(t.includesOpeningBalances)
    }

    @Test fun filterLeavesOpeningBalancesOut() {
        val t = Totals.table(flights, openings, filterActive = true, instructionCountsAsPic = false)
        assertEquals(RoleTotal(600, 10), t.rows[Role.PIC])
        assertEquals(RoleTotal(0, 0), t.rows[Role.MUTUAL])
        assertEquals(RoleTotal(840, 21), t.combined)
        assertFalse(t.includesOpeningBalances)
    }

    @Test fun instructionCountsAsPicChangesOnlyThePicRow() {
        val t = Totals.table(flights, openings, filterActive = false, instructionCountsAsPic = true)
        assertEquals(RoleTotal(6600 + 90 + 30, 310 + 6 + 1), t.rows[Role.PIC])
        assertEquals(RoleTotal(90, 6), t.rows[Role.INSTRUCTOR])
        // Combined still counts each flight once.
        assertEquals(Totals.table(flights, openings, false, false).combined, t.combined)
        assertTrue(t.picIncludesInstruction)
    }

    @Test fun mutualPicAlwaysCountsAsPicAndOnceInCombined() {
        val withMutual = flights + (Role.MUTUAL_PIC to RoleTotal(50, 2))
        val balances = openings + (Role.MUTUAL_PIC to RoleTotal(500, 20))
        val off = Totals.table(withMutual, balances, filterActive = false, instructionCountsAsPic = false)
        assertEquals(RoleTotal(6600 + 550, 310 + 22), off.rows[Role.PIC])
        assertEquals(RoleTotal(550, 22), off.rows[Role.MUTUAL_PIC])
        assertEquals("Mutual-P2 stays out of PIC", RoleTotal(60, 2), off.rows[Role.MUTUAL])
        val before = Totals.table(flights, openings, false, false).combined
        assertEquals(before + RoleTotal(550, 22), off.combined)

        val on = Totals.table(withMutual, balances, filterActive = false, instructionCountsAsPic = true)
        assertEquals(RoleTotal(6600 + 550 + 90 + 30, 310 + 22 + 6 + 1), on.rows[Role.PIC])
        assertEquals(off.combined, on.combined)
    }

    @Test fun thePilotFilterMatchesEitherName() {
        val w = FilterSql.where(FlightFilter(pilotNames = setOf("Sam", "Pat")))
        assertEquals("f.deleted_at IS NULL AND (f.pic_name IN (?,?) OR f.p2_name IN (?,?))", w.sql)
        assertEquals(listOf<Any>("Pat", "Sam", "Pat", "Sam"), w.args)
        assertEquals(listOf(FilterField.PILOT), FilterField.usedBy(FlightFilter(pilotNames = setOf("Sam"))))
    }

    @Test fun emptyLogbookHasZeroRows() {
        val t = Totals.table(emptyMap(), emptyMap(), filterActive = false, instructionCountsAsPic = false)
        Role.entries.forEach { assertEquals(RoleTotal(), t.rows[it]) }
        assertEquals(RoleTotal(), t.combined)
    }

    @Test fun hoursFormat() {
        assertEquals("4:31", HoursFormat.format(271, HoursDisplay.HM))
        assertEquals("4.5", HoursFormat.format(271, HoursDisplay.DECIMAL, Locale.ROOT))
        assertEquals("0.1", HoursFormat.format(3, HoursDisplay.DECIMAL, Locale.ROOT))
        assertEquals("0.0", HoursFormat.format(2, HoursDisplay.DECIMAL, Locale.ROOT))
        assertEquals("1234.9", HoursFormat.format(1234 * 60 + 56, HoursDisplay.DECIMAL, Locale.ROOT))
        assertEquals("4,5", HoursFormat.format(271, HoursDisplay.DECIMAL, Locale.GERMANY))
    }
}
