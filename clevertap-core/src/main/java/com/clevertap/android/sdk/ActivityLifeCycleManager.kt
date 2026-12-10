package com.clevertap.android.sdk

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.RemoteException
import androidx.annotation.RestrictTo
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import com.android.installreferrer.api.ReferrerDetails
import com.clevertap.android.sdk.events.BaseEventQueueManager
import com.clevertap.android.sdk.inapp.InAppController
import com.clevertap.android.sdk.inbox.InboxV2Bridge
import com.clevertap.android.sdk.network.fetch.FetchTrigger
import com.clevertap.android.sdk.pushnotification.PushProviders
import com.clevertap.android.sdk.task.CTExecutors
import com.clevertap.android.sdk.utils.Clock

/** "No pause yet": no "last seen" time has this value, so the first long pause always clears. */
private const val NO_PAUSE = -1L

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal open class ActivityLifeCycleManager(
    private val context: Context,
    private val config: CleverTapInstanceConfig,
    private val analyticsManager: AnalyticsManager,
    private val coreMetaData: CoreMetaData,
    private val sessionManager: SessionManager,
    private val pushProviders: PushProviders,
    private val callbackManager: BaseCallbackManager,
    private val inAppController: InAppController,
    private val baseEventQueueManager: BaseEventQueueManager,
    private val executors: CTExecutors,
    private val clock: Clock,
    private val inboxV2Bridge: InboxV2Bridge,
) {

    private val resumeTasksLock = Any()

    // A lock of its own for the "drop waiting in-apps once per pause" step, and not resumeTasksLock, on purpose.
    // resumeTasksLock is held while the resume tasks run, and those can be slow: the first resume builds the App
    // Launched fields, which reads a preference file and asks the system for device details. A screen creation or a
    // push click on the main thread must never wait behind such work.
    // This lock is taken only by the first caller after a long pause, see clearInAppQueueOnceForPause(). Only memory
    // work is done while it is held: compare a number, set a flag. Nothing there reads a file, calls the system, or
    // takes another lock.
    private val inAppClearLock = Any()

    // The pause, named by its "last seen" time, for which the waiting in-apps were already dropped.
    // Written under inAppClearLock. @Volatile, so it can be read without the lock.
    @Volatile private var pauseOfLastInAppQueueClear = NO_PAUSE

    // Lifecycle
    fun activityPaused() {
        CoreMetaData.setAppForeground(false)
        sessionManager.appLastSeen = System.currentTimeMillis()
        config.logger.verbose(config.accountId, "App in background")
        executors.postAsyncSafelyTask<Void?>().execute("activityPaused") {
            val now = (System.currentTimeMillis() / 1000).toInt()
            if (coreMetaData.inCurrentSession()) {
                try {
                    StorageHelper.putInt(
                        context = context,
                        accountId = config.accountId,
                        key = Constants.LAST_SESSION_EPOCH,
                        value = now,
                    )
                    config.logger.verbose(config.accountId, "Updated session time: $now")
                } catch (t: Throwable) {
                    config.logger.verbose(config.accountId, "Failed to update session time time: ${t.message}")
                }
            }
            null
        }
    }

    // Lifecycle
    fun appBackgrounded() {
        baseEventQueueManager.flushOnAppBackground(context)
    }

    // Lifecycle
    fun activityResumed() {
        runResumeTasks()
    }

    /**
     * The work this instance does when the app is in the foreground. It runs from [activityResumed], and also when an
     * instance is created after the screen has already resumed. It can also run on the thread that creates the
     * instance.
     */
    fun runResumeTasks() {
        // Two threads can get here at once: the main thread from onActivityResumed, and the thread that creates
        // the instance. Without the lock both could pass the App Launched check before either sets it.
        synchronized(resumeTasksLock) { runResumeTasksLocked() }
    }

    private fun runResumeTasksLocked() {
        config.logger.verbose(config.accountId, "App in foreground")
        val pausedAt = sessionManager.appLastSeen
        if (checkSessionTimedOut()) {
            // In-apps still waiting from the session that just ended are dropped. This does no disk work, and
            // showNotificationIfAvailable() below then finds none of them. Nothing is done if they were already
            // dropped for this pause, see clearInAppQueueAfterLongPause().
            clearInAppQueueOnceForPause(pausedAt)
        }

        // Anything in this If block will run once per App Launch.
        if (!coreMetaData.isAppLaunchPushed) {
            analyticsManager.pushAppLaunchedEvent()
            analyticsManager.fetchFeatureFlags()
            inboxV2Bridge.submit(FetchTrigger.SYSTEM, null)
            pushProviders.onTokenRefresh()
            executors.postAsyncSafelyTask<Void?>().execute("HandlingInstallReferrer") {
                if (!coreMetaData.isInstallReferrerDataSent && coreMetaData.isFirstSession) {
                    handleInstallReferrerOnFirstInstall()
                }
                null
            }

            executors.ioTask<Void?>().execute("CleanUpOldGIFs") {
                Utils.cleanupOldGIFs(context, config, clock)
                null
            }

            try {
                callbackManager.geofenceCallback?.triggerLocation()
            } catch (e: IllegalStateException) {
                config.logger.verbose(config.accountId, e.localizedMessage)
            } catch (e: Exception) {
                config.logger.verbose(config.accountId, "Failed to trigger location")
            }
        }
        baseEventQueueManager.pushInitialEventsAsync()
        inAppController.showNotificationIfAvailable()
    }

    /**
     * Runs the session timeout check and tells if it ended the session.
     *
     * The session id is compared before and after the check, and the check itself is not changed. A yes/no "is there a
     * session" read is not enough: another thread can start the next session right after the timeout.
     *
     * Example: id 1796700000 before. After: the same id means no timeout. 0 means the session ended. 1796701500 means
     * it ended and the next one has already started. An id of 0 before means there was no session to end.
     */
    private fun checkSessionTimedOut(): Boolean {
        val sessionIdBeforeCheck = coreMetaData.currentSessionId
        sessionManager.checkTimeoutSession()
        return sessionIdBeforeCheck != 0 && coreMetaData.currentSessionId != sessionIdBeforeCheck
    }

    /**
     * Drops the in-apps that were waiting before a long pause, as soon as the SDK sees the user come back: when a
     * screen is created and when a push click is recorded. Both can happen before the screen resumes.
     *
     * Why not only at resume: a push tap records Notification Clicked, and renders a test in-app, before the screen
     * resumes. An in-app saved then would be removed by a clear that is asked for at resume.
     *
     * Example: the app was away for 25 minutes and the user taps a push. Here the old in-apps are dropped first. Then
     * Notification Clicked saves in-app P. Then the screen resumes and the session ends, as before. P is kept, because
     * the clear is asked for only once for the same pause.
     *
     * Only the clear is done early. The session still ends at resume, in [checkSessionTimedOut]. The 20 minute rule
     * here is the one SessionManager.checkTimeoutSession uses, with the same "last seen" time.
     */
    fun clearInAppQueueAfterLongPause() {
        val pausedAt = sessionManager.appLastSeen
        val sessionTimeoutMillis = Constants.SESSION_LENGTH_MINS * Constants.ONE_MIN_IN_MILLIS
        if (pausedAt > 0 && clock.currentTimeMillis() - pausedAt > sessionTimeoutMillis) {
            clearInAppQueueOnceForPause(pausedAt)
        }
    }

    /**
     * Asks for the clear unless it was already asked for this pause.
     *
     * No lock is taken when the clear was already asked for, which is every call but the first one after a long pause.
     * The first caller takes [inAppClearLock], asks for the clear, and only then records the pause. So any caller that
     * reads the recorded pause, with or without the lock, knows the clear was asked for before: what that caller saves
     * next is not removed by it.
     *
     * Example: the main thread and a push thread get here for the same pause at the same moment. One of them asks for
     * the clear. The other waits for these few memory steps, then sees the recorded pause and returns.
     */
    private fun clearInAppQueueOnceForPause(pausedAt: Long) {
        if (pausedAt == pauseOfLastInAppQueueClear) {
            return
        }
        synchronized(inAppClearLock) {
            if (pausedAt == pauseOfLastInAppQueueClear) {
                return
            }
            inAppController.clearQueuedInApps()
            pauseOfLastInAppQueueClear = pausedAt
        }
    }

    fun onActivityCreated(notification: Bundle?, deepLink: Uri?, accountId: String?) {
        // Before the notification click below is recorded, for every instance: each has its own queue.
        clearInAppQueueAfterLongPause()
        try {
            val shouldProcess = (accountId == null && config.isDefaultInstance) || config.accountId == accountId
            if (!shouldProcess) {
                return
            }

            if (notification != null && !notification.isEmpty && notification.containsKey(Constants.NOTIFICATION_TAG)) {
                analyticsManager.pushNotificationClickedEvent(notification)
            }

            if (deepLink != null) {
                pushDeepLinkSafely(deepLink)
            }
        } catch (t: Throwable) {
            Logger.v("Throwable - ${t.localizedMessage}")
        }
    }

    private fun pushDeepLinkSafely(deepLink: Uri) {
        try {
            analyticsManager.pushDeepLink(deepLink, false)
        } catch (t: Throwable) {
            // no-op
        }
    }

    private fun handleInstallReferrerOnFirstInstall() {
        config.logger.verbose(config.accountId, "Starting to handle install referrer")
        try {
            val referrerClient = InstallReferrerClient.newBuilder(context).build()
            referrerClient.startConnection(
                object : InstallReferrerStateListener {
                    override fun onInstallReferrerServiceDisconnected() {
                        if (!coreMetaData.isInstallReferrerDataSent) {
                            executors.postAsyncSafelyTask<Void?>().execute("RetryInstallReferrer") {
                                handleInstallReferrerOnFirstInstall()
                                null
                            }
                        }
                    }

                    override fun onInstallReferrerSetupFinished(responseCode: Int) {
                        when (responseCode) {
                            InstallReferrerClient.InstallReferrerResponse.OK -> {
                                // Connection established
                                val task = executors.postAsyncSafelyTask<ReferrerDetails?>()

                                task.addOnSuccessListener { response ->
                                    try {
                                        // A null response takes the same path as an NPE from the library
                                        // (Java dereferenced it; the NPE message was null).
                                        if (response == null) {
                                            onReferrerDetailsFailed(referrerClient, null)
                                            return@addOnSuccessListener
                                        }
                                        val referrerUrl = response.installReferrer
                                        coreMetaData.referrerClickTime = response.referrerClickTimestampSeconds
                                        coreMetaData.appInstallTime = response.installBeginTimestampSeconds
                                        analyticsManager.pushInstallReferrer(referrerUrl)
                                        coreMetaData.isInstallReferrerDataSent = true
                                        config.logger.debug(
                                            config.accountId,
                                            "Install Referrer data set [Referrer URL-$referrerUrl]",
                                        )
                                    } catch (npe: NullPointerException) {
                                        onReferrerDetailsFailed(referrerClient, npe.message)
                                    }
                                }

                                task.execute("ActivityLifeCycleManager#getInstallReferrer") {
                                    try {
                                        referrerClient.installReferrer
                                    } catch (e: RemoteException) {
                                        config.logger.debug(
                                            config.accountId,
                                            "Remote exception caused by Google Play Install Referrer library - ${e.message}",
                                        )
                                        referrerClient.endConnection()
                                        coreMetaData.isInstallReferrerDataSent = false
                                        null
                                    }
                                }
                            }

                            InstallReferrerClient.InstallReferrerResponse.FEATURE_NOT_SUPPORTED ->
                                // API not available on the current Play Store app.
                                config.logger.debug(
                                    config.accountId,
                                    "Install Referrer data not set, API not supported by Play Store on device",
                                )

                            InstallReferrerClient.InstallReferrerResponse.SERVICE_UNAVAILABLE ->
                                // Connection couldn't be established.
                                config.logger.debug(
                                    config.accountId,
                                    "Install Referrer data not set, connection to Play Store unavailable",
                                )
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            config.logger.verbose(
                config.accountId,
                "Google Play Install Referrer's InstallReferrerClient Class not found - ${t.localizedMessage}" +
                    " \n Please add implementation 'com.android.installreferrer:installreferrer:2.1' to your build.gradle",
            )
        }
    }

    private fun onReferrerDetailsFailed(referrerClient: InstallReferrerClient, message: String?) {
        config.logger.debug(
            config.accountId,
            "Install referrer client null pointer exception caused by Google Play Install Referrer library - $message",
        )
        executors.ioTaskNonUi<Void?>().execute("EndReferrerConnection") {
            referrerClient.endConnection()
            null
        }
        coreMetaData.isInstallReferrerDataSent = false
    }
}
