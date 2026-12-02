package com.clevertap.android.sdk.response;

import android.content.Context;
import com.clevertap.android.sdk.CleverTapInstanceConfig;
import com.clevertap.android.sdk.Constants;
import com.clevertap.android.sdk.ControllerManager;
import com.clevertap.android.sdk.CoreMetaData;
import com.clevertap.android.sdk.Logger;
import com.clevertap.android.sdk.inapp.InAppController;
import com.clevertap.android.sdk.inapp.TriggerManager;
import com.clevertap.android.sdk.inapp.customtemplates.TemplatesManager;
import com.clevertap.android.sdk.inapp.data.CtCacheType;
import com.clevertap.android.sdk.inapp.data.DurationPartitionedInApps;
import com.clevertap.android.sdk.inapp.data.InAppResponseAdapter;
import com.clevertap.android.sdk.inapp.images.repo.FileResourcesRepoFactory;
import com.clevertap.android.sdk.inapp.images.repo.FileResourcesRepoImpl;
import com.clevertap.android.sdk.inapp.store.preference.FileStore;
import com.clevertap.android.sdk.inapp.store.preference.ImpressionStore;
import com.clevertap.android.sdk.inapp.store.preference.InAppAssetsStore;
import com.clevertap.android.sdk.inapp.store.preference.InAppStore;
import com.clevertap.android.sdk.inapp.store.preference.LegacyInAppStore;
import com.clevertap.android.sdk.inapp.store.preference.StoreRegistry;
import com.clevertap.android.sdk.network.ContentFetchItem;
import com.clevertap.android.sdk.task.CTExecutorFactory;
import com.clevertap.android.sdk.task.Task;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import kotlin.Pair;
import org.json.JSONArray;
import org.json.JSONObject;

public class InAppResponse extends CleverTapResponseDecorator {

    private final CleverTapInstanceConfig config;

    private final ControllerManager controllerManager;

    private final boolean isSendTest;

    private final Logger logger;

    private final StoreRegistry storeRegistry;

    private final TemplatesManager templatesManager;

    private final TriggerManager triggerManager;

    private final CoreMetaData coreMetaData;

    public InAppResponse(
            CleverTapInstanceConfig config,
            ControllerManager controllerManager,
            final boolean isSendTest,
            StoreRegistry storeRegistry,
            TriggerManager triggerManager,
            final TemplatesManager templatesManager,
            CoreMetaData coreMetaData
    ) {
        this.config = config;
        this.logger = this.config.getLogger();
        this.controllerManager = controllerManager;
        this.isSendTest = isSendTest;
        this.storeRegistry = storeRegistry;
        this.triggerManager = triggerManager;
        this.coreMetaData = coreMetaData;
        this.templatesManager = templatesManager;
    }

    @Override
    public void processResponse(
            final JSONObject response,
            final String stringBody,
            final Context context
    ) {
        processResponse(response, stringBody, context, ResponseContext.DEFAULT);
    }

