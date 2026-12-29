package io.github.jgfyyvzss.soarlog.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.jgfyyvzss.soarlog.core.Keys
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Every released schema version must migrate to the current one with data intact. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), LogbookDatabase::class.java)

    private val aero = Keys.seededLaunchTypeId("Aero")

    /**
     * A version 1 database as the app created it, including the partial indexes, triggers and seeds. The rows go in
     * before the triggers: today's triggers check columns a version 1 table does not have yet, such as
     * release_height, and SQLite only notices that when a trigger fires.
     */
    private fun createVersion1() {
        helper.createDatabase(dbName, 1).apply {
            SchemaSql.seed(::execSQL)
            execSQL("INSERT INTO club (id, name, name_key, updated_at) VALUES ('c1', 'MBGC', 'mbgc', 1)")
            execSQL(
                "INSERT INTO airfield (id, name, name_key, latitude, longitude, incomplete, archived, updated_at) " +
                    "VALUES ('a1', 'YMBT', 'ymbt', -36.73, 147.17, 0, 0, 1)",
            )
            execSQL("INSERT INTO airfield_club (airfield_id, club_id) VALUES ('a1', 'c1')")
            execSQL(
                "INSERT INTO glider (id, registration, registration_key, type, incomplete, archived, updated_at) " +
                    "VALUES ('g1', 'FQM', 'fqm', 'Hornet', 0, 0, 1)",
            )
            execSQL(
                "INSERT INTO flight (id, log_no, date, duration_minutes, glider_id, airfield_id, club_id, launch_type_id, " +
                    "role, pic_name, source, updated_at) VALUES ('f1', 340, '2026-10-17', 271, 'g1', 'a1', 'c1', '$aero', " +
                    "'PIC', 'Pat', 'MANUAL', 1)",
            )
            // Only the partial indexes version 1 had: the airfield code index (schema 5) needs a column this table
            // lacks, and unlike a trigger an index fails as soon as it is created. Until 2026-12-06 this called
            // SchemaSql.createExtras, so every test built on version 1 had failed since schema 5 (OGN, 2026-11-10).
            SchemaSql.partialUniqueIndexes.filterNot { "live_airfield_code" in it }.forEach(::execSQL)
            SchemaSql.triggers.forEach(::execSQL)
            close()
        }
    }

    /** A version 5 database with one flight, its partial indexes and seeds; its triggers were the version 5 ones, dropped by the migration. */
    private fun createVersion5() {
        helper.createDatabase(dbName, 5).apply {
            SchemaSql.seed(::execSQL)
            execSQL(
                "INSERT INTO airfield (id, name, name_key, latitude, longitude, incomplete, archived, updated_at, code) " +
                    "VALUES ('a1', 'YMBT', 'ymbt', -36.73, 147.17, 0, 0, 1, 'YMBT')",
            )
            execSQL(
                "INSERT INTO glider (id, registration, registration_key, type, incomplete, archived, updated_at) " +
                    "VALUES ('g1', 'FQM', 'fqm', 'Hornet', 0, 0, 1)",
            )
            execSQL(
                "INSERT INTO flight (id, log_no, date, duration_minutes, glider_id, airfield_id, launch_type_id, " +
                    "role, pic_name, launch_time, landing_time, source, updated_at) VALUES ('f1', 340, '2026-10-17', 271, 'g1', 'a1', " +
                    "'$aero', 'PIC', 'Pat', '13:05', '17:36', 'OGN', 1)",
            )
            SchemaSql.partialUniqueIndexes.forEach(::execSQL)
            close()
        }
    }

    @Test fun migrate5To6AddsReleaseHeightAndItsCheck() = runTest {
        createVersion5()
        val db = helper.runMigrationsAndValidate(dbName, 6, true, MIGRATION_5_6)
        db.query("SELECT log_no, launch_time, source, release_height FROM flight WHERE id = 'f1'").use {
            it.moveToFirst()
            assertEquals(340, it.getInt(0))
            assertEquals("13:05", it.getString(1))
            assertEquals("OGN", it.getString(2))
            assertTrue("an existing flight has no release height", it.isNull(3))
        }
        db.close()

        // Room opens it and recreates the triggers, which now check the release height.
        val room = openWithRoom()
        try {
            val w = room.openHelper.writableDatabase
            w.query("SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name LIKE 'live_%'").use {
                it.moveToFirst()
                assertEquals(SchemaSql.partialIndexNames.size, it.getInt(0))
            }
            w.execSQL("UPDATE flight SET release_height = 2000 WHERE id = 'f1'")
            w.execSQL("UPDATE flight SET release_height = 0 WHERE id = 'f1'")
            assertEquals(0, room.flightDao().get("f1")?.releaseHeight)
            try {
                w.execSQL("UPDATE flight SET release_height = 100000 WHERE id = 'f1'")
                fail("expected the trigger to reject a release height over 99999")
            } catch (e: android.database.sqlite.SQLiteException) {
            }
        } finally {
            room.close()
        }
    }

    /** A version 6 database is a version 5 one with the release height; its MUTUAL_PIC balance, which version 6 did not seed, is removed. */
    @Test fun migrate6To7AddsP2AndTheMutualPicRole() = runTest {
        createVersion5()
        helper.runMigrationsAndValidate(dbName, 6, true, MIGRATION_5_6).apply {
            execSQL("DELETE FROM opening_balance WHERE role = 'MUTUAL_PIC'")
            execSQL("UPDATE opening_balance SET minutes = 60, flights = 2 WHERE role = 'MUTUAL'")
            execSQL("UPDATE flight SET role = 'MUTUAL', witness_seal = 'seal' WHERE id = 'f1'")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 7, true, MIGRATION_6_7)
        db.query("SELECT role, pic_name, witness_seal, updated_at, p2_name FROM flight WHERE id = 'f1'").use {
            it.moveToFirst()
            assertEquals("MUTUAL", it.getString(0))
            assertEquals("Pat", it.getString(1))
            assertEquals("seal", it.getString(2))
            assertEquals(1, it.getInt(3))
            assertTrue("an existing flight has no P2", it.isNull(4))
        }
        db.query("SELECT minutes, flights FROM opening_balance WHERE role IN ('MUTUAL', 'MUTUAL_PIC') ORDER BY role").use {
            it.moveToFirst()
            assertEquals("the Mutual balance stays", listOf(60, 2), listOf(it.getInt(0), it.getInt(1)))
            it.moveToNext()
            assertEquals("the new one is zero", listOf(0, 0), listOf(it.getInt(0), it.getInt(1)))
        }
        db.close()

        // Room opens it and recreates the triggers, which now accept the new role and still refuse an unknown one.
        val room = openWithRoom()
        try {
            val w = room.openHelper.writableDatabase
            w.execSQL("UPDATE flight SET role = 'MUTUAL_PIC', p2_name = 'Sam' WHERE id = 'f1'")
            assertEquals("Sam", room.flightDao().get("f1")?.p2Name)
            try {
                w.execSQL("UPDATE flight SET role = 'DUAL' WHERE id = 'f1'")
                fail("expected the trigger to reject an unknown role")
            } catch (e: android.database.sqlite.SQLiteException) {
            }
        } finally {
            room.close()
        }
    }

    @Test fun migrate1To2KeepsDataAndPassesValidation() {
        createVersion1()
        val db = helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2)

        db.query("SELECT name, default_club_id, default_launch_type_id FROM airfield WHERE id = 'a1'").use {
            it.moveToFirst()
            assertEquals("YMBT", it.getString(0))
            assertNull(it.getString(1))
            assertNull(it.getString(2))
        }
        db.query("SELECT log_no, duration_minutes FROM flight WHERE id = 'f1'").use {
            it.moveToFirst()
            assertEquals(340, it.getInt(0))
            assertEquals(271, it.getInt(1))
        }
        // The triggers survive; the partial indexes are dropped for validation and recreated on open.
        db.query("SELECT COUNT(*) FROM sqlite_master WHERE type = 'trigger' AND name LIKE 'flight_check_%'").use {
            it.moveToFirst()
            assertEquals(SchemaSql.triggers.size, it.getInt(0))
        }
        db.close()
    }

    @Test fun partialIndexesAreRecreatedWhenRoomOpensTheMigratedDatabase() = runTest {
        createVersion1()
        helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2).close()
        helper.runMigrationsAndValidate(dbName, 3, true, MIGRATION_2_3).close()
        val room = openWithRoom()
        try {
            val db = room.openHelper.writableDatabase
            db.query("SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name LIKE 'live_%'").use {
                it.moveToFirst()
                assertEquals(SchemaSql.partialIndexNames.size, it.getInt(0))
            }
            try {
                db.execSQL(
                    "INSERT INTO glider (id, registration, registration_key, type, incomplete, archived, updated_at) " +
                        "VALUES ('g2', 'fqm', 'fqm', '', 1, 0, 1)",
                )
                fail("expected the recreated unique index to reject a duplicate registration")
            } catch (e: android.database.sqlite.SQLiteConstraintException) {
            }
        } finally {
            room.close()
        }
    }

    @Test fun migrate2To3AddsWitnessSignoffAndKeepsFlights() = runTest {
        createVersion1()
        helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2).close()
        val db = helper.runMigrationsAndValidate(dbName, 3, true, MIGRATION_2_3)
        db.query("SELECT log_no, witness_signoff_id, witness_seal FROM flight WHERE id = 'f1'").use {
            it.moveToFirst()
            assertEquals(340, it.getInt(0))
            assertNull(it.getString(1))
            assertNull(it.getString(2))
        }
        db.query("SELECT COUNT(*) FROM witness_signoff").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
        db.close()

        // Room opens it, recreates the partial indexes, and the new foreign key holds.
        val room = openWithRoom()
        try {
            room.openHelper.writableDatabase.query("SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name LIKE 'live_%'").use {
                it.moveToFirst()
                assertEquals(SchemaSql.partialIndexNames.size, it.getInt(0))
            }
            try {
                room.openHelper.writableDatabase.execSQL("UPDATE flight SET witness_signoff_id = 'missing' WHERE id = 'f1'")
                fail("expected a foreign key failure")
            } catch (e: android.database.sqlite.SQLiteConstraintException) {
            }
        } finally {
            room.close()
        }
    }

    private fun openWithRoom(): LogbookDatabase =
        Room.databaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, LogbookDatabase::class.java, dbName)
            .addMigrations(*ALL_MIGRATIONS)
            .addCallback(LogbookDatabase.CreateCallback)
            .build()

    @Test fun migratedDatabaseOpensWithRoomAndEnforcesNewForeignKeys() = runTest {
        createVersion1()
        helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2).close()
        helper.runMigrationsAndValidate(dbName, 3, true, MIGRATION_2_3).close()

        val room = openWithRoom()
        try {
            val repo = LogbookRepository(room)
            val saved = repo.saveAirfield(
                "a1", "YMBT", -36.73, 147.17, null, null, listOf("c1"), archived = false,
                defaultClubId = "c1", defaultLaunchTypeId = Keys.seededLaunchTypeId("Winch"),
            )
            assertEquals(SaveResult.Saved("a1"), saved)
            val a = repo.airfield("a1")!!
            assertEquals("c1", a.defaultClubId)
            assertEquals(Keys.seededLaunchTypeId("Winch"), a.defaultLaunchTypeId)
            assertEquals(1, room.flightDao().liveHolderOf(340)?.let { 1 } ?: 0)

            try {
                room.openHelper.writableDatabase.execSQL("UPDATE airfield SET default_launch_type_id = 'missing' WHERE id = 'a1'")
                fail("expected a foreign key failure")
            } catch (e: android.database.sqlite.SQLiteConstraintException) {
            }
        } finally {
            room.close()
        }
    }
}
