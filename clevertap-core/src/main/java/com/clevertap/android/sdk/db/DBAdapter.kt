package com.clevertap.android.sdk.db

import android.content.Context
import androidx.annotation.RestrictTo
import androidx.annotation.VisibleForTesting
import androidx.annotation.WorkerThread
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.db.dao.DisplayedInAppDAO
import com.clevertap.android.sdk.db.dao.DisplayedInAppDAOImpl
import com.clevertap.android.sdk.db.dao.EventDAO
import com.clevertap.android.sdk.db.dao.EventDAOImpl
import com.clevertap.android.sdk.db.dao.InboxMessageDAO
import com.clevertap.android.sdk.db.dao.InboxMessageDAOImpl
import com.clevertap.android.sdk.db.dao.InboxPendingActionsDAO
import com.clevertap.android.sdk.db.dao.InboxPendingActionsDAOImpl
import com.clevertap.android.sdk.db.dao.PendingDelete
import com.clevertap.android.sdk.db.dao.PendingRead
import com.clevertap.android.sdk.db.dao.PushNotificationDAO
import com.clevertap.android.sdk.db.dao.PushNotificationDAOImpl
import com.clevertap.android.sdk.db.dao.PushPreviewDAO
import com.clevertap.android.sdk.db.dao.PushPreviewDAOImpl
import com.clevertap.android.sdk.db.dao.UninstallTimestampDAO
import com.clevertap.android.sdk.db.dao.UninstallTimestampDAOImpl
import com.clevertap.android.sdk.db.dao.UserProfileDAO
import com.clevertap.android.sdk.db.dao.UserProfileDAOImpl
import com.clevertap.android.sdk.inbox.CTMessageDAO
import com.clevertap.android.sdk.usereventlogs.UserEventLogDAO
import com.clevertap.android.sdk.usereventlogs.UserEventLogDAOImpl
import com.clevertap.android.sdk.utils.Clock
import org.json.JSONObject

