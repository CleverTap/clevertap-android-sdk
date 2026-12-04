package com.clevertap.android.sdk;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.RemoteException;

import com.android.installreferrer.api.InstallReferrerClient;
import com.android.installreferrer.api.InstallReferrerStateListener;
import com.android.installreferrer.api.ReferrerDetails;
import com.clevertap.android.sdk.events.BaseEventQueueManager;
import com.clevertap.android.sdk.inapp.InAppController;
import com.clevertap.android.sdk.inbox.InboxV2Bridge;
import com.clevertap.android.sdk.network.fetch.FetchTrigger;
import com.clevertap.android.sdk.pushnotification.PushProviders;
import com.clevertap.android.sdk.task.CTExecutors;
import com.clevertap.android.sdk.task.Task;
import com.clevertap.android.sdk.utils.Clock;

import java.util.concurrent.Callable;

class ActivityLifeCycleManager {

    private final Object resumeTasksLock = new Object();

    private final AnalyticsManager analyticsManager;

    private final BaseEventQueueManager baseEventQueueManager;

    private final BaseCallbackManager callbackManager;

    private final CleverTapInstanceConfig config;

    private final Context context;

    private final CoreMetaData coreMetaData;

    private final InAppController inAppController;

    private final PushProviders pushProviders;

    private final SessionManager sessionManager;

    private final CTExecutors executors;

    private final Clock clock;

    private final InboxV2Bridge inboxV2Bridge;

    private final DeviceInfo deviceInfo;

    ActivityLifeCycleManager(Context context,
                             CleverTapInstanceConfig config,
                             AnalyticsManager analyticsManager,
                             CoreMetaData coreMetaData,
                             SessionManager sessionManager,
                             PushProviders pushProviders,
                             BaseCallbackManager callbackManager,
                             InAppController inAppController,
                             BaseEventQueueManager baseEventQueueManager,
                             CTExecutors executors,
                             Clock clock,
                             InboxV2Bridge inboxV2Bridge,
                             DeviceInfo deviceInfo) {
        this.context = context;
        this.config = config;
        this.analyticsManager = analyticsManager;
        this.coreMetaData = coreMetaData;
        this.sessionManager = sessionManager;
        this.pushProviders = pushProviders;
        this.callbackManager = callbackManager;
        this.inAppController = inAppController;
        this.baseEventQueueManager = baseEventQueueManager;
        this.executors = executors;
        this.clock = clock;
        this.inboxV2Bridge = inboxV2Bridge;
        this.deviceInfo = deviceInfo;
    }

    //Lifecycle
    public void activityPaused() {
        CoreMetaData.setAppForeground(false);
        sessionManager.setAppLastSeen(System.currentTimeMillis());
        config.getLogger().verbose(config.getAccountId(), "App in background");
        Task<Void> task = executors.postAsyncSafelyTask();
        task.execute(
                "activityPaused",
                new Callable<Void>() {
                    @Override
                    public Void call() throws Exception {
                        final int now = (int) (System.currentTimeMillis() / 1000);
                        if (coreMetaData.inCurrentSession()) {
                            try {
                                StorageHelper.putInt(context, config.getAccountId(), Constants.LAST_SESSION_EPOCH, now);
                                config.getLogger().verbose(config.getAccountId(), "Updated session time: " + now);
                            } catch (Throwable t) {
                                config.getLogger().verbose(config.getAccountId(), "Failed to update session time time: " + t.getMessage());
                            }
                        }
                        return null;
                    }
                }
        );
    }

    //Lifecycle
    public void appBackgrounded() {
        baseEventQueueManager.flushOnAppBackground(context);
    }

    //Lifecycle
    public void activityResumed(Activity activity) {
        runResumeTasks();
    }

    /**
     * The work this instance does when the app is in the foreground. It runs from {@link #activityResumed(Activity)},
     * and also when an instance is created after the screen has already resumed.
     * It can also run on the thread that creates the instance.
     */
    void runResumeTasks() {
        // Two threads can get here at once: the main thread from onActivityResumed, and the thread that creates
        // the instance. Without the lock both could pass the App Launched check before either sets it.
        synchronized (resumeTasksLock) {
            runResumeTasksLocked();
        }
    }

    private void runResumeTasksLocked() {
        config.getLogger().verbose(config.getAccountId(), "App in foreground");
        updateDisplayState(activity);
        sessionManager.checkTimeoutSession();

        //Anything in this If block will run once per App Launch.
        if (!coreMetaData.isAppLaunchPushed()) {

            analyticsManager.pushAppLaunchedEvent();
            analyticsManager.fetchFeatureFlags();
            inboxV2Bridge.submit(FetchTrigger.SYSTEM, null);
            pushProviders.onTokenRefresh();
            Task<Void> task = executors.postAsyncSafelyTask();
            task.execute("HandlingInstallReferrer", new Callable<Void>() {
                @Override
                public Void call() {
                    if (!coreMetaData.isInstallReferrerDataSent() && coreMetaData
                            .isFirstSession()) {
                        handleInstallReferrerOnFirstInstall();
                    }
                    return null;
                }
            });

            Task<Void> cleanUpTask = executors.ioTask();
            cleanUpTask.execute("CleanUpOldGIFs", () -> {
                Utils.cleanupOldGIFs(context, config, clock);
                return null;
            });

            try {
                if (callbackManager.getGeofenceCallback() != null) {
                    callbackManager.getGeofenceCallback().triggerLocation();
                }
            } catch (IllegalStateException e) {
                config.getLogger().verbose(config.getAccountId(), e.getLocalizedMessage());
            } catch (Exception e) {
                config.getLogger().verbose(config.getAccountId(), "Failed to trigger location");
            }
        }
        baseEventQueueManager.pushInitialEventsAsync();
        inAppController.showNotificationIfAvailable();
        refreshDeviceState();
    }

