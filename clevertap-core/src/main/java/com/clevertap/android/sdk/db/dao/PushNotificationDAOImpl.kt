package com.clevertap.android.sdk.db.dao

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteException
import androidx.annotation.RestrictTo
import androidx.annotation.WorkerThread
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.db.Column
import com.clevertap.android.sdk.db.DBAdapter.Companion.NOT_ENOUGH_SPACE_LOG
import com.clevertap.android.sdk.db.DatabaseHelper
import com.clevertap.android.sdk.db.Table.PUSH_NOTIFICATIONS
import com.clevertap.android.sdk.utils.Clock

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class PushNotificationDAOImpl(
    private val dbHelper: DatabaseHelper,
    private val logger: ILogger,
    private val clock: Clock = Clock.SYSTEM,
) : PushNotificationDAO {

    @Volatile private var rtlDirtyFlag = true

    @WorkerThread
    override fun storePushNotificationId(id: String, ttlInSeconds: Long) {
        if (!dbHelper.belowMemThreshold()) {
            logger.verbose(NOT_ENOUGH_SPACE_LOG)
            return
        }

        val tableName = PUSH_NOTIFICATIONS.tableName
        val expiresAt =
            if (ttlInSeconds > 0) {
                ttlInSeconds
            } else {
                clock.currentTimeSeconds() + Constants.DEFAULT_PUSH_TTL_SECONDS
            }

        val cv =
            ContentValues().apply {
                put(Column.DATA, id)
                put(Column.CREATED_AT, expiresAt)
                put(Column.IS_READ, 0)
            }

        try {
            dbHelper.writableDatabase.insert(tableName, null, cv)
            rtlDirtyFlag = true
            logger.verbose("Stored PN - $id with TTL - $expiresAt")
        } catch (e: SQLiteException) {
            logger.verbose("Error adding data to table $tableName. Recreating DB", e)
            dbHelper.deleteDatabase()
        }
    }

    @WorkerThread
    override fun fetchPushNotificationIds(): Array<String> {
        if (!rtlDirtyFlag) {
            return emptyArray()
        }

        val tName = PUSH_NOTIFICATIONS.tableName
        val pushIds: MutableList<String> = ArrayList()

        try {
            dbHelper.readableDatabase
                .query(
                    tName,
                    null,
                    "${Column.IS_READ} = 0",
                    null,
                    null,
                    null,
                    null,
                )
                .use { cursor -> collectPushIds(cursor = cursor, pushIds = pushIds) }
        } catch (e: SQLiteException) {
            logger.verbose("Could not fetch records out of database $tName.", e)
        }
        return pushIds.toTypedArray()
    }

    @WorkerThread
    override fun doesPushNotificationIdExist(id: String): Boolean {
        return id == fetchPushNotificationId(id)
    }

    @WorkerThread
    override fun updatePushNotificationIds(ids: Array<String>) {
        if (ids.isEmpty()) {
            return
        }

        if (!dbHelper.belowMemThreshold()) {
            logger.verbose(NOT_ENOUGH_SPACE_LOG)
            return
        }

        val tableName = PUSH_NOTIFICATIONS.tableName
        val cv = ContentValues().apply { put(Column.IS_READ, 1) }
        val idsTemplateGroup = getTemplateMarkersList(ids.size)

        try {
            dbHelper.writableDatabase.update(
                tableName,
                cv,
                "${Column.DATA} IN ($idsTemplateGroup)",
                ids,
            )
            rtlDirtyFlag = false
        } catch (e: SQLiteException) {
            logger.verbose("Error updating data in table $tableName. Recreating DB", e)
            dbHelper.deleteDatabase()
        }
    }

    @WorkerThread
    override fun cleanUpPushNotifications() {
        // Push notifications store future epoch (currentTime + TTL)
        val time = clock.currentTimeSeconds()
        val tName = PUSH_NOTIFICATIONS.tableName

        try {
            dbHelper.writableDatabase.delete(tName, "${Column.CREATED_AT} <= $time", null)
        } catch (e: SQLiteException) {
            logger.verbose("Error removing stale push notification records from $tName. Recreating DB.", e)
            dbHelper.deleteDatabase()
        }
    }

    private fun fetchPushNotificationId(id: String): String {
        val tName = PUSH_NOTIFICATIONS.tableName
        var pushId = ""

        try {
            pushId =
                dbHelper.readableDatabase
                    .query(
                        tName,
                        null,
                        "${Column.DATA} = ?",
                        arrayOf(id),
                        null,
                        null,
                        null,
                    )
                    .use { cursor -> readFirstPushId(cursor = cursor, default = pushId) }
        } catch (e: Exception) {
            logger.verbose("Could not fetch records out of database $tName.", e)
        }
        return pushId
    }

    private fun collectPushIds(cursor: Cursor, pushIds: MutableList<String>) {
        while (cursor.moveToNext()) {
            val data = readPushId(cursor)
            if (data != null) {
                // this case is practically not possible since we have null check in store
                pushIds.add(data)
            }
        }
    }

    private fun readPushId(cursor: Cursor): String? {
        val dataIndex = cursor.getColumnIndex(Column.DATA)
        if (dataIndex < 0) {
            return null
        }
        val data = cursor.getString(dataIndex)
        logger.verbose("Fetching PID - $data")
        return data
    }

    private fun readFirstPushId(cursor: Cursor, default: String): String {
        var pushId = default
        if (cursor.moveToFirst()) {
            pushId = cursor.getString(cursor.getColumnIndexOrThrow(Column.DATA))
        }
        logger.verbose("Fetching PID for check - $pushId")
        return pushId
    }

    private fun getTemplateMarkersList(count: Int): String {
        return buildString {
            if (count > 0) {
                append("?")
                repeat(count - 1) { append(", ?") }
            }
        }
    }
}
