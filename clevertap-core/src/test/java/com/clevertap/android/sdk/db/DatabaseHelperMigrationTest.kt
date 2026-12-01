package com.clevertap.android.sdk.db

import android.database.sqlite.SQLiteDatabase
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.db.Table.INBOX_MESSAGES
import com.clevertap.android.shared.test.BaseTestCase
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatabaseHelperMigrationTest : BaseTestCase() {

    private val dbName = "migration_test_db"
    private lateinit var dbHelper: DatabaseHelper

    @After
    fun cleanup() {
        if (this::dbHelper.isInitialized) {
            dbHelper.deleteDatabase()
        } else {
            // seeded but never opened via DatabaseHelper — wipe the raw file
            appCtx.deleteDatabase(dbName)
        }
    }

    /**
     * Seed a database file that mimics the schema a SDK ≤ 8.1.0 user would have on disk — version 6, the v6
     * inboxMessages schema (no `source` column), and no pending-action tables.
     */
    private fun seedV6Database(): SQLiteDatabase {
        val path = appCtx.getDatabasePath(dbName)
        path.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(path, null)
        db.version = 6
        db.execSQL(
            """
            CREATE TABLE ${INBOX_MESSAGES.tableName} (
                ${Column.ID} STRING NOT NULL,
                ${Column.DATA} TEXT NOT NULL,
                ${Column.WZRKPARAMS} TEXT NOT NULL,
                ${Column.CAMPAIGN} STRING NOT NULL,
                ${Column.TAGS} TEXT NOT NULL,
                ${Column.IS_READ} INTEGER NOT NULL DEFAULT 0,
                ${Column.EXPIRES} INTEGER NOT NULL,
                ${Column.CREATED_AT} INTEGER NOT NULL,
                ${Column.USER_ID} STRING NOT NULL
            );
            """
                .trimIndent(),
        )
        return db
    }

    @Test
    fun `upgrade from v6 adds source column with V1 default and preserves existing rows`() {
        val seed = seedV6Database()
        seed.execSQL(
            "INSERT INTO ${INBOX_MESSAGES.tableName} " +
                "(${Column.ID}, ${Column.DATA}, ${Column.WZRKPARAMS}, ${Column.CAMPAIGN}, " +
                " ${Column.TAGS}, ${Column.IS_READ}, ${Column.EXPIRES}, ${Column.CREATED_AT}, " +
                " ${Column.USER_ID}) " +
                "VALUES ('m1', '{}', '{}', 'cp1', '', 0, 0, 0, 'user1');",
        )
        seed.close()

        val config = CleverTapInstanceConfig.createInstance(appCtx, "acc-1", "token")!!
        dbHelper = DatabaseHelper(appCtx, config.accountId, dbName, config.logger)

        // Opening a writable connection forces onUpgrade(6, 7).
        dbHelper.readableDatabase.use { upgraded ->
            val cursor =
                upgraded.rawQuery(
                    "SELECT ${Column.ID}, ${Column.SOURCE} FROM ${INBOX_MESSAGES.tableName};",
                    null,
                )
            cursor.use {
                assertTrue(it.moveToFirst())
                assertEquals("m1", it.getString(0))
                assertEquals("V1", it.getString(1))
            }
        }
    }

    @Test
    fun `upgrade from v6 creates pending-action tables`() {
        seedV6Database().close()

        val config = CleverTapInstanceConfig.createInstance(appCtx, "acc-1", "token")!!
        dbHelper = DatabaseHelper(appCtx, config.accountId, dbName, config.logger)

        dbHelper.readableDatabase.use { upgraded ->
            val names =
                listOf(
                    Table.INBOX_PENDING_DELETES.tableName,
                    Table.INBOX_PENDING_READS.tableName,
                    // v6 -> v8 runs every later step too.
                    Table.DISPLAYED_INAPP.tableName,
                )
            for (name in names) {
                val c =
                    upgraded.rawQuery(
                        "SELECT name FROM sqlite_master WHERE type='table' AND name=?;",
                        arrayOf(name),
                    )
                c.use { assertTrue(it.moveToFirst(), "Table $name should exist after V7 migration") }
            }
        }
    }

    /**
     * Seed a database file at version 7 (core 8.2.0 to 8.5.0). Only the version matters: the 7 -> 8 step adds one table
     * and touches nothing else.
     */
    private fun seedV7Database(): SQLiteDatabase {
        val path = appCtx.getDatabasePath(dbName)
        path.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(path, null)
        db.version = 7
        return db
    }

    private fun SQLiteDatabase.hasTable(name: String): Boolean =
        rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?;", arrayOf(name)).use {
            it.moveToFirst()
        }

    @Test
    fun `upgrade from v7 creates pushPreviews table`() {
        seedV7Database().close()

        val config = CleverTapInstanceConfig.createInstance(appCtx, "acc-1", "token")!!
        dbHelper = DatabaseHelper(appCtx, config.accountId, dbName, config.logger)

        dbHelper.readableDatabase.use { upgraded ->
            assertTrue(upgraded.hasTable(Table.PUSH_PREVIEWS.tableName), "pushPreviews must exist after V8 migration")
            assertEquals(8, upgraded.version)
        }
    }

    @Test
    fun `upgrade from v6 also creates pushPreviews table`() {
        seedV6Database().close()

        val config = CleverTapInstanceConfig.createInstance(appCtx, "acc-1", "token")!!
        dbHelper = DatabaseHelper(appCtx, config.accountId, dbName, config.logger)

        dbHelper.readableDatabase.use { upgraded ->
            assertTrue(
                upgraded.hasTable(Table.PUSH_PREVIEWS.tableName),
                "pushPreviews must exist after V6 -> V8 migration",
            )
        }
    }

    @Test
    fun `fresh install creates pushPreviews with a unique preview key`() {
        val config = CleverTapInstanceConfig.createInstance(appCtx, "acc-1", "token")!!
        dbHelper = DatabaseHelper(appCtx, config.accountId, dbName, config.logger)

        dbHelper.writableDatabase.use { db ->
            assertTrue(db.hasTable(Table.PUSH_PREVIEWS.tableName))
            val row =
                android.content.ContentValues().apply {
                    put(Column.PREVIEW_KEY, "k1")
                    put(Column.DATA, "{}")
                    put(Column.EXPIRES, 1L)
                    put(Column.CREATED_AT, 1L)
                }
            assertTrue(
                db.insertWithOnConflict(Table.PUSH_PREVIEWS.tableName, null, row, SQLiteDatabase.CONFLICT_IGNORE) >= 0,
            )
            // Second insert with the same key is ignored, proving the UNIQUE constraint is in place.
            assertEquals(
                -1L,
                db.insertWithOnConflict(Table.PUSH_PREVIEWS.tableName, null, row, SQLiteDatabase.CONFLICT_IGNORE),
            )
        }
    }

    @Test
    fun `fresh install creates inboxMessages with source column already present`() {
        val config = CleverTapInstanceConfig.createInstance(appCtx, "acc-1", "token")!!
        dbHelper = DatabaseHelper(appCtx, config.accountId, dbName, config.logger)

        dbHelper.readableDatabase.use { db ->
            val c = db.rawQuery("PRAGMA table_info(${INBOX_MESSAGES.tableName});", null)
            val columnNames = mutableListOf<String>()
            c.use {
                val nameIndex = it.getColumnIndexOrThrow("name")
                while (it.moveToNext()) columnNames.add(it.getString(nameIndex))
            }
            assertTrue(
                Column.SOURCE in columnNames,
                "source column must exist on fresh install",
            )
        }
    }

    @Test
    fun `upgrade from v7 creates the displayed in-app table and keeps existing rows`() {
        val path = appCtx.getDatabasePath(dbName)
        path.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { seed ->
            seed.version = 7
            seed.execSQL(
                "CREATE TABLE ${Table.EVENTS.tableName} (" +
                    "${Column.ID} INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "${Column.DATA} STRING NOT NULL, ${Column.CREATED_AT} INTEGER NOT NULL);",
            )
            seed.execSQL(
                "INSERT INTO ${Table.EVENTS.tableName} (${Column.DATA}, ${Column.CREATED_AT}) VALUES ('{}', 1);",
            )
        }

        val config = CleverTapInstanceConfig.createInstance(appCtx, "acc-1", "token")!!
        dbHelper = DatabaseHelper(appCtx, config.accountId, dbName, config.logger)

        // Opening a connection forces onUpgrade(7, 8).
        dbHelper.readableDatabase.use { upgraded ->
            assertEquals(8, upgraded.version)
            upgraded
                .rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name=?;",
                    arrayOf(Table.DISPLAYED_INAPP.tableName),
                )
                .use { assertTrue(it.moveToFirst(), "displayed in-app table should exist after V8 migration") }
            assertEquals(
                listOf(Column.INAPP_ID, Column.DATA, Column.TTL, Column.CREATED_AT),
                columnNames(upgraded, Table.DISPLAYED_INAPP.tableName),
            )
            upgraded.rawQuery("SELECT count(*) FROM ${Table.EVENTS.tableName};", null).use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
        }
    }

    @Test
    fun `fresh install creates the displayed in-app table`() {
        val config = CleverTapInstanceConfig.createInstance(appCtx, "acc-1", "token")!!
        dbHelper = DatabaseHelper(appCtx, config.accountId, dbName, config.logger)

        dbHelper.readableDatabase.use { db ->
            db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name=?;",
                    arrayOf(Table.DISPLAYED_INAPP.tableName),
                )
                .use { assertTrue(it.moveToFirst(), "displayed in-app table must exist on fresh install") }
            assertEquals(
                listOf(Column.INAPP_ID, Column.DATA, Column.TTL, Column.CREATED_AT),
                columnNames(db, Table.DISPLAYED_INAPP.tableName),
            )
        }
    }

    private fun columnNames(db: SQLiteDatabase, table: String): List<String> =
        db.rawQuery("PRAGMA table_info($table);", null).use { cursor ->
            generateSequence {
                if (cursor.moveToNext()) cursor.getString(cursor.getColumnIndexOrThrow("name")) else null
            }
                .toList()
        }
}