    @Override
    public void processResponse(
            final JSONObject response,
            final String stringBody,
            final Context context,
            final ResponseContext responseContext
    ) {
        final boolean isUserSwitching = responseContext.isUserSwitching();
        final boolean isFullResponse = responseContext.isFullResponse();
        try {

            if (config.isAnalyticsOnly()) {
                logger.verbose(config.getAccountId(),
                        "CleverTap instance is configured to analytics only, not processing inapp messages");
                // process metadata response
                return;
            }

            if (response == null || response.length() == 0) {
                logger.verbose(
                        config.getAccountId(),
                        "There is no inapps data to handle"
                );
                return;
            }

            InAppResponseAdapter res = new InAppResponseAdapter(response, templatesManager);
            final ImpressionStore impressionStore = storeRegistry.getImpressionStore();
            final InAppStore inAppStore = storeRegistry.getInAppStore();
            final InAppAssetsStore inAppAssetStore = storeRegistry.getInAppAssetsStore();
            final FileStore fileStore = storeRegistry.getFilesStore();
            final LegacyInAppStore legacyInAppStore = storeRegistry.getLegacyInAppStore();

            if (impressionStore == null || inAppStore == null || inAppAssetStore == null || legacyInAppStore == null || fileStore == null) {
                logger.verbose(config.getAccountId(), "Stores are not initialised, ignoring inapps!!!!");
                return;
            }

            logger.verbose(config.getAccountId(), "InApp: Processing response");

            int perSession = res.getInAppsPerSession();
            int perDay = res.getInAppsPerDay();

            if (!isSendTest && controllerManager.getInAppFCManager() != null) {
                Logger.v("Updating InAppFC Limits");
                controllerManager.getInAppFCManager().updateLimits(context, perDay, perSession);
                controllerManager.getInAppFCManager().processResponse(context, response);
            } else {
                logger.verbose(config.getAccountId(),
                        "controllerManager.getInAppFCManager() is NULL, not Updating InAppFC Limits");
            }

            Pair<Boolean, JSONArray> inappStaleList = res.getStaleInApps();
            if (inappStaleList.getFirst()) {
                // A content fetch response must not change the stored client-side campaigns, so only
                // the counts are cleared for it.
                final boolean removeStoredCampaigns = responseContext.getSource() != CTResponseSource.CONTENT_FETCH;
                clearStaleInAppCache(inappStaleList.getSecond(), impressionStore, triggerManager, inAppStore,
                        removeStoredCampaigns);
            }

            String mode = res.getInAppMode();
            if (!mode.isEmpty()) {
                inAppStore.setMode(mode);
            }

            if (isUserSwitching) {
                return;
            }

            // If this /a1 carries a content_fetch that can yield an app-launch in-app, open an
            // arbitration window so the app-launch winner below is held and merged with the /content
            // winner rather than shown twice. Content-fetch responses never open a window, and never
            // feed their directive into the Option 2 fast path (so the list stays empty).
            List<ContentFetchItem> contentFetchItems = Collections.emptyList();
            if (responseContext.getSource() != CTResponseSource.CONTENT_FETCH) {
                contentFetchItems = res.getContentFetchItems();
                controllerManager.getInAppController().openAppLaunchArbitrationWindowIfNeeded(contentFetchItems);
            }

            handleLegacyInApps(res);
            handleAppLaunchInApps(res, contentFetchItems);
            handleClientSideInApps(res, inAppStore, responseContext.getSource());
            handleServerSideInAppsMeta(res, inAppStore);
            preloadAssetsAndEvictStaleFiles(res, context, isFullResponse);

        } catch (Throwable t) {
            Logger.v("InAppManager: Failed to parse response", t);
        }
    }

    // Legacy SS in-apps: inapp_notifs (NORMAL/DELAYED) + inapp_notifs_meta (IN-ACTION),
    // campaigns WITHOUT advance display rules.
    private void handleLegacyInApps(InAppResponseAdapter res) {
        DurationPartitionedInApps.ImmediateAndDelayed partitionedLegacyInApps = res.getPartitionedLegacyInApps();
        if (partitionedLegacyInApps.hasImmediateInApps()) {
            displayInApp(partitionedLegacyInApps.getImmediateInApps());
        }
        if (partitionedLegacyInApps.hasDelayedInApps()) {
            scheduleDelayedLegacyInApps(partitionedLegacyInApps.getDelayedInApps());
        }

        DurationPartitionedInApps.InActionOnly partitionedLegacyMetaInApps = res.getPartitionedLegacyMetaInApps();
        if (partitionedLegacyMetaInApps.hasInActionInApps()) {
            controllerManager.getInAppController()
                    .scheduleInActionInApps(partitionedLegacyMetaInApps.getInActionInApps());
        }
    }

    // App-launch SS in-apps: inapp_notifs_applaunched (NORMAL/DELAYED) + inapp_notifs_applaunched_meta
    // (IN-ACTION), evaluated against the App Launched event.
    private void handleAppLaunchInApps(InAppResponseAdapter res, List<ContentFetchItem> contentFetchItems) {
        DurationPartitionedInApps.ImmediateAndDelayed partitionedAppLaunchServerSideInApps = res.getPartitionedAppLaunchServerSideInApps();
        if (partitionedAppLaunchServerSideInApps.hasImmediateInApps()) {
            controllerManager.getInAppController().onAppLaunchServerSideInAppsResponse(
                    partitionedAppLaunchServerSideInApps.getImmediateInApps(),
                    contentFetchItems,
                    coreMetaData.getLocationFromUser());
        }
        if (partitionedAppLaunchServerSideInApps.hasDelayedInApps()) {
            controllerManager.getInAppController().onAppLaunchServerSideDelayedInAppsResponse(
                    partitionedAppLaunchServerSideInApps.getDelayedInApps(),
                    coreMetaData.getLocationFromUser()
            );
        }

        DurationPartitionedInApps.InActionOnly partitionedAppLaunchServerSideMetaInApps = res.getPartitionedAppLaunchServerSideMetaInApps();
        if (partitionedAppLaunchServerSideMetaInApps.hasInActionInApps()) {
            controllerManager.getInAppController()
                    .onAppLaunchServerSideInactionInAppsResponse(partitionedAppLaunchServerSideMetaInApps.getInActionInApps(),
                            coreMetaData.getLocationFromUser());
        }
    }

    // CS in-apps (inapp_notifs_cs). Guard: storeClientSideInApps is a full replace of a persisted
    // store. A content-fetch response carries only a partial (or empty) set, so applying it here
    // would wipe the client-side campaigns delivered by /a1. Only /a1 is authoritative for CS in-apps.
    // When /a1 carries the key, the list is the full set of running CS campaigns, so it is stored even
    // when empty: an empty list means no CS campaign is running and must drop the stored ones.
    // When the key is absent the stored campaigns are left untouched.
    private void handleClientSideInApps(InAppResponseAdapter res, InAppStore inAppStore, CTResponseSource source) {
        if (source == CTResponseSource.CONTENT_FETCH) {
            logger.verbose(config.getAccountId(),
                    "Ignoring inapp_notifs_cs from a content fetch response to protect the client-side store");
            return;
        }
        if (!res.getHasClientSideInAppsKey()) {
            return;
        }
        DurationPartitionedInApps.ImmediateAndDelayed partitionedClientSideInApps = res.getPartitionedClientSideInApps();
        inAppStore.storeClientSideInApps(partitionedClientSideInApps.getImmediateInApps());
        inAppStore.storeClientSideDelayedInApps(partitionedClientSideInApps.getDelayedInApps());
    }

    // SS in-apps metadata (inapp_notifs_ss -> IN-ACTION + NORMAL campaigns WITH advance display rules).
    private void handleServerSideInAppsMeta(InAppResponseAdapter res, InAppStore inAppStore) {
        DurationPartitionedInApps.UnknownAndInAction partitionedServerSideInAppsMeta = res.getPartitionedServerSideInAppsMeta();
        // delayAfterTrigger only comes within inapp_notifs (Legacy SS, with in-app content)
        if (partitionedServerSideInAppsMeta.hasUnknownDurationInApps()) {
            inAppStore.storeServerSideInAppsMetaData(partitionedServerSideInAppsMeta.getUnknownDurationInApps());
        }
        if (partitionedServerSideInAppsMeta.hasInActionInApps()) {
            inAppStore.storeServerSideInActionMetaData(partitionedServerSideInAppsMeta.getInActionInApps());
        }
    }

    private void preloadAssetsAndEvictStaleFiles(InAppResponseAdapter res, Context context, boolean isFullResponse) {
        List<Pair<String, CtCacheType>> preloadAssetsMeta = res.getPreloadAssetsMeta();

        FileResourcesRepoImpl assetRepo = FileResourcesRepoFactory
                .createFileResourcesRepo(context, logger, storeRegistry);
        if (!preloadAssetsMeta.isEmpty()) {
            assetRepo.preloadFilesAndCache(preloadAssetsMeta);
        }

        if (isFullResponse) {
            logger.verbose(config.getAccountId(), "Handling cache eviction");
            assetRepo.cleanupStaleFiles(res.getPreloadAssets());
        } else {
            logger.verbose(config.getAccountId(), "Ignoring cache eviction");
        }
    }

    private void clearStaleInAppCache(JSONArray inappStaleList, ImpressionStore impressionStore,
            final TriggerManager triggerManager, final InAppStore inAppStore,
            final boolean removeStoredCampaigns) {
        //Stale in-app ids used to remove in-app counts and triggers
        final Set<String> staleIds = new HashSet<>();
        for (int i = 0; i < inappStaleList.length(); i++) {
            String inappStaleId = inappStaleList.optString(i);
            impressionStore.clear(inappStaleId);
            triggerManager.removeTriggers(inappStaleId);
            if (!inappStaleId.isEmpty()) {
                staleIds.add(inappStaleId);
            }
        }
        if (removeStoredCampaigns) {
            // The counts are gone, so a stored client-side copy would pass its limits again and show an
            // ended campaign. Remove it together with its counts.
            inAppStore.removeClientSideInAppsByIds(staleIds);
        }
    }

    private void displayInApp(List<JSONObject> inappNotifsList) {
        // Fire the first notification, if any
        Task<Void> task = CTExecutorFactory.executors(config).postAsyncSafelyTask(Constants.TAG_FEATURE_IN_APPS);
        task.execute("InAppResponse#processResponse", () -> {
            controllerManager.getInAppController().addInAppNotificationsToQueue(inappNotifsList);
            return null;
        });
    }

    private void scheduleDelayedLegacyInApps(List<JSONObject> delayedLegacyInApps) {
        InAppController inAppController = controllerManager.getInAppController();

        // Schedule using delay functionality
        inAppController.scheduleDelayedInAppsForAllModes(delayedLegacyInApps, false);

        logger.verbose(config.getAccountId(),
                "InApp: scheduling " + delayedLegacyInApps.size() +
                        " delayed in-apps. Active delays: " +
                        inAppController.getActiveDelayedInAppsCount());
    }

}
