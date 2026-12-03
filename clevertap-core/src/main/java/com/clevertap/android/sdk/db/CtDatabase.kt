package com.clevertap.android.sdk.db

import android.annotation.SuppressLint
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.Constants.COMMAND_ADD
import com.clevertap.android.sdk.Constants.COMMAND_SET
import com.clevertap.android.sdk.Constants.DATE_PREFIX
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.StorageHelper
import com.clevertap.android.sdk.db.Table.EVENTS
import com.clevertap.android.sdk.db.Table.INBOX_MESSAGES
import com.clevertap.android.sdk.db.Table.PROFILE_EVENTS
import com.clevertap.android.sdk.db.Table.PUSH_NOTIFICATIONS
import com.clevertap.android.sdk.db.Table.PUSH_NOTIFICATION_VIEWED
import com.clevertap.android.sdk.db.Table.UNINSTALL_TS
import com.clevertap.android.sdk.db.Table.USER_PROFILES
import java.io.File
import kotlin.math.max
import org.json.JSONException
import org.json.JSONObject

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class DatabaseHelper
internal constructor(
    val context: Context,
    val accountId: String,
    dbName: String?,
    private val logger: ILogger,
) : SQLiteOpenHelper(context, dbName, null, DATABASE_VERSION) {

    companion object {

        private const val DATABASE_VERSION = 8
        private const val DB_LIMIT = 24 * 1024 * 1024 // 24mb
    }

    private val databaseFile: File

    init {
        databaseFile = context.getDatabasePath(dbName)
    }

    override fun onCreate(db: SQLiteDatabase) {
        logger.verbose("Creating CleverTap DB")
        executeStatement(db, CREATE_EVENTS_TABLE)
        executeStatement(db, CREATE_USER_EVENT_LOGS_TABLE)
        executeStatement(db, CREATE_PROFILE_EVENTS_TABLE)
        executeStatement(db, CREATE_USER_PROFILES_TABLE)
        executeStatement(db, CREATE_INBOX_MESSAGES_TABLE)
        executeStatement(db, CREATE_PUSH_NOTIFICATIONS_TABLE)
        executeStatement(db, CREATE_UNINSTALL_TS_TABLE)
        executeStatement(db, CREATE_NOTIFICATION_VIEWED_TABLE)
        executeStatement(db, CREATE_DELAYED_LEGACY_INAPPS_TABLE)
        executeStatement(db, CREATE_INBOX_PENDING_DELETES_TABLE)
        executeStatement(db, CREATE_INBOX_PENDING_READS_TABLE)
        executeStatement(db, CREATE_DISPLAYED_INAPP_TABLE)
        executeStatement(db, CREATE_PUSH_PREVIEWS_TABLE)
        executeStatement(db, EVENTS_TIME_INDEX)
        executeStatement(db, PROFILE_EVENTS_TIME_INDEX)
        executeStatement(db, UNINSTALL_TS_INDEX)
        executeStatement(db, PUSH_NOTIFICATIONS_TIME_INDEX)
        executeStatement(db, INBOX_MESSAGES_COMP_ID_USERID_INDEX)
        executeStatement(db, NOTIFICATION_VIEWED_INDEX)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        logger.verbose("Upgrading CleverTap DB to version $newVersion")
        when (oldVersion) {
            1 -> {
                // For DB Version 2, just adding Push Notifications, Uninstall TS and Inbox Messages tables and related
                // indices and migrating userProfiles table
                executeStatement(db, DROP_TABLE_UNINSTALL_TS)
                executeStatement(db, DROP_TABLE_INBOX_MESSAGES)
                executeStatement(db, DROP_TABLE_PUSH_NOTIFICATION_VIEWED)
                executeStatement(db, CREATE_INBOX_MESSAGES_TABLE)
                executeStatement(db, CREATE_PUSH_NOTIFICATIONS_TABLE)
                executeStatement(db, CREATE_UNINSTALL_TS_TABLE)
                executeStatement(db, CREATE_NOTIFICATION_VIEWED_TABLE)
                executeStatement(db, UNINSTALL_TS_INDEX)
                executeStatement(db, PUSH_NOTIFICATIONS_TIME_INDEX)
                executeStatement(db, INBOX_MESSAGES_COMP_ID_USERID_INDEX)
                executeStatement(db, NOTIFICATION_VIEWED_INDEX)
                migrateUserProfilesTable(db)
            }

            2 -> {
                // For DB Version 3, just adding Push Notification Viewed table and index and migrating userProfiles
                // table
                executeStatement(db, DROP_TABLE_PUSH_NOTIFICATION_VIEWED)
                executeStatement(db, CREATE_NOTIFICATION_VIEWED_TABLE)
                executeStatement(db, NOTIFICATION_VIEWED_INDEX)
                migrateUserProfilesTable(db)
            }

            3 -> {
                // For DB Version 4, just migrate userProfiles table
                migrateUserProfilesTable(db)
            }
        }

        if (oldVersion < 5) {
            executeStatement(db, CREATE_USER_EVENT_LOGS_TABLE) // when app updates [1,2,3,4] to 5
        }
        if (oldVersion < 6) {
            executeStatement(db, CREATE_DELAYED_LEGACY_INAPPS_TABLE)
        }
        if (oldVersion < 7) {
            executeStatement(db, CREATE_INBOX_PENDING_DELETES_TABLE)
            executeStatement(db, CREATE_INBOX_PENDING_READS_TABLE)
            executeStatement(db, ALTER_INBOX_MESSAGES_ADD_SOURCE)
            executeStatement(db, ALTER_INBOX_MESSAGES_ADD_INDEX_STATE)
        }
        if (oldVersion < 8) {
            // Version 8 (core 8.6.0): the full-screen in-app on screen, see SDK-6301.
            executeStatement(db, CREATE_DISPLAYED_INAPP_TABLE)
            // Version 8 (core 8.6.0): trusted copies of Send Test previews, see SDK-6282.
            executeStatement(db, CREATE_PUSH_PREVIEWS_TABLE)
        }
    }

    private fun getDeviceIdForAccountIdFromPrefs(accountId: String): String {
        val baseKey = Constants.DEVICE_ID_TAG + ":" + accountId
        val fallbackKey = Constants.FALLBACK_ID_TAG + ":" + accountId

        return StorageHelper.getString(context, baseKey, null)
            ?: StorageHelper.getString(context, fallbackKey, "").orEmpty()
    }

    /**
     * This function migrates the userProfiles table to a new schema with a composite primary key of _id + deviceId The
     * older schema only had _id as the primary key While migrating, the deviceId is back-filled and also the data
     * string is corrected in format
     *
     * @param db
     */
    private fun migrateUserProfilesTable(db: SQLiteDatabase) {
        executeStatement(db, CREATE_TEMP_USER_PROFILES_TABLE)

        val deviceId = getDeviceIdForAccountIdFromPrefs(accountId)

        // Query to select all data from the old user profiles table
        val selectQuery = "SELECT ${Column.ID}, ${Column.DATA} FROM ${USER_PROFILES.tableName};"
        val cursor = db.rawQuery(selectQuery, null)

        cursor.use {
            if (cursor.moveToFirst()) {
                val id = cursor.getString(cursor.getColumnIndexOrThrow(Column.ID))
                val dataString = cursor.getString(cursor.getColumnIndexOrThrow(Column.DATA))
                val updatedDataString = migrateDataString(dataString)

                // Insert the modified data into the temporary table
                val insertQuery =
                    """INSERT INTO temp_${USER_PROFILES.tableName} (${Column.ID}, ${Column.DEVICE_ID}, ${Column.DATA})
                                 VALUES ('$id', '$deviceId', '$updatedDataString');"""
                executeStatement(db, insertQuery)
            }
        }

        executeStatement(db, DROP_USER_PROFILES_TABLE)
        executeStatement(db, RENAME_USER_PROFILES_TABLE)
    }

    /**
     * This function migrates the data column for the userProfiles table Removes the "$D_" prefix from date related
     * property values Removes the "$set" and "$add" key from incorrectly stored multi-valued properties
     */
    private fun migrateDataString(dataString: String): String {
        return try {
            val jsonObject = JSONObject(dataString)
            val keys = jsonObject.keys()

            while (keys.hasNext()) {
                val key = keys.next()
                var value = jsonObject.get(key)

                if (value is String && value.startsWith(DATE_PREFIX)) {
                    value = (value.removePrefix(DATE_PREFIX)).toLong()
                    jsonObject.put(key, value)
                }

                if (value is JSONObject) {
                    if (value.has(COMMAND_SET)) {
                        jsonObject.put(key, value.getJSONArray(COMMAND_SET))
                    } else if (value.has(COMMAND_ADD)) {
                        jsonObject.put(key, value.getJSONArray(COMMAND_ADD))
                    }
                }
            }

            jsonObject.toString()
        } catch (e: JSONException) {
            // Return the original string if an error occurs
            logger.verbose("Error while migrating data column for userProfiles table for data = $dataString", e)
            dataString
        }
    }

    @SuppressLint("UsableSpace")
    fun belowMemThreshold(): Boolean {
        return if (databaseFile.exists()) {
            max(databaseFile.usableSpace, DB_LIMIT.toLong()) >= databaseFile.length()
        } else {
            true
        }
    }

    fun deleteDatabase() {
        close()
        if (!databaseFile.delete()) {
            logger.debug("Could not delete database")
        }
    }

    private fun executeStatement(db: SQLiteDatabase, statement: String) {
        val sqLiteStatement = db.compileStatement(statement)
        logger.verbose("Executing - $statement")
        sqLiteStatement.execute()
    }
}

/**
 * The SQLite tables of the SDK's local database.
 *
 * @property tableName the SQL table name
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal enum class Table(val tableName: String) {
    EVENTS("events"),
    PROFILE_EVENTS("profileEvents"),
    USER_PROFILES("userProfiles"),
    INBOX_MESSAGES("inboxMessages"),
    PUSH_NOTIFICATIONS("pushNotifications"),
    UNINSTALL_TS("uninstallTimestamp"),
    PUSH_NOTIFICATION_VIEWED("notificationViewed"),
    USER_EVENT_LOGS_TABLE("userEventLogs"),
    DELAYED_LEGACY_INAPPS("delayedLegacyInApps"),
    INBOX_PENDING_DELETES("inbox_pending_deletes"),
    INBOX_PENDING_READS("inbox_pending_reads"),
    DISPLAYED_INAPP("displayedInApp"),
    PUSH_PREVIEWS("pushPreviews"),
}

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object Column {

    const val ID = "_id"
    const val DATA = "data"
    const val CREATED_AT = "created_at"
    const val IS_READ = "isRead"
    const val EXPIRES = "expires"
    const val STATE = "state"
    const val TAGS = "tags"
    const val USER_ID = "messageUser"
    const val CAMPAIGN = "campaignId"
    const val WZRKPARAMS = "wzrkParams"
    const val DEVICE_ID = "deviceID"
    const val EVENT_NAME = "eventName"
    const val NORMALIZED_EVENT_NAME = "normalizedEventName"
    const val FIRST_TS = "firstTs"
    const val LAST_TS = "lastTs"
    const val COUNT = "count"
    const val INAPP_ID = "inAppId"
    const val DELAY = "delay"
    const val TTL = "ttl"
    const val SOURCE = "source"
    const val INDEX_STATE = "index_state"
    const val PREVIEW_KEY = "previewKey"
    const val COLLAPSE_KEY = "collapseKey"
}

private val CREATE_EVENTS_TABLE =
    """
    CREATE TABLE ${EVENTS.tableName} (
        ${Column.ID} INTEGER PRIMARY KEY AUTOINCREMENT,
        ${Column.DATA} STRING NOT NULL,
        ${Column.CREATED_AT} INTEGER NOT NULL
    );
"""

private val CREATE_USER_EVENT_LOGS_TABLE =
    """
    CREATE TABLE ${Table.USER_EVENT_LOGS_TABLE.tableName} (
        ${Column.DEVICE_ID} STRING NOT NULL,
        ${Column.EVENT_NAME} STRING NOT NULL,
        ${Column.NORMALIZED_EVENT_NAME} STRING NOT NULL,
        ${Column.FIRST_TS} INTEGER NOT NULL,
        ${Column.LAST_TS} INTEGER NOT NULL,
        ${Column.COUNT} INTEGER NOT NULL,
        PRIMARY KEY (${Column.DEVICE_ID}, ${Column.NORMALIZED_EVENT_NAME})
    );
"""

private val CREATE_DELAYED_LEGACY_INAPPS_TABLE =
    """
    CREATE TABLE ${Table.DELAYED_LEGACY_INAPPS.tableName} (
        ${Column.INAPP_ID} STRING PRIMARY KEY,
        ${Column.DELAY} INTEGER NOT NULL,
        ${Column.DATA} TEXT NOT NULL,
        ${Column.CREATED_AT} INTEGER NOT NULL
    );
"""

private val CREATE_DISPLAYED_INAPP_TABLE =
    """
    CREATE TABLE ${Table.DISPLAYED_INAPP.tableName} (
        ${Column.INAPP_ID} STRING PRIMARY KEY,
        ${Column.DATA} TEXT NOT NULL,
        ${Column.TTL} INTEGER NOT NULL,
        ${Column.CREATED_AT} INTEGER NOT NULL
    );
"""

private val CREATE_INBOX_PENDING_DELETES_TABLE =
    """
    CREATE TABLE ${Table.INBOX_PENDING_DELETES.tableName} (
        ${Column.USER_ID} STRING NOT NULL,
        ${Column.ID} STRING NOT NULL,
        ${Column.WZRKPARAMS} TEXT,
        ${Column.STATE} TEXT NOT NULL DEFAULT 'PENDING_SEND',
        ${Column.EXPIRES} INTEGER NOT NULL,
        ${Column.CREATED_AT} INTEGER NOT NULL,
        PRIMARY KEY (${Column.USER_ID}, ${Column.ID})
    );
"""

private val CREATE_INBOX_PENDING_READS_TABLE =
    """
    CREATE TABLE ${Table.INBOX_PENDING_READS.tableName} (
        ${Column.USER_ID} STRING NOT NULL,
        ${Column.ID} STRING NOT NULL,
        ${Column.EXPIRES} INTEGER NOT NULL,
        ${Column.CREATED_AT} INTEGER NOT NULL,
        PRIMARY KEY (${Column.USER_ID}, ${Column.ID})
    );
"""

/**
 * Trusted copies of Send Test previews (SDK-6282). One row per distinct preview, keyed by a content hash, aged out by
 * `expires`. See PushPreviewDAOImpl.
 */
