package io.github.jgfyyvzss.soarlog.core.backup

import io.github.jgfyyvzss.soarlog.core.backup.BackupTestData.T1
import io.github.jgfyyvzss.soarlog.english
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    private fun ok(text: String) = (BackupCodec.decode(text) as DecodeResult.Ok).file
    private fun refused(text: String) = (BackupCodec.decode(text) as DecodeResult.Refused).message.english()
    /**
     * The current version as the file writes it. The tests use this and [BACKUP_FORMAT_VERSION] rather than a fixed
     * number (changed 2026-12-06, at format 5), so a new format version does not break them: they had "4" written in.
     */
    private val current = "\"format_version\": $BACKUP_FORMAT_VERSION"

    @Test fun encodeDecodeEncodeIsIdentical() {
        val first = BackupCodec.encode(BackupTestData.file())
        val second = BackupCodec.encode(ok(first))
        assertEquals(first, second)
    }

    @Test fun arraysAreSortedAndKeysInFixedOrder() {
        val text = BackupCodec.encode(BackupTestData.file())
        assertEquals(listOf("f0", "f1", "f2"), ok(text).flights.map { it.id })
        assertTrue(text.startsWith("{\n  \"format\": \"glider-logbook-backup\",\n  $current,\n  \"exported_at\""))
        val order = listOf("\"launch_types\"", "\"clubs\"", "\"airfields\"", "\"gliders\"", "\"flights\"", "\"witness_signoffs\"", "\"opening_balances\"", "\"import_batches\"", "\"settings\"")
        assertEquals(order, order.sortedBy { text.indexOf(it) })
        assertTrue("nulls are written", text.contains("\"deleted_at\": null"))
        assertTrue(text.endsWith("}\n"))
    }

    @Test fun timesRoundTripToTheMillisecond() {
        val ms = BackupTime.fromIso(BackupTestData.T2)!!
        assertEquals(BackupTestData.T2, BackupTime.toIso(ms))
        assertEquals(T1, BackupTime.toIso(BackupTime.fromIso(T1)!!))
        assertEquals("1970-01-01T00:00:00Z", BackupTime.toIso(0))
    }

    @Test fun refusesOtherFilesAndNewerVersions() {
        assertTrue(refused("not json").contains("not valid JSON"))
        assertTrue(refused("""{"format":"something-else","format_version":1}""").contains("not a logbook backup"))
        assertTrue(refused("""{"format":"glider-logbook-backup"}""").contains("no format version"))
        assertTrue(refused("""{"format":"glider-logbook-backup","format_version":${BACKUP_FORMAT_VERSION + 1}}""").contains("newer version"))
    }

    @Test fun ignoresUnknownFieldsAndFillsDefaults() {
        val file = ok("""{"format":"glider-logbook-backup","format_version":4,"future_table":[1,2],"settings":{"pilot_name":"Sam","new_flag":true}}""")
        assertEquals("Sam", file.settings.pilotName)
        assertEquals(BackupSchedule.DEFAULT_AFTER_CHANGES, file.settings.backupAfterChanges)
        assertTrue(file.flights.isEmpty())
    }

    @Test fun aVersion3FileUpgradesWithNoAirfieldCodes() {
        val v3 = BackupCodec.encode(BackupTestData.file()).replace(current, "\"format_version\": 3")
            .replace("\"code\": null,", "").replace("\"release_height\": null,", "").replace("\"record_release_height\": false,", "")
        val file = ok(v3)
        assertEquals(BACKUP_FORMAT_VERSION, file.formatVersion)
        assertTrue(file.airfields.isNotEmpty() && file.airfields.all { it.code == null })
    }

    @Test fun airfieldCodesRoundTripAndMustBeUnique() {
        val base = BackupTestData.file()
        val coded = base.copy(airfields = base.airfields.map { it.copy(code = "YMBT") })
        assertEquals("YMBT", ok(BackupCodec.encode(coded)).airfields.single().code)
        assertTrue(BackupValidation.validate(coded).isEmpty())

        val twice = coded.copy(airfields = coded.airfields + coded.airfields.single().copy(id = "a2", name = "Mt Beauty", nameKey = "mt beauty", code = "ymbt"))
        assertEquals(
            listOf("The airfield code YMBT is used by both YMBT and Mt Beauty"),
            BackupValidation.validate(twice).map { it.english() },
        )
        val deleted = twice.copy(airfields = twice.airfields.map { if (it.id == "a2") it.copy(deletedAt = T1) else it })
        assertTrue("a deleted airfield may keep the code", BackupValidation.validate(deleted).isEmpty())
    }

    @Test fun releaseHeightAndItsSettingRoundTrip() {
        val base = BackupTestData.file()
        val tall = base.copy(
            flights = base.flights.map { if (it.id == "f1") it.copy(releaseHeight = 2000) else if (it.id == "f2") it.copy(releaseHeight = 0) else it },
            settings = base.settings.copy(recordReleaseHeight = true),
        )
        val first = BackupCodec.encode(tall)
        assertEquals("export, import, export is identical", first, BackupCodec.encode(ok(first)))
        assertTrue(first.contains("\"release_height\": 2000,"))
        assertTrue("null when unused", first.contains("\"release_height\": null,"))
        assertTrue(first.contains("\"record_release_height\": true,"))
        assertTrue("no unit in the file", !first.contains("_ft") && !first.contains("feet"))
        val back = ok(first)
        assertEquals(mapOf("f0" to null, "f1" to 2000, "f2" to 0), back.flights.associate { it.id to it.releaseHeight })
        assertTrue(back.settings.recordReleaseHeight)
        assertTrue(BackupValidation.validate(tall).isEmpty())
    }

    @Test fun aVersion4FileUpgradesWithNoReleaseHeights() {
        // A version 4 file as an app before 2026-12-04 wrote it: no release heights and no Record release height setting.
        // It carries every balance, so that only the release height differs; the MUTUAL_PIC one has its own test.
        val v4 = BackupCodec.encode(BackupTestData.file()).replace(current, "\"format_version\": 4")
            .replace("\"release_height\": null,", "").replace("\"record_release_height\": false,", "")
        assertTrue(!v4.contains("release_height"))
        val file = ok(v4)
        assertEquals(BACKUP_FORMAT_VERSION, file.formatVersion)
        assertTrue(file.flights.isNotEmpty() && file.flights.all { it.releaseHeight == null })
        assertTrue(!file.settings.recordReleaseHeight)
        assertEquals("its upgraded export matches a current one", BackupCodec.encode(BackupTestData.file()), BackupCodec.encode(file))
    }

    @Test fun aVersion5FileUpgradesWithNoP2AndAMutualPicBalance() {
        val base = BackupTestData.file()
        val old = base.copy(openingBalances = base.openingBalances.filter { it.role != "MUTUAL_PIC" })
        val v5 = BackupCodec.encode(old).replace(current, "\"format_version\": 5").replace(Regex("""\s*"p2_name": null,"""), "")
        assertTrue(!v5.contains("p2_name") && !v5.contains("MUTUAL_PIC"))
        val file = ok(v5)
        assertEquals(BACKUP_FORMAT_VERSION, file.formatVersion)
        assertTrue(file.flights.isNotEmpty() && file.flights.all { it.p2Name == null })
        val added = file.openingBalances.single { it.role == "MUTUAL_PIC" }
        assertEquals(BackupOpeningBalance("MUTUAL_PIC", updatedAt = "1970-01-01T00:00:00Z"), added)
        assertEquals(old.openingBalances.toSet(), (file.openingBalances - added).toSet())
        assertTrue(BackupValidation.validate(file).isEmpty())

        // Merging it never replaces a balance the pilot has entered since.
        val mine = base.copy(openingBalances = base.openingBalances.map { if (it.role == "MUTUAL_PIC") it.copy(minutes = 600, flights = 9) else it })
        val merged = BackupMerge.merge(mine, file).merged.openingBalances.single { it.role == "MUTUAL_PIC" }
        assertEquals(600 to 9, merged.minutes to merged.flights)
    }

    @Test fun theP2NameRoundTrips() {
        val base = BackupTestData.file()
        val named = base.copy(flights = base.flights.map { if (it.id == "f1") it.copy(role = "MUTUAL_PIC", p2Name = "Sam") else it })
        val text = BackupCodec.encode(named)
        assertTrue(text.contains("\"p2_name\": \"Sam\"") && text.contains("\"p2_name\": null"))
        assertEquals(text, BackupCodec.encode(ok(text)))
        assertEquals("Sam", ok(text).flights.single { it.id == "f1" }.p2Name)
        assertTrue(BackupValidation.validate(named).isEmpty())
    }

    @Test fun aReleaseHeightOutOfRangeRefusesTheFile() {
        val base = BackupTestData.file()
        val bad = base.copy(flights = base.flights.map { if (it.id == "f1") it.copy(releaseHeight = 100_000) else if (it.id == "f2") it.copy(releaseHeight = -1) else it })
        assertEquals(
            listOf("Flight 341: release height -1 is out of range", "Flight 340: release height 100000 is out of range"),
            BackupValidation.validate(bad).map { it.english() },
        )
    }

    @Test fun thePilotDateOfBirthRoundTripsAndIsOptional() {
        val base = BackupTestData.file()
        val withDob = base.copy(settings = base.settings.copy(pilotDateOfBirth = "1960-01-02"))
        val text = BackupCodec.encode(withDob)
        assertTrue(text.contains("\"pilot_date_of_birth\": \"1960-01-02\""))
        assertEquals("1960-01-02", ok(text).settings.pilotDateOfBirth)
        assertEquals(text, BackupCodec.encode(ok(text)))

        // A file written before the date of birth existed has no key: it reads as none, with the same format version.
        val without = BackupCodec.encode(base).replace(Regex("""\s*"pilot_date_of_birth": null,"""), "")
        assertTrue(!without.contains("pilot_date_of_birth"))
        assertEquals(null, ok(without).settings.pilotDateOfBirth)
        assertEquals(BACKUP_FORMAT_VERSION, ok(without).formatVersion)
    }

    @Test fun ognIsAKnownFlightSource() {
        val base = BackupTestData.file()
        val ogn = base.copy(flights = base.flights.map { it.copy(source = "OGN") })
        assertTrue(BackupValidation.validate(ogn).isEmpty())
    }

    @Test fun theOldJsonVersionsAreRefusedWithTheWayBack() {
        for (v in 1..2) {
            val old = BackupCodec.encode(BackupTestData.file()).replace(current, "\"format_version\": $v")
            assertEquals(
                "This backup is a .json file from an older version of SoarLog. To use it, install SoarLog $LAST_JSON_BACKUP_APP, " +
                    "restore the backup there, then update the app.",
                refused(old),
            )
        }
    }

    @Test fun exportTimeIsIgnoredWhenComparing() {
        val a = BackupCodec.encode(BackupTestData.file())
        val b = BackupCodec.encode(BackupTestData.file().copy(exportedAt = T1))
        assertEquals(BackupCodec.withoutExportTime(a), BackupCodec.withoutExportTime(b))
    }
}
