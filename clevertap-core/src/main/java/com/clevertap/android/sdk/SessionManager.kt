package com.clevertap.android.sdk

import android.content.Context
import androidx.annotation.RestrictTo
import androidx.annotation.WorkerThread
import com.clevertap.android.sdk.utils.Clock
import com.clevertap.android.sdk.validation.ValidationConfig

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal open class SessionManager(
    private val config: CleverTapInstanceConfig,
    private val coreMetaData: CoreMetaData,
    private val validationConfig: ValidationConfig?,
    private val localDataStore: LocalDataStore,
) : BaseSessionManager() {

    var appLastSeen: Long = 0

    var lastVisitTime: Int = 0
        private set

    var userLastVisitTs: Long = 0
        private set

    // SessionManager/session management
    /**
     * Ends the session if the app was away for more than 20 minutes.
     *
     * @return true if this call ended the session. The caller uses it to drop the in-apps that were waiting in that
     *   session. Example: away for 25 minutes, the session ends, true. Away for 5 minutes, or no pause yet in this app
     *   run, nothing changes, false.
     */
    fun checkTimeoutSession(): Boolean {
        if (appLastSeen <= 0) {
            return false
        }
        val now = Clock.SYSTEM.currentTimeMillis()
        if ((now - appLastSeen) > Constants.SESSION_LENGTH_MINS * Constants.ONE_MIN_IN_MILLIS) {
            config.logger.verbose(config.accountId, "Session Timed Out")
            destroySession()
            return true
        }
        return false
    }

    override fun destroySession() {
        coreMetaData.currentSessionId = 0
        coreMetaData.isRelaxNetwork = false
        coreMetaData.isAppLaunchPushed = false
        if (coreMetaData.isFirstSession) {
            coreMetaData.isFirstSession = false
        }
        config.logger.verbose(config.accountId, "Session destroyed; Session ID is now 0")
        coreMetaData.clearSource()
        coreMetaData.clearMedium()
        coreMetaData.clearCampaign()
        coreMetaData.clearWzrkParams()
    }

    override fun lazyCreateSession(context: Context) {
        if (!coreMetaData.inCurrentSession()) {
            coreMetaData.isFirstRequestInSession = true
            validationConfig?.updateDiscardedEventNames(null)
            createSession(context)
        }
    }

    // Session
    fun updateLastVisitTime() {
        lastVisitTime = localDataStore.getEventDetail(Constants.APP_LAUNCHED_EVENT)?.lastTime ?: -1
    }

    @WorkerThread
    fun updateUserLastVisitTs() {
        userLastVisitTs = localDataStore.readUserEventLog(Constants.APP_LAUNCHED_EVENT)?.lastTs ?: -1
    }

    private fun createSession(context: Context) {
        coreMetaData.currentSessionId = now

        config.logger.verbose(config.accountId, "Session created with ID: ${coreMetaData.currentSessionId}")

        val lastSessionID =
            StorageHelper.getIntFromPrefs(
                context = context,
                accountId = config.accountId,
                rawKey = Constants.SESSION_ID_LAST,
                defaultValue = 0,
            )
        val lastSessionTime =
            StorageHelper.getIntFromPrefs(
                context = context,
                accountId = config.accountId,
                rawKey = Constants.LAST_SESSION_EPOCH,
                defaultValue = 0,
            )
        if (lastSessionTime > 0) {
            coreMetaData.lastSessionLength = lastSessionTime - lastSessionID
        }

        config.logger.verbose(config.accountId, "Last session length: ${coreMetaData.lastSessionLength} seconds")

        if (lastSessionID == 0) {
            coreMetaData.isFirstSession = true
        }
        StorageHelper.putInt(
            context = context,
            accountId = config.accountId,
            key = Constants.SESSION_ID_LAST,
            value = coreMetaData.currentSessionId,
        )
    }

    // Becomes the session id `s` sent with every event, so it stays on device time.
    val now: Int
        get() = (Clock.REAL.currentTimeMillis() / 1000).toInt()
}