private val CREATE_PUSH_PREVIEWS_TABLE =
    """
    CREATE TABLE ${Table.PUSH_PREVIEWS.tableName} (
        ${Column.ID} INTEGER PRIMARY KEY AUTOINCREMENT,
        ${Column.PREVIEW_KEY} TEXT NOT NULL UNIQUE,
        ${Column.DATA} TEXT NOT NULL,
        ${Column.EXPIRES} INTEGER NOT NULL,
        ${Column.CREATED_AT} INTEGER NOT NULL,
        ${Column.COLLAPSE_KEY} TEXT
    );
"""

private val CREATE_PROFILE_EVENTS_TABLE =
    """
    CREATE TABLE ${PROFILE_EVENTS.tableName} (
        ${Column.ID} INTEGER PRIMARY KEY AUTOINCREMENT,
        ${Column.DATA} STRING NOT NULL,
        ${Column.CREATED_AT} INTEGER NOT NULL
    );
"""

private val CREATE_INBOX_MESSAGES_TABLE =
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
        ${Column.USER_ID} STRING NOT NULL,
        ${Column.SOURCE} TEXT NOT NULL DEFAULT 'V1',
        ${Column.INDEX_STATE} TEXT NOT NULL DEFAULT 'PENDING_INDEXING'
    );
