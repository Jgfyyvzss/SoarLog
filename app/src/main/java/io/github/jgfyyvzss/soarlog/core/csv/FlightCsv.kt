package io.github.jgfyyvzss.soarlog.core.csv

import io.github.jgfyyvzss.soarlog.core.ClockTime
import io.github.jgfyyvzss.soarlog.core.Durations
import io.github.jgfyyvzss.soarlog.core.Keys
import io.github.jgfyyvzss.soarlog.core.ReleaseHeight
import io.github.jgfyyvzss.soarlog.core.Msg
import io.github.jgfyyvzss.soarlog.core.MsgKey
import io.github.jgfyyvzss.soarlog.core.PicName
import io.github.jgfyyvzss.soarlog.core.msg
import io.github.jgfyyvzss.soarlog.core.Role
import java.time.LocalDate

/** Names already in the logbook, for matching imported rows. Keys come from [Keys]. */
data class KnownNames(
    val gliderKeys: Set<String> = emptySet(),
    val airfieldKeys: Set<String> = emptySet(),
    /** Launch type name key to id, archived types included. */
    val launchTypes: Map<String, String> = emptyMap(),
    val launchTypeNames: List<String> = emptyList(),
    val liveLogNumbers: Set<Int> = emptySet(),
    /** The logbook owner's name from the pilot profile, or blank; rows naming the owner as the other pilot are warned about. */
    val profileName: String = "",
)

/** One valid flights.csv row, with names as written and not yet resolved to records. */
data class ParsedFlight(
    val row: Int,
    val logNo: Int?,
    val date: LocalDate,
    val durationMinutes: Int,
    val glider: String,
    val airfield: String,
    val club: String?,
    /** Null when the cell was blank and the import's default launch type applies. */
    val launchTypeId: String?,
    val role: Role,
    /** Null when blank on a PIC, Instructor or Coach row, so the profile name applies. */
    val pic: String?,
    /** Null when blank, or on a role without a P2. */
    val p2: String?,
    val launchTime: ClockTime?,
    val landingTime: ClockTime?,
    val landingAirfield: String?,
    val landingPlace: String?,
    /** The release height as written, or null for a blank cell. */
    val releaseHeight: Int?,
    val notes: String?,
)

/** What to do with rows whose log number is held by a live flight. */
enum class ExistingRows { SKIP, OVERWRITE }

/** The checked flights file, and what the confirmation screen must still ask. */
data class FlightImport(
    val flights: List<ParsedFlight>,
    val errors: List<CsvError>,
    val warnings: List<Msg>,
    /** Glider and airfield names with no match, by key, with the spelling first seen. */
    val unmatchedGliders: Map<String, String>,
    val unmatchedAirfields: Map<String, String>,
    val rowsNeedingLaunchType: Int,
    val needsNumbering: Boolean,
    val rowsNeedingProfileName: Int,
    /** Log numbers in the file that live flights already hold; empty without a log_no column. */
    val existingLogNos: Set<Int> = emptySet(),
    /** The known columns the file has, so an overwrite keeps the values of those it leaves out. */
    val columns: Set<String> = emptySet(),
) {
    fun matches(f: ParsedFlight) = f.logNo != null && f.logNo in existingLogNos

    /** The rows imported with [choice]: every row, or only the new ones for Skip existing. */
    fun rowsFor(choice: ExistingRows?): List<ParsedFlight> =
        if (choice == ExistingRows.OVERWRITE) flights else flights.filter { !matches(it) }

    /** An overwrite keeps a value whose column is missing, so only rows that will set it need a default. */
    private fun setsColumn(f: ParsedFlight, column: String, choice: ExistingRows?) =
        if (matches(f)) choice == ExistingRows.OVERWRITE && column in columns else true

    fun launchTypeNeeded(choice: ExistingRows?) = flights.count { it.launchTypeId == null && setsColumn(it, "launch_type", choice) }
    fun profileNameNeeded(choice: ExistingRows?) = flights.count { it.pic == null && setsColumn(it, "pic", choice) }

    /** The unmatched names used by the rows that [choice] imports, so Skip existing creates no stray stubs. */
    fun unmatchedGlidersFor(choice: ExistingRows?) =
        rowsFor(choice).map { Keys.registrationKey(it.glider) }.toSet().let { used -> unmatchedGliders.filterKeys { it in used } }
    fun unmatchedAirfieldsFor(choice: ExistingRows?) =
        rowsFor(choice).flatMap { listOfNotNull(it.airfield, it.landingAirfield) }.map(Keys::nameKey).toSet()
            .let { used -> unmatchedAirfields.filterKeys { it in used } }
}

/** flights.csv from Appendix C. */
object FlightCsv {
    val exportColumns = listOf(
        "log_no", "date", "glider", "airfield", "club", "launch_type", "role", "pic", "p2", "duration",
        "launch_time", "landing_time", "landing_airfield", "landing_place", "release_height", "notes",
    )
    /**
     * Read-only witness columns, exported while the Witness sign-off Setting is on: the witness (name, and the
     * number in brackets) and the signing date, for flights whose seal still matches. Import ignores them without a
     * warning and never creates a witness mark, so a spreadsheet cannot be used to witness a flight.
     */
    val witnessColumns = listOf("witnessed_by", "witnessed_on")
    private val required = listOf("date", "glider", "duration", "airfield", "role")
    const val MAX_ERRORS = 200

    /** One exported row, already turned into names and text. */
    data class ExportRow(
        val logNo: Int, val date: String, val glider: String, val airfield: String, val club: String?, val launchType: String,
        val role: String, val pic: String, val p2: String?, val durationMinutes: Int, val launchTime: String?, val landingTime: String?,
        val landingAirfield: String?, val landingPlace: String?, val releaseHeight: Int?, val notes: String?,
        val witnessedBy: String? = null, val witnessedOn: String? = null,
    )

    /** With [witness], the two [witnessColumns] follow the others. */
    fun export(rows: List<ExportRow>, witness: Boolean = false): String = Csv.file(
        if (witness) exportColumns + witnessColumns else exportColumns,
        rows.map {
            listOf(
                it.logNo.toString(), it.date, it.glider, it.airfield, it.club.orEmpty(), it.launchType, it.role, it.pic, it.p2.orEmpty(),
                Durations.formatHm(it.durationMinutes), it.launchTime.orEmpty(), it.landingTime.orEmpty(),
                it.landingAirfield.orEmpty(), it.landingPlace.orEmpty(), it.releaseHeight?.toString().orEmpty(), it.notes.orEmpty(),
            ) + if (witness) listOf(it.witnessedBy.orEmpty(), it.witnessedOn.orEmpty()) else emptyList()
        },
    )

    /** The witnessed_by cell: the name, then the number in brackets when there is one. */
    fun witnessedBy(name: String, identifier: String?): String = if (identifier.isNullOrBlank()) name else "$name ($identifier)"

    /** Checks the whole file. Nothing may be imported while [FlightImport.errors] is not empty. */
    fun parse(text: String, known: KnownNames): FlightImport {
        // The witness columns are known, so they raise no unused-column warning, but nothing reads them.
        val table = CsvTable.read(text, (exportColumns + witnessColumns).toSet())
            ?: return FlightImport(emptyList(), listOf(CsvError(1, null, null, msg(MsgKey.CSV_EXPECT_HEADER))), emptyList(), emptyMap(), emptyMap(), 0, false, 0)
        val errors = mutableListOf<CsvError>()
        required.filter { !table.has(it) }.forEach { errors += CsvError(1, it, null, msg(MsgKey.CSV_EXPECT_COLUMN, it)) }
        if (errors.isNotEmpty()) return FlightImport(emptyList(), errors, emptyList(), emptyMap(), emptyMap(), 0, false, 0)

        val warnings = table.unknownColumns.mapTo(mutableListOf()) { msg(MsgKey.CSV_UNUSED_COLUMN, it) }
        val hasLogNo = table.has("log_no")
        val columns = exportColumns.filter { table.has(it) }.toSet()
        val existing = mutableSetOf<Int>()
        val flights = mutableListOf<ParsedFlight>()
        val unmatchedGliders = linkedMapOf<String, String>()
        val unmatchedAirfields = linkedMapOf<String, String>()
        val seenLogNos = mutableMapOf<Int, Int>()
        var needLaunchType = 0
        var needProfile = 0
        var blankP2 = 0
        var ownerP2 = 0
        var ownerPic = 0
        val launchTypeList = known.launchTypeNames.joinToString(", ")

        for (r in table.rows) {
            val before = errors.size
            fun err(column: String, found: String, expected: Msg) { errors += CsvError(r.number, column, found, expected) }

            val logNo = if (!hasLogNo) null else r["log_no"].let { cell ->
                val n = cell.toIntOrNull()
                when {
                    n == null || n <= 0 -> { err("log_no", cell, msg(MsgKey.CSV_EXPECT_POSITIVE)); null }
                    n in seenLogNos -> { err("log_no", cell, msg(MsgKey.CSV_EXPECT_LOG_NO_UNIQUE, seenLogNos[n])); null }
                    // A number a live flight holds is not an error: the screen offers Skip existing or Overwrite.
                    else -> { seenLogNos[n] = r.number; if (n in known.liveLogNumbers) existing += n; n }
                }
            }
            val date = r["date"].let { cell -> runCatching { LocalDate.parse(cell) }.getOrNull() ?: run { err("date", cell, msg(MsgKey.CSV_EXPECT_DATE)); null } }
            val duration = r["duration"].let { cell ->
                val m = if (cell.contains(':')) Durations.parseHm(cell) else cell.toIntOrNull()
                when {
                    m == null -> { err("duration", cell, msg(MsgKey.CSV_EXPECT_DURATION)); null }
                    !Durations.isValidFlightDuration(m) -> { err("duration", cell, msg(MsgKey.CSV_EXPECT_DURATION_RANGE)); null }
                    else -> m
                }
            }
            val glider = r["glider"].also { if (it.isEmpty()) err("glider", it, msg(MsgKey.CSV_EXPECT_REGISTRATION)) }
            val airfield = r["airfield"].also { if (it.isEmpty()) err("airfield", it, msg(MsgKey.CSV_EXPECT_AIRFIELD)) }
            val role = r["role"].let { cell ->
                Role.entries.firstOrNull { it.name.equals(cell, ignoreCase = true) }
                    ?: run { err("role", cell, msg(MsgKey.CSV_EXPECT_ROLE)); null }
            }
            val launchTypeCell = r["launch_type"]
            val launchTypeId = if (launchTypeCell.isEmpty()) null else known.launchTypes[Keys.nameKey(launchTypeCell)]
                ?: run { err("launch_type", launchTypeCell, msg(MsgKey.CSV_EXPECT_LAUNCH_TYPE, launchTypeList)); null }
            val pic = r["pic"].ifEmpty { null }
            // Overwriting with no pic column keeps the flight's own pilot in command, so only a written blank fails.
            val keepsPic = logNo != null && logNo in known.liveLogNumbers && !table.has("pic")
            if (pic == null && role != null && role.picIsSomeoneElse && !keepsPic) err("pic", "", msg(MsgKey.CSV_EXPECT_PIC, role.name))
            // The owner is always aboard, so their own name as P2 on a role without one says nothing and is dropped.
            val p2Cell = r["p2"].ifEmpty { null }
            val p2 = p2Cell?.takeIf { role?.hasP2 == true }
            if (p2Cell != null && role != null && !role.hasP2 && !PicName.isOwner(p2Cell, known.profileName)) {
                err("p2", p2Cell, msg(MsgKey.CSV_EXPECT_NO_P2, role.name))
            }
            val launch = r["launch_time"].let { cell ->
                if (cell.isEmpty()) null else ClockTime.parse(cell) ?: run { err("launch_time", cell, msg(MsgKey.CSV_EXPECT_TIME)); null }
            }
            val landing = r["landing_time"].let { cell ->
                if (cell.isEmpty()) null else ClockTime.parse(cell) ?: run { err("landing_time", cell, msg(MsgKey.CSV_EXPECT_TIME)); null }
            }
            if (launch != null && landing != null && ClockTime.minutesBetween(launch, landing) == null) {
                err("landing_time", r["landing_time"], msg(MsgKey.CSV_EXPECT_AFTER_LAUNCH, r["launch_time"]))
            }
            val landingAirfield = r["landing_airfield"].ifEmpty { null }
            val landingPlace = r["landing_place"].ifEmpty { null }
            if (landingAirfield != null && landingPlace != null) {
                err("landing_place", landingPlace, msg(MsgKey.CSV_EXPECT_ONE_LANDING))
            }
            val releaseHeight = r["release_height"].let { cell ->
                if (cell.isEmpty()) null
                else ReleaseHeight.parse(cell) ?: run { err("release_height", cell, msg(MsgKey.CSV_EXPECT_RELEASE_HEIGHT)); null }
            }

            if (errors.size > before) continue
            if (launchTypeCell.isEmpty()) needLaunchType++
            if (pic == null) needProfile++
            if (pic != null && role!!.picIsSomeoneElse && PicName.isOwner(pic, known.profileName)) ownerPic++
            // Overwriting with no p2 column keeps the flight's own P2, so such a row is not counted as blank.
            val keepsP2 = logNo != null && logNo in existing && !table.has("p2")
            if (role!!.hasP2 && p2 == null && !keepsP2) blankP2++
            if (p2 != null && PicName.isOwner(p2, known.profileName)) ownerP2++
            if (Keys.registrationKey(glider) !in known.gliderKeys) unmatchedGliders.putIfAbsent(Keys.registrationKey(glider), glider)
            listOfNotNull(airfield, landingAirfield).forEach { a ->
                if (Keys.nameKey(a) !in known.airfieldKeys) unmatchedAirfields.putIfAbsent(Keys.nameKey(a), a)
            }
            flights += ParsedFlight(
                r.number, logNo, date!!, duration!!, glider, airfield, r["club"].ifEmpty { null }, launchTypeId, role, pic, p2,
                launch, landing, landingAirfield, landingPlace, releaseHeight, r["notes"].ifEmpty { null },
            )
        }
        if (ownerPic > 0) warnings += msg(MsgKey.CSV_PIC_IS_OWNER, ownerPic)
        if (blankP2 > 0) warnings += msg(MsgKey.CSV_P2_BLANK, blankP2)
        if (ownerP2 > 0) warnings += msg(MsgKey.CSV_P2_IS_OWNER, ownerP2)
        if (table.rows.isEmpty()) errors += CsvError(2, null, null, msg(MsgKey.CSV_EXPECT_FLIGHT_ROW))
        return FlightImport(
            flights, errors, warnings, unmatchedGliders, unmatchedAirfields, needLaunchType, !hasLogNo, needProfile,
            existingLogNos = existing, columns = columns,
        )
    }
}
