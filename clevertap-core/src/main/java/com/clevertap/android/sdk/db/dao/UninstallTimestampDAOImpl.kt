package com.clevertap.android.sdk.db.dao

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteException
import androidx.annotation.RestrictTo
import androidx.annotation.WorkerThread
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.db.Column
import com.clevertap.android.sdk.db.DBAdapter.Companion.NOT_ENOUGH_SPACE_LOG
import com.clevertap.android.sdk.db.DatabaseHelper
import com.clevertap.android.sdk.db.Table.UNINSTALL_TS
import com.clevertap.android.sdk.utils.Clock

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class UninstallTimestampDAOImpl(
    private val dbHelper: DatabaseHelper,
    private val logger: ILogger,
    private val clock: Clock = Clock.SYSTEM,
) : UninstallTimestampDAO {

    @WorkerThread
    override fun storeUninstallTimestamp() {
        if (!dbHelper.belowMemThreshold()) {
            logger.verbose(NOT_ENOUGH_SPACE_LOG)
            return
        }

        val tableName = UNINSTALL_TS.tableName
        val cv = ContentValues().apply { put(Column.CREATED_AT, clock.currentTimeMillis()) }

        try {
            dbHelper.writableDatabase.insert(tableName, null, cv)
        } catch (e: SQLiteException) {
            logger.verbose("Error adding data to table $tableName. Recreating DB", e)
            dbHelper.deleteDatabase()
        }
    }

    @WorkerThread
    override fun getLastUninstallTimestamp(): Long {
        val tName = UNINSTALL_TS.tableName
        var timestamp: Long = 0

        try {
            timestamp =
                dbHelper.readableDatabase
                    .query(
                        tName,
                        null,
                        null,
                        null,
                        null,
                        null,
                        "${Column.CREATED_AT} DESC",
                        "1",
                    )
                    .use { cursor -> readFirstCreatedAt(cursor = cursor, default = timestamp) }
        } catch (e: Exception) {
            logger.verbose("Could not fetch records out of database $tName.", e)
        }
        return timestamp
    }

    private fun readFirstCreatedAt(cursor: Cursor, default: Long): Long {
        return if (cursor.moveToFirst()) {
            cursor.getLong(cursor.getColumnIndexOrThrow(Column.CREATED_AT))
        } else {
            default
        }
    }
}