    // Before App Launched, so it carries the activity's display values. Caught so it can't skip the resume work.
    private void updateDisplayState(Activity activity) {
        try {
            deviceInfo.updateDisplayState(activity.getResources().getConfiguration());
        } catch (Throwable t) {
            config.getLogger().verbose(config.getAccountId(), "Failed to update display state", t);
        }
    }

    // Power or push permission may have changed in the background. Caught so it can't skip the work above.
    private void refreshDeviceState() {
        try {
            deviceInfo.requestDeviceStateRefresh();
        } catch (Throwable t) {
            config.getLogger().verbose(config.getAccountId(), "Failed to refresh device state", t);
        }
    }

    public void onActivityCreated(final Bundle notification, final Uri deepLink, String accountId) {
        try {
            boolean shouldProcess = (accountId == null && config.isDefaultInstance()) || config.getAccountId().equals(accountId);

            if (shouldProcess) {
                if (notification != null && !notification.isEmpty() && notification
                        .containsKey(Constants.NOTIFICATION_TAG)) {
                    analyticsManager.pushNotificationClickedEvent(notification);
                }

                if (deepLink != null) {
                    try {
                        analyticsManager.pushDeepLink(deepLink, false);
                    } catch (Throwable t) {
                        // no-op
                    }
                }
            }
        } catch (Throwable t) {
            Logger.v("Throwable - " + t.getLocalizedMessage());
        }
    }

    private void handleInstallReferrerOnFirstInstall() {
        config.getLogger().verbose(config.getAccountId(), "Starting to handle install referrer");
        try {
            final InstallReferrerClient referrerClient = InstallReferrerClient.newBuilder(context).build();
            referrerClient.startConnection(new InstallReferrerStateListener() {
                @Override
                public void onInstallReferrerServiceDisconnected() {
                    if (!coreMetaData.isInstallReferrerDataSent()) {
                        Task<Void> retryTask = executors.postAsyncSafelyTask();
                        retryTask.execute("RetryInstallReferrer", new Callable<Void>() {
                            @Override
                            public Void call() {
                                handleInstallReferrerOnFirstInstall();
                                return null;
                            }
                        });
                    }
                }

                @Override
                public void onInstallReferrerSetupFinished(int responseCode) {
                    switch (responseCode) {
                        case InstallReferrerClient.InstallReferrerResponse.OK:
                            // Connection established
                            Task<ReferrerDetails> task = executors.postAsyncSafelyTask();

                            task.addOnSuccessListener(response -> {
                                try {
                                    String referrerUrl = response.getInstallReferrer();
                                    coreMetaData
                                            .setReferrerClickTime(response.getReferrerClickTimestampSeconds());
                                    coreMetaData
                                            .setAppInstallTime(response.getInstallBeginTimestampSeconds());
                                    analyticsManager.pushInstallReferrer(referrerUrl);
                                    coreMetaData.setInstallReferrerDataSent(true);
                                    config.getLogger().debug(config.getAccountId(),
                                            "Install Referrer data set [Referrer URL-" + referrerUrl + "]");
                                } catch (NullPointerException npe) {
                                    config.getLogger().debug(config.getAccountId(),
                                            "Install referrer client null pointer exception caused by Google Play Install Referrer library - "
                                                    + npe
                                                    .getMessage());
                                    Task<Void> endTask = executors.ioTaskNonUi();
                                    endTask.execute("EndReferrerConnection", new Callable<Void>() {
                                        @Override
                                        public Void call() {
                                            referrerClient.endConnection();
                                            return null;
                                        }
                                    });
                                    coreMetaData.setInstallReferrerDataSent(false);
                                }
                            });

                            task.execute("ActivityLifeCycleManager#getInstallReferrer", () -> {
                                ReferrerDetails response = null;
                                try {
                                    response = referrerClient.getInstallReferrer();
                                } catch (RemoteException e) {
                                    config.getLogger().debug(config.getAccountId(),
                                            "Remote exception caused by Google Play Install Referrer library - " + e
                                                    .getMessage());
                                    referrerClient.endConnection();
                                    coreMetaData.setInstallReferrerDataSent(false);
                                }
                                return response;
                            });

                            break;
                        case InstallReferrerClient.InstallReferrerResponse.FEATURE_NOT_SUPPORTED:
                            // API not available on the current Play Store app.
                            config.getLogger().debug(config.getAccountId(),
                                    "Install Referrer data not set, API not supported by Play Store on device");
                            break;
                        case InstallReferrerClient.InstallReferrerResponse.SERVICE_UNAVAILABLE:
                            // Connection couldn't be established.
                            config.getLogger().debug(config.getAccountId(),
                                    "Install Referrer data not set, connection to Play Store unavailable");
                            break;
                    }
                }
            });
        } catch (Throwable t) {
            config.getLogger().verbose(config.getAccountId(),
                    "Google Play Install Referrer's InstallReferrerClient Class not found - " + t
                            .getLocalizedMessage()
                            + " \n Please add implementation 'com.android.installreferrer:installreferrer:2.1' to your build.gradle");
        }
    }
}