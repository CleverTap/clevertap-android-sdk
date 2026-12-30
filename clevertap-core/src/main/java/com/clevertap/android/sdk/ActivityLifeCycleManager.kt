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
    private val deviceInfo: DeviceInfo,
) {

    private val resumeTasksLock = Any()

    // Not resumeTasksLock on purpose: the resume tasks can be slow (the first one reads prefs and device details), and
    // a screen creation or push click on the main thread must not wait behind them. Held only by the first caller
    // after a long pause, for memory work only: compare a number, set a flag.
    private val inAppClearLock = Any()

    // The "last seen" time of the last pause already dealt with: the queue was cleared for it, or the screen resumed
    // within 20 minutes. Volatile, so it can be read without a lock.
    @Volatile private var lastHandledPause = NO_PAUSE

    // Lifecycle
    fun activityPaused() {
        CoreMetaData.setAppForeground(false)
        sessionManager.appLastSeen = clock.currentTimeMillis()
        config.logger.verbose(config.accountId, "App in background")
        executors.postAsyncSafelyTask<Void?>().execute("activityPaused") {
            // LAST_SESSION_EPOCH feeds `lsl`, which is sent to the backend, so it stays on device time.
            val now = (Clock.REAL.currentTimeMillis() / 1000).toInt()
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
        updateDisplayState()
        val pausedAt = sessionManager.appLastSeen
        if (sessionManager.checkTimeoutSession()) {
            // Drop the in-apps waiting from the session that just ended (no disk work), unless a screen creation or
            // push click already did it for this pause.
            clearInAppQueueOnceForPause(pausedAt)
        } else {
            // A short pause that is now over. Record it, so a later push click does not judge it again. Example: paused
            // at 10:00, back at 10:05; a push click at 10:25 is not "back after 25 minutes".
            lastHandledPause = pausedAt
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
        refreshDeviceState()
    }

    // Before App Launched, so it carries the resumed activity's display values. Caught so it can't skip the
    // resume work.
    private fun updateDisplayState() {
        try {
            CoreMetaData.getCurrentActivity()?.let { deviceInfo.updateDisplayState(it.resources.configuration) }
        } catch (t: Throwable) {
            config.logger.verbose(config.accountId, "Failed to update display state", t)
        }
    }

    // Power or push permission may have changed in the background. Caught so it can't skip the work above.
    private fun refreshDeviceState() {
        try {
            deviceInfo.requestDeviceStateRefresh()
        } catch (t: Throwable) {
            config.logger.verbose(config.accountId, "Failed to refresh device state", t)
        }
    }

    /**
     * Drops the in-apps waiting from before a long pause when a screen is created or a push click is recorded, which
     * can both happen before the screen resumes. Example: away for 25 minutes, the user taps a push. The old in-apps
     * are dropped here, Notification Clicked then saves in-app P, and P is kept at resume because the clear runs once
     * per pause.
     *
     * Only the clear is early; the session still ends at resume, with the same 20 minute rule and "last seen" time.
     */
    fun clearInAppQueueAfterLongPause() {
        val pausedAt = sessionManager.appLastSeen
        val sessionTimeoutMillis = Constants.SESSION_LENGTH_MINS * Constants.ONE_MIN_IN_MILLIS
        if (pausedAt > 0 && clock.currentTimeMillis() - pausedAt > sessionTimeoutMillis) {
            clearInAppQueueOnceForPause(pausedAt)
        }
    }

    /**
     * Asks for the clear unless this pause is already dealt with. Only the first caller after a long pause takes
     * [inAppClearLock]; it asks for the clear and only then records the pause. So a caller that sees the pause recorded
     * knows no clear for it is still coming, and what it saves next is kept.
     */
    private fun clearInAppQueueOnceForPause(pausedAt: Long) {
        if (pausedAt == lastHandledPause) {
            return
        }
        synchronized(inAppClearLock) {
            if (pausedAt == lastHandledPause) {
                return
            }
            inAppController.clearQueuedInApps()
            lastHandledPause = pausedAt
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