/**
 * Refactored DBAdapter following Single Responsibility Principle Each table now has its own dedicated DAO for better
 * maintainability
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class DBAdapter
constructor(
    context: Context,
    databaseName: String,
    private val accountId: String,
    private val logger: ILogger,
    private val dbEncryptionHandler: DBEncryptionHandler,
    private val clock: Clock = Clock.SYSTEM,
) {

    companion object {
        internal const val DB_UPDATE_ERROR = -1L
        internal const val DB_OUT_OF_MEMORY_ERROR = -2L
        internal const val NOT_ENOUGH_SPACE_LOG =
            "There is not enough space left on the device to store data, data discarded"
        private const val DATABASE_NAME = "clevertap"

        fun getDatabaseName(config: CleverTapInstanceConfig): String {
            return if (config.isDefaultInstance) {
                DATABASE_NAME
            } else {
                DATABASE_NAME + "_" + config.accountId
            }
        }
    }

    private val dbHelper: DatabaseHelper =
        DatabaseHelper(
            context = context,
            accountId = accountId,
            dbName = databaseName,
            logger = logger,
        )

    // DAO instances - lazy initialization for better performance
    private val eventDAO: EventDAO by lazy { EventDAOImpl(dbHelper, logger, dbEncryptionHandler, clock) }
    private val inboxMessageDAO: InboxMessageDAO by lazy { InboxMessageDAOImpl(dbHelper, logger, dbEncryptionHandler) }
    private val userProfileDAO: UserProfileDAO by lazy { UserProfileDAOImpl(dbHelper, logger, dbEncryptionHandler) }
    private val pushNotificationDAO: PushNotificationDAO by lazy { PushNotificationDAOImpl(dbHelper, logger, clock) }
    private val uninstallTimestampDAO: UninstallTimestampDAO by lazy { UninstallTimestampDAOImpl(dbHelper, logger) }
    private val inboxPendingActionsDAO: InboxPendingActionsDAO by lazy {
        InboxPendingActionsDAOImpl(dbHelper, logger, clock)
    }
    private val pushPreviewDAO: PushPreviewDAO by lazy {
        PushPreviewDAOImpl(dbHelper, logger, dbEncryptionHandler, clock)
    }

    @Volatile private var userEventLogDao: UserEventLogDAO? = null
    @Volatile private var delayedLegacyInAppDao: DelayedLegacyInAppDAO? = null
    @Volatile private var displayedInAppDao: DisplayedInAppDAO? = null

    // =====================================================
    // EVENT-RELATED OPERATIONS
    // =====================================================

    @WorkerThread @Synchronized fun storeObject(obj: JSONObject, table: Table): Long = eventDAO.storeEvent(obj, table)

    @WorkerThread
    @Synchronized
    fun fetchEvents(table: Table, limit: Int): QueueData = eventDAO.fetchEvents(table, limit)

    @WorkerThread
    @Synchronized
    fun fetchCombinedEvents(batchSize: Int): QueueData = eventDAO.fetchCombinedEvents(batchSize)

    @WorkerThread
    @Synchronized
    fun cleanupEventsFromLastId(lastId: String, table: Table) = eventDAO.cleanupEventsFromLastId(lastId, table)

    @Synchronized fun cleanupStaleEvents(table: Table) = eventDAO.cleanupStaleEvents(table)

    @Synchronized fun removeEvents(table: Table) = eventDAO.removeAllEvents(table)

    fun migrateEventsData(table: Table) = eventDAO.updateAllEvents(table)

    // =====================================================
    // INBOX MESSAGE OPERATIONS
    // =====================================================

    @WorkerThread
    @Synchronized
    fun getMessages(userId: String): ArrayList<CTMessageDAO> = inboxMessageDAO.getMessages(userId)

    @WorkerThread
    @Synchronized
    fun upsertMessages(inboxMessages: List<CTMessageDAO>) = inboxMessageDAO.upsertMessages(inboxMessages)

    @WorkerThread
    @Synchronized
    fun deleteMessageForId(messageId: String?, userId: String?): Boolean {
        return if (messageId != null && userId != null) {
            inboxMessageDAO.deleteMessage(messageId, userId)
        } else {
            false
        }
    }

    @WorkerThread
    @Synchronized
    fun deleteMessagesForIDs(messageIDs: List<String?>?, userId: String?): Boolean {
        return if (messageIDs != null && userId != null) {
            val validIds = messageIDs.filterNotNull()
            if (validIds.isNotEmpty()) {
                inboxMessageDAO.deleteMessages(validIds, userId)
            } else {
                false
            }
        } else {
            false
        }
    }

    @WorkerThread
    @Synchronized
    fun markReadMessageForId(messageId: String?, userId: String?): Boolean {
        return if (messageId != null && userId != null) {
            inboxMessageDAO.markMessageAsRead(messageId, userId)
        } else {
            false
        }
    }

    @WorkerThread
    @Synchronized
    fun markReadMessagesForIds(messageIDs: List<String?>?, userId: String?): Boolean {
        return if (messageIDs != null && userId != null) {
            val validIds = messageIDs.filterNotNull()
            if (validIds.isNotEmpty()) {
                inboxMessageDAO.markMessagesAsRead(validIds, userId)
            } else {
                false
            }
        } else {
            false
        }
    }

    @WorkerThread
    @Synchronized
    fun markIndexed(messageIds: List<String>, userId: String): Boolean = inboxMessageDAO.markIndexed(messageIds, userId)

    @WorkerThread
    @Synchronized
    fun findSweepableV2Ids(userId: String, staleCutoffSeconds: Long): Set<String> =
        inboxMessageDAO.findSweepableV2Ids(userId, staleCutoffSeconds)

    // =====================================================
    // INBOX PENDING ACTIONS (user-deleted / user-read locally, not yet confirmed by server)
    // =====================================================

    @WorkerThread
    @Synchronized
    fun getPendingDeleteIds(userId: String?): Set<String> =
        if (userId != null) {
            inboxPendingActionsDAO.getPendingDeleteIds(userId)
        } else {
            emptySet()
        }

    @WorkerThread
    @Synchronized
    fun getPendingDeletes(userId: String?): List<PendingDelete> =
        if (userId != null) {
            inboxPendingActionsDAO.getPendingDeletes(userId)
        } else {
            emptyList()
        }

    @WorkerThread
    @Synchronized
    fun getPendingReads(userId: String?): Set<String> =
        if (userId != null) {
            inboxPendingActionsDAO.getPendingReads(userId)
        } else {
            emptySet()
        }

    @WorkerThread
    @Synchronized
    fun addPendingDelete(
        messageId: String?,
        userId: String?,
        wzrkParams: JSONObject?,
        expiresAt: Long,
    ): Boolean =
        if (messageId != null && userId != null) {
            inboxPendingActionsDAO.addPendingDelete(messageId, userId, wzrkParams, expiresAt)
        } else {
            false
        }

    @WorkerThread
    @Synchronized
    fun removePendingDelete(messageId: String?, userId: String?): Boolean =
        if (messageId != null && userId != null) {
            inboxPendingActionsDAO.removePendingDelete(messageId, userId)
        } else {
            false
        }

    @WorkerThread
    @Synchronized
    fun markPendingDeletesAwaitingConfirm(messageIds: List<String>?, userId: String?): Boolean =
        if (!messageIds.isNullOrEmpty() && userId != null) {
            inboxPendingActionsDAO.markPendingDeletesAwaitingConfirm(messageIds, userId)
        } else {
            false
        }

    @WorkerThread
    @Synchronized
    fun removeExpiredAwaitingConfirm(userId: String?, nowSeconds: Long): Int =
        if (userId != null) {
            inboxPendingActionsDAO.removeExpiredAwaitingConfirm(userId, nowSeconds)
        } else {
            0
        }

    @WorkerThread
    @Synchronized
    fun addPendingRead(messageId: String?, userId: String?, expiresAt: Long): Boolean =
        if (messageId != null && userId != null) {
            inboxPendingActionsDAO.addPendingRead(messageId, userId, expiresAt)
        } else {
            false
        }

    @WorkerThread
    @Synchronized
    fun removePendingRead(messageId: String?, userId: String?): Boolean =
        if (messageId != null && userId != null) {
            inboxPendingActionsDAO.removePendingRead(messageId, userId)
        } else {
            false
        }

    @WorkerThread
    @Synchronized
    fun addPendingDeletes(rows: List<PendingDelete>?, userId: String?): Boolean =
        if (!rows.isNullOrEmpty() && userId != null) {
            inboxPendingActionsDAO.addPendingDeletes(rows, userId)
        } else {
            false
        }

    @WorkerThread
    @Synchronized
    fun removePendingDeletes(messageIds: List<String>?, userId: String?): Boolean =
        if (!messageIds.isNullOrEmpty() && userId != null) {
            inboxPendingActionsDAO.removePendingDeletes(messageIds, userId)
        } else {
            false
        }

    @WorkerThread
    @Synchronized
    fun addPendingReads(rows: List<PendingRead>?, userId: String?): Boolean =
        if (!rows.isNullOrEmpty() && userId != null) {
            inboxPendingActionsDAO.addPendingReads(rows, userId)
        } else {
            false
        }

    @WorkerThread
    @Synchronized
    fun removePendingReads(messageIds: List<String>?, userId: String?): Boolean =
        if (!messageIds.isNullOrEmpty() && userId != null) {
            inboxPendingActionsDAO.removePendingReads(messageIds, userId)
        } else {
            false
        }

    @WorkerThread
    @Synchronized
    fun removeExpiredPendingReads(userId: String?, nowSeconds: Long): Int =
        if (userId != null) {
            inboxPendingActionsDAO.removeExpiredPendingReads(userId, nowSeconds)
        } else {
            0
        }

    // =====================================================
    // USER PROFILE OPERATIONS
    // =====================================================

    @WorkerThread
    @Synchronized
    fun storeUserProfile(id: String?, deviceId: String?, obj: JSONObject): Long {
        return if (id != null && deviceId != null) {
            userProfileDAO.storeUserProfile(id, deviceId, obj)
        } else {
            DB_UPDATE_ERROR
        }
    }

    @Synchronized
    fun fetchUserProfilesByAccountId(accountId: String?): Map<String, JSONObject> {
        return if (accountId != null) {
            userProfileDAO.fetchUserProfilesByAccountId(accountId)
        } else {
            emptyMap()
        }
    }

    @Synchronized
    fun fetchUserProfileByAccountIdAndDeviceID(accountId: String?, deviceId: String?): JSONObject? {
        return if (accountId != null && deviceId != null) {
            userProfileDAO.fetchUserProfile(accountId, deviceId)
        } else {
            null
        }
    }

    // =====================================================
    // PUSH NOTIFICATION OPERATIONS
    // =====================================================

    @Synchronized
    fun storePushNotificationId(id: String, ttlInSeconds: Long) {
        pushNotificationDAO.storePushNotificationId(id, ttlInSeconds)
    }

    @Synchronized fun fetchPushNotificationIds(): Array<String> = pushNotificationDAO.fetchPushNotificationIds()

    @Synchronized
    fun doesPushNotificationIdExist(id: String): Boolean = pushNotificationDAO.doesPushNotificationIdExist(id)

    @WorkerThread
    @Synchronized
    fun updatePushNotificationIds(ids: Array<String>) = pushNotificationDAO.updatePushNotificationIds(ids)

    @Synchronized fun cleanUpPushNotifications() = pushNotificationDAO.cleanUpPushNotifications()

    // =====================================================
    // PUSH PREVIEW OPERATIONS (trusted copies of Send Test previews, SDK-6282)
    // =====================================================

    @WorkerThread
    @Synchronized
    fun savePushPreview(previewKey: String, data: String, expiresAtSeconds: Long, collapseKey: String?): Boolean =
        pushPreviewDAO.save(previewKey, data, expiresAtSeconds, collapseKey)

    @WorkerThread @Synchronized fun findPushPreview(previewKey: String): String? = pushPreviewDAO.find(previewKey)

    // =====================================================
    // UNINSTALL TIMESTAMP OPERATIONS
    // =====================================================

    @Synchronized fun storeUninstallTimestamp() = uninstallTimestampDAO.storeUninstallTimestamp()

    @Synchronized fun getLastUninstallTimestamp(): Long = uninstallTimestampDAO.getLastUninstallTimestamp()

    // =====================================================
    // USER EVENT LOG OPERATIONS
    // =====================================================

    @WorkerThread
    fun userEventLogDAO(): UserEventLogDAO {
        return userEventLogDao
            ?: synchronized(this) {
                userEventLogDao
                    ?: UserEventLogDAOImpl(
                            dbHelper,
                            logger,
                            Table.USER_EVENT_LOGS_TABLE,
                        )
                        .also { userEventLogDao = it }
            }
    }

    @WorkerThread
    fun delayedLegacyInAppDAO(): DelayedLegacyInAppDAO {
        return delayedLegacyInAppDao
            ?: synchronized(this) {
                delayedLegacyInAppDao
                    ?: DelayedLegacyInAppDAOImpl(
                            dbHelper,
                            logger,
                            Table.DELAYED_LEGACY_INAPPS,
                        )
                        .also { delayedLegacyInAppDao = it }
            }
    }

    @WorkerThread
    fun displayedInAppDAO(): DisplayedInAppDAO {
        return displayedInAppDao
            ?: synchronized(this) {
                displayedInAppDao ?: DisplayedInAppDAOImpl(dbHelper, logger).also { displayedInAppDao = it }
            }
    }

    // =====================================================
    // UTILITY METHODS
    // =====================================================

    @VisibleForTesting
    internal fun deleteDB() {
        dbHelper.deleteDatabase()
    }
}