"""

private val ALTER_INBOX_MESSAGES_ADD_SOURCE =
    """
    ALTER TABLE ${INBOX_MESSAGES.tableName}
    ADD COLUMN ${Column.SOURCE} TEXT NOT NULL DEFAULT 'V1';
"""

private val ALTER_INBOX_MESSAGES_ADD_INDEX_STATE =
    """
    ALTER TABLE ${INBOX_MESSAGES.tableName}
    ADD COLUMN ${Column.INDEX_STATE} TEXT NOT NULL DEFAULT 'PENDING_INDEXING';
"""

private val INBOX_MESSAGES_COMP_ID_USERID_INDEX =
    """
    CREATE UNIQUE INDEX IF NOT EXISTS userid_id_idx ON ${INBOX_MESSAGES.tableName} (
        ${Column.USER_ID},
        ${Column.ID}
    );
"""
private val EVENTS_TIME_INDEX =
    """
    CREATE INDEX IF NOT EXISTS time_idx ON ${EVENTS.tableName} (${Column.CREATED_AT});
"""

private val PROFILE_EVENTS_TIME_INDEX =
    """
    CREATE INDEX IF NOT EXISTS time_idx ON ${PROFILE_EVENTS.tableName} ( ${Column.CREATED_AT});
"""

private val CREATE_PUSH_NOTIFICATIONS_TABLE =
    """
    CREATE TABLE ${PUSH_NOTIFICATIONS.tableName} (
        ${Column.ID} INTEGER PRIMARY KEY AUTOINCREMENT,
        ${Column.DATA} STRING NOT NULL,
        ${Column.CREATED_AT} INTEGER NOT NULL,
        ${Column.IS_READ} INTEGER NOT NULL
    );
"""

private val PUSH_NOTIFICATIONS_TIME_INDEX =
    """
    CREATE INDEX IF NOT EXISTS time_idx ON ${PUSH_NOTIFICATIONS.tableName} (${Column.CREATED_AT});
"""

private val CREATE_UNINSTALL_TS_TABLE =
    """
    CREATE TABLE ${UNINSTALL_TS.tableName} (
        ${Column.ID} INTEGER PRIMARY KEY AUTOINCREMENT,
        ${Column.CREATED_AT} INTEGER NOT NULL
    );
"""

private val UNINSTALL_TS_INDEX =
    """
    CREATE INDEX IF NOT EXISTS time_idx ON ${UNINSTALL_TS.tableName} (${Column.CREATED_AT});
"""

private val CREATE_NOTIFICATION_VIEWED_TABLE =
    """
    CREATE TABLE ${PUSH_NOTIFICATION_VIEWED.tableName} (
        ${Column.ID} INTEGER PRIMARY KEY AUTOINCREMENT,
        ${Column.DATA} STRING NOT NULL,
        ${Column.CREATED_AT} INTEGER NOT NULL
    );
"""

private val NOTIFICATION_VIEWED_INDEX =
    """
    CREATE INDEX IF NOT EXISTS time_idx ON ${PUSH_NOTIFICATION_VIEWED.tableName} (${Column.CREATED_AT});
"""

private val DROP_TABLE_UNINSTALL_TS = "DROP TABLE IF EXISTS ${UNINSTALL_TS.tableName}"

private val DROP_TABLE_INBOX_MESSAGES = "DROP TABLE IF EXISTS ${INBOX_MESSAGES.tableName}"

private val DROP_TABLE_PUSH_NOTIFICATION_VIEWED = "DROP TABLE IF EXISTS ${PUSH_NOTIFICATION_VIEWED.tableName}"

private val CREATE_USER_PROFILES_TABLE =
    """
    CREATE TABLE ${USER_PROFILES.tableName} (
        ${Column.DEVICE_ID} STRING NOT NULL,
        ${Column.ID} STRING NOT NULL,
        ${Column.DATA} STRING NOT NULL,
        PRIMARY KEY (${Column.ID}, ${Column.DEVICE_ID})
    );
"""

private val CREATE_TEMP_USER_PROFILES_TABLE =
    """
    CREATE TABLE temp_${USER_PROFILES.tableName} (
        ${Column.ID} STRING NOT NULL,
        ${Column.DEVICE_ID} STRING NOT NULL,
        ${Column.DATA} STRING NOT NULL,
        PRIMARY KEY (${Column.ID}, ${Column.DEVICE_ID})
    );
"""

private val DROP_USER_PROFILES_TABLE =
    """
    DROP TABLE ${USER_PROFILES.tableName};
"""

private val RENAME_USER_PROFILES_TABLE =
    """
    ALTER TABLE temp_${USER_PROFILES.tableName} RENAME TO ${USER_PROFILES.tableName};
"""
