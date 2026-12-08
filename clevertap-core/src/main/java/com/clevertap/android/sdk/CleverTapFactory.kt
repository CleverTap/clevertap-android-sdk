package com.clevertap.android.sdk

import android.content.Context
import androidx.annotation.RestrictTo
import androidx.lifecycle.ProcessLifecycleOwner
import com.clevertap.android.sdk.StoreProvider.Companion.getInstance
import com.clevertap.android.sdk.cryption.CTKeyGenerator
import com.clevertap.android.sdk.cryption.CryptFactory
import com.clevertap.android.sdk.cryption.CryptHandler
import com.clevertap.android.sdk.cryption.CryptMigrator
import com.clevertap.android.sdk.cryption.CryptRepository
import com.clevertap.android.sdk.cryption.DataMigrationRepository
import com.clevertap.android.sdk.cryption.EncryptionLevel.Companion.fromInt
import com.clevertap.android.sdk.db.DBAdapter
import com.clevertap.android.sdk.db.DBEncryptionHandler
import com.clevertap.android.sdk.db.DBManager
import com.clevertap.android.sdk.displayunits.NativeDisplayController
import com.clevertap.android.sdk.events.EventMediator
import com.clevertap.android.sdk.events.EventQueueManager
import com.clevertap.android.sdk.featureFlags.CTFeatureFlagsFactory
import com.clevertap.android.sdk.inapp.ImpressionManager
import com.clevertap.android.sdk.inapp.InAppActionHandler
import com.clevertap.android.sdk.inapp.InAppController
import com.clevertap.android.sdk.inapp.InAppNotificationInflater
import com.clevertap.android.sdk.inapp.InAppPreviewHandler
import com.clevertap.android.sdk.inapp.StoreRegistryInAppQueue
import com.clevertap.android.sdk.inapp.TriggerManager
import com.clevertap.android.sdk.inapp.customtemplates.TemplatesManager
import com.clevertap.android.sdk.inapp.customtemplates.system.SystemTemplates
import com.clevertap.android.sdk.inapp.delay.DelayedInAppStorageStrategy
import com.clevertap.android.sdk.inapp.delay.InAppSchedulerFactory
import com.clevertap.android.sdk.inapp.evaluation.EvaluationManager
import com.clevertap.android.sdk.inapp.evaluation.LimitsMatcher
import com.clevertap.android.sdk.inapp.evaluation.NdEvaluationManager
import com.clevertap.android.sdk.inapp.evaluation.TriggersMatcher
import com.clevertap.android.sdk.inapp.images.FileResourceProvider
import com.clevertap.android.sdk.inapp.images.repo.FileResourcesRepoFactory.createFileResourcesRepo
import com.clevertap.android.sdk.inapp.pipsdk.PIPManager
import com.clevertap.android.sdk.inapp.store.db.DelayedLegacyInAppStore
import com.clevertap.android.sdk.inapp.store.db.DisplayedInAppStore
import com.clevertap.android.sdk.inapp.store.preference.InAppStore
import com.clevertap.android.sdk.inapp.store.preference.NdStoreProvider
import com.clevertap.android.sdk.inapp.store.preference.StoreRegistry
import com.clevertap.android.sdk.inbox.InboxDeleteCoordinator
import com.clevertap.android.sdk.inbox.InboxV2Bridge
import com.clevertap.android.sdk.inbox.InboxV2Fetcher
import com.clevertap.android.sdk.login.LoginController
import com.clevertap.android.sdk.login.LoginInfoProvider
import com.clevertap.android.sdk.network.AppLaunchListener
import com.clevertap.android.sdk.network.ArpRepo
import com.clevertap.android.sdk.network.CompositeBatchListener
import com.clevertap.android.sdk.network.ContentFetchManager
import com.clevertap.android.sdk.network.FetchInAppListener
import com.clevertap.android.sdk.network.IJRepo
import com.clevertap.android.sdk.network.NetworkEncryptionManager
import com.clevertap.android.sdk.network.NetworkManager
import com.clevertap.android.sdk.network.NetworkMonitor
import com.clevertap.android.sdk.network.NetworkRepo
import com.clevertap.android.sdk.network.QueueHeaderBuilder
import com.clevertap.android.sdk.network.api.CtApiWrapper
import com.clevertap.android.sdk.network.fetch.FetchThrottle
import com.clevertap.android.sdk.network.fetch.InboxFetchCall
import com.clevertap.android.sdk.network.fetch.NetworkScope
import com.clevertap.android.sdk.profile.ProfileStateTraverser
import com.clevertap.android.sdk.pushnotification.PushProviders
import com.clevertap.android.sdk.pushnotification.preview.PushPreviewStore
import com.clevertap.android.sdk.pushnotification.work.CTWorkManager
import com.clevertap.android.sdk.response.ARPResponse
import com.clevertap.android.sdk.response.CleverTapResponse
import com.clevertap.android.sdk.response.ClevertapResponseHandler
import com.clevertap.android.sdk.response.ConsoleResponse
import com.clevertap.android.sdk.response.ContentFetchResponse
import com.clevertap.android.sdk.response.DisplayUnitResponse
import com.clevertap.android.sdk.response.FeatureFlagResponse
import com.clevertap.android.sdk.response.FetchVariablesResponse
import com.clevertap.android.sdk.response.GeofenceResponse
import com.clevertap.android.sdk.response.InAppResponse
import com.clevertap.android.sdk.response.InboxResponse
import com.clevertap.android.sdk.response.InboxV2Response
import com.clevertap.android.sdk.response.MetadataResponse
import com.clevertap.android.sdk.response.ProductConfigResponse
import com.clevertap.android.sdk.response.PushAmpResponse
import com.clevertap.android.sdk.task.CTExecutorFactory
import com.clevertap.android.sdk.task.MainLooperHandler
import com.clevertap.android.sdk.utils.Clock.Companion.SYSTEM
import com.clevertap.android.sdk.utils.NestedJsonBuilder
import com.clevertap.android.sdk.validation.ValidationConfig
import com.clevertap.android.sdk.validation.ValidationResultStack
import com.clevertap.android.sdk.validation.pipeline.ValidationPipelineProvider
import com.clevertap.android.sdk.variables.CTVariables
import com.clevertap.android.sdk.variables.Parser
import com.clevertap.android.sdk.variables.VarCache
import com.clevertap.android.sdk.variables.repo.VariablesRepo

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object CleverTapFactory {
    @JvmStatic
    fun getCoreState(
        context: Context?,
        cleverTapInstanceConfig: CleverTapInstanceConfig?,
        cleverTapID: String?,
    ): CoreState {

        if (context == null || cleverTapInstanceConfig == null) {
            // todo this needs to be fixed with kotlin usage+using kotlin testing libs
            throw RuntimeException("This is invalid case and will not happen. Context/Config is null")
        }
        // SDK-6254: the SDK lives for the whole process, so only ever retain the application
        // context in its long-lived components — an Activity/Fragment context passed in by a caller
        // would otherwise be leaked. DeviceInfo reports default-display metrics (it resolves
        // DEFAULT_DISPLAY itself), so it does not need an Activity context.
        @Suppress("NAME_SHADOWING") val context = context.applicationContext
        // create storeRegistry, preferences for features
        val storeProvider = getInstance()
        val accountId = cleverTapInstanceConfig.accountId

        val storeRegistry =
            StoreRegistry(
                inAppStore = null,
                impressionStore = null,
                legacyInAppStore = storeProvider.provideLegacyInAppStore(context = context, accountId = accountId),
                inAppAssetsStore = storeProvider.provideInAppAssetsStore(context, accountId),
                filesStore = storeProvider.provideFileStore(context, accountId),
            )

        val coreMetaData = CoreMetaData()
        val validationResultStack = ValidationResultStack()
        val ctLockManager = CTLockManager()
        val mainLooperHandler = MainLooperHandler()
        val config = CleverTapInstanceConfig(cleverTapInstanceConfig)
        val networkMonitor = NetworkMonitor(context, config.accountId, config.logger)
        val networkRepo = NetworkRepo(context = context, config = config)
        val ijRepo = IJRepo(config = config)
        val executors = CTExecutorFactory.executors(config)
        val inAppDelayManager = InAppSchedulerFactory.createDelayedInAppScheduler(accountId, config.logger)
        val inAppInActionManager = InAppSchedulerFactory.createInActionScheduler(accountId, config.logger)

        // SDK-6254: create DeviceInfo and CallbackManager up front so the device-id resolution can
        // be posted as the FIRST job on the per-account serial queue — ahead of the encryption
        // migration and in-app DAO load. Resolving the id first gets the ID / profile listener
        // callbacks out early (they no longer wait for migration, which can be slow on the first
        // launch after an app upgrade). The device-scoped STORES are still built later — after
        // migration — because they read migrated/decrypted data (see the device-scoped job below).
        val deviceInfo = DeviceInfo(context, config, cleverTapID, coreMetaData, networkMonitor)
        val callbackManager: BaseCallbackManager = CallbackManager(config, deviceInfo)

        // Job 1 of the device-id barrier: resolve the device id. Posted before the migration/DAO
        // tasks so it is the first job on the serial queue. initDeviceID resolves the GUID/GAID (or
        // a fallback UUID) and caches it in DeviceInfo; it reads/writes plaintext prefs and does not
        // depend on the encryption migration, so it is safe to run first. The success listener runs
        // on the default callback executor (MAIN), preserving the documented main-thread delivery of
        // the ID / profile listeners. Decoupling the notification from the store build also makes
        // the "always notify once the id resolves" semantics structural (a store failure in Job 2
        // can no longer suppress it).
        val deviceIdResolve = executors.postAsyncSafelyTask<String>()
        deviceIdResolve.addOnSuccessListener { deviceId ->
            callbackManager.notifyUserProfileInitialized(deviceId)
            callbackManager.notifyCleverTapIDChanged(deviceId)
        }
        deviceIdResolve.execute("resolveDeviceId") { deviceInfo.initDeviceID(cleverTapID) }

        val fileResourceProviderInit = executors.ioTask<Unit>()
        fileResourceProviderInit.execute("initFileResourceProvider") {
            FileResourceProvider.initInstance(context, config.logger, networkMonitor)
        }

        val repository =
            CryptRepository(
                context = context,
                accountId = config.accountId,
            )
        val ctKeyGenerator = CTKeyGenerator(cryptRepository = repository)
        val cryptFactory =
            CryptFactory(
                accountId = config.accountId,
                ctKeyGenerator = ctKeyGenerator,
            )
        val cryptHandler =
            CryptHandler(
                repository = repository,
                cryptFactory = cryptFactory,
            )

        val dbEncryptionHandler =
            DBEncryptionHandler(
                crypt = cryptHandler,
                logger = config.logger,
                encryptionLevel = fromInt(config.encryptionLevel),
            )

        val variablesRepo =
            VariablesRepo(
                context = context,
                accountId = config.accountId,
                dbEncryptionHandler = dbEncryptionHandler,
            )

        val databaseName = DBAdapter.getDatabaseName(config)

        val databaseManager =
            DBManager(
                accountId = config.accountId,
                logger = config.logger,
                databaseName = databaseName,
                ctLockManager = ctLockManager,
                ijRepo = ijRepo,
                dbEncryptionHandler = dbEncryptionHandler,
                clearFirstRequestTs = networkRepo::clearFirstRequestTs,
                clearLastRequestTs = networkRepo::clearLastRequestTs,
            )

        val task = executors.postAsyncSafelyTask<Unit>()
        task.execute("migratingEncryption") {
            val dbAdapter = databaseManager.loadDBAdapter(context)
            val dataMigrationRepository =
                DataMigrationRepository(
                    context = context,
                    config = config,
                    dbAdapter = dbAdapter,
                )
            val cryptMigrator =
                CryptMigrator(
                    logPrefix = config.accountId,
                    configEncryptionLevel = config.encryptionLevel,
                    logger = config.logger,
                    cryptHandler = cryptHandler,
                    cryptRepository = repository,
                    dataMigrationRepository = dataMigrationRepository,
                    variablesRepo = variablesRepo,
                    dbAdapter = dbAdapter,
                )
            cryptMigrator.migrateEncryption()
        }
        val inAppDaoLoaderTask = executors.postAsyncSafelyTask<Unit>()
        inAppDaoLoaderTask.execute("loadInAppsDao") {
            (inAppDelayManager.storageStrategy as DelayedInAppStorageStrategy).delayedLegacyInAppStore =
                DelayedLegacyInAppStore(
                    delayedLegacyInAppDAO = databaseManager.loadDBAdapter(context).delayedLegacyInAppDAO(),
                    cryptHandler = cryptHandler,
                    logger = config.logger,
                    accountId = accountId,
                )
        }

        // DeviceInfo is created earlier (above) so the device-id resolution can be posted first.
        // Native Display stores self-create lazily once the device id resolves (SDK-6055) — set
        // before the device-scoped job (end of this method) primes the ND evaluator state.
        storeRegistry.ndStoreProvider = NdStoreProvider(context, deviceInfo, config.accountId)
        deviceInfo.cacheDeviceInfoAsync()

        val validationConfig = ValidationConfig.default { deviceInfo.countryCode }.build()

        val validationPipelineProvider = ValidationPipelineProvider(validationResultStack, config.logger)
        val profileStateTraverser = ProfileStateTraverser(config.logger)
        val nestedJsonBuilder = NestedJsonBuilder()

        val localDataStore =
            LocalDataStore(
                context = context,
                config = config,
                cryptHandler = cryptHandler,
                deviceInfo = deviceInfo,
                baseDatabaseManager = databaseManager,
                profileStateTraverser = profileStateTraverser,
                nestedJsonBuilder = nestedJsonBuilder,
            )

        val eventMediator = EventMediator(config, coreMetaData, networkRepo)

        // warm up sp load
        CTPreferenceCache.getInstance(context, config)

        // callbackManager is created earlier (above) so the device-id resolution job can notify the
        // ID / profile listeners as soon as the id resolves.

        val sessionManager = SessionManager(config, coreMetaData, validationConfig, localDataStore)

        val controllerManager =
            ControllerManager(
                context = context,
                config = config,
                ctLockManager = ctLockManager,
                callbackManager = callbackManager,
                deviceInfo = deviceInfo,
                baseDatabaseManager = databaseManager,
            )

        val triggersMatcher = TriggersMatcher(localDataStore)
        val triggersManager = TriggerManager(context = context, accountId = config.accountId, deviceInfo = deviceInfo)
        val impressionManager = ImpressionManager(impressionStoreProvider = { storeRegistry.impressionStore })
        val limitsMatcher = LimitsMatcher(manager = impressionManager, triggerManager = triggersManager)

        // Native Display (ND) frequency caps (SDK-6055) — separate per-channel instances.
        val ndTriggersManager =
            TriggerManager(
                context = context,
                accountId = config.accountId,
                deviceInfo = deviceInfo,
                namespace = Constants.KEY_ND_TRIGGERS_PER_TARGET,
            )
        val ndImpressionManager = ImpressionManager(impressionStoreProvider = { storeRegistry.ndImpressionStore })

        val inAppActionHandler =
            InAppActionHandler(
                context = context,
                ctConfig = config,
                pushPermissionHandler =
                    PushPermissionHandler(
                        config = config,
                        ctListeners = callbackManager.pushPermissionResponseListenerList,
                    ),
            )
        val systemTemplates = SystemTemplates.getSystemTemplates(inAppActionHandler)
        val templatesManager = TemplatesManager.createInstance(config, systemTemplates)

        val evaluationManager =
            EvaluationManager(
                triggersMatcher = triggersMatcher,
                triggersManager = triggersManager,
                limitsMatcher = limitsMatcher,
                storeRegistry = storeRegistry,
                templatesManager = templatesManager,
            )

        // Native Display (ND) evaluator (SDK-6055) — reuses matchers over ND's own stores.
        val ndLimitsMatcher = LimitsMatcher(manager = ndImpressionManager, triggerManager = ndTriggersManager)
        val ndEvaluationManager =
            NdEvaluationManager(
                config = config,
                triggersMatcher = triggersMatcher,
                ndTriggersManager = ndTriggersManager,
                ndLimitsMatcher = ndLimitsMatcher,
                storeRegistry = storeRegistry,
            )

        val impl =
            createFileResourcesRepo(
                context = context,
                logger = config.logger,
                storeRegistry = storeRegistry,
            )

        val varCache =
            VarCache(
                instanceConfig = config,
                variablesCtx = context,
                fileResourcesRepoImpl = impl,
                variablesRepo = variablesRepo,
            )

        val ctVariables = CTVariables(varCache)
        controllerManager.ctVariables = ctVariables

        val parser = Parser(ctVariables)

        val taskVariablesInit = executors.ioTask<Unit>()
        taskVariablesInit.execute("initCTVariables") { ctVariables.init() }

        val inAppResponse =
            InAppResponse(
                config = config,
                controllerManager = controllerManager,
                isSendTest = false,
                storeRegistry = storeRegistry,
                triggerManager = triggersManager,
                templatesManager = templatesManager,
                coreMetaData = coreMetaData,
            )

        val ctApiWrapper =
            CtApiWrapper(
                networkRepo = networkRepo,
                config = config,
                deviceInfo = deviceInfo,
            )
        val encryptionManager =
            NetworkEncryptionManager(
                keyGenerator = ctKeyGenerator,
                aesgcm = cryptFactory.getAesGcmCrypt(),
            )
        val arpRepo =
            ArpRepo(
                accountId = config.accountId,
                logger = config.logger,
                deviceInfo = deviceInfo,
            )
        val queueHeaderBuilder =
            QueueHeaderBuilder(
                context = context,
                config = config,
                coreMetaData = coreMetaData,
                controllerManager = controllerManager,
                deviceInfo = deviceInfo,
                arpRepo = arpRepo,
                ijRepo = ijRepo,
                databaseManager = databaseManager,
                validationResultStack = validationResultStack,
                firstRequestTs = networkRepo::getFirstRequestTs,
                lastRequestTs = networkRepo::getLastRequestTs,
                logger = config.logger,
            )

        val arpResponse = ARPResponse(config, validationConfig, controllerManager, arpRepo)
        val contentFetchManager =
            ContentFetchManager(
                config,
                coreMetaData,
                queueHeaderBuilder,
                ctApiWrapper,
            )
        val contentFetchResponse = ContentFetchResponse(config, contentFetchManager)
        val inboxV2Response =
            InboxV2Response(
                config = config,
                ctLockManager = ctLockManager,
                callbackManager = callbackManager,
                controllerManager = controllerManager,
            )
        val cleverTapResponses =
            listOf<CleverTapResponse>(
                inAppResponse,
                MetadataResponse(config, deviceInfo, ijRepo),
                arpResponse,
                ConsoleResponse(config),
                InboxResponse(
                    config,
                    ctLockManager,
                    callbackManager,
                    controllerManager,
                ),
                inboxV2Response,
                PushAmpResponse(
                    context = context,
                    config = config,
                    baseDatabaseManager = databaseManager,
                    callbackManager = callbackManager,
                    controllerManager = controllerManager,
                ),
                FetchVariablesResponse(config, controllerManager, callbackManager),
                // Single owner of the Display Units / ND channel: fcap meta first, then gated content.
                DisplayUnitResponse(
                    config = config,
                    callbackManager = callbackManager,
                    controllerManager = controllerManager,
                    storeRegistry = storeRegistry,
                    ndTriggerManager = ndTriggersManager,
                    ndEvaluationManager = ndEvaluationManager,
                    deviceInfo = deviceInfo,
                    coreMetaData = coreMetaData,
                ),
                FeatureFlagResponse(config, controllerManager),
                ProductConfigResponse(config, coreMetaData, controllerManager),
                GeofenceResponse(config, callbackManager),
                contentFetchResponse,
            )

        val responseHandler = ClevertapResponseHandler(context, cleverTapResponses)
        contentFetchManager.clevertapResponseHandler = responseHandler

        val networkManager =
            NetworkManager(
                context = context,
                config = config,
                deviceInfo = deviceInfo,
                coreMetaData = coreMetaData,
                controllerManager = controllerManager,
                databaseManager = databaseManager,
                callbackManager = callbackManager,
                ctApiWrapper = ctApiWrapper,
                encryptionManager = encryptionManager,
                arpResponse = arpResponse,
                networkRepo = networkRepo,
                queueHeaderBuilder = queueHeaderBuilder,
                cleverTapResponseHandler = responseHandler,
            )

        val loginInfoProvider =
            LoginInfoProvider(
                context,
                config,
                cryptHandler,
            )

        val baseEventQueueManager =
            EventQueueManager(
                baseDatabaseManager = databaseManager,
                context = context,
                config = config,
                eventMediator = eventMediator,
                sessionManager = sessionManager,
                callbackManager = callbackManager,
                mainLooperHandler = mainLooperHandler,
                deviceInfo = deviceInfo,
                validationResultStack = validationResultStack,
                networkManager = networkManager,
                cleverTapMetaData = coreMetaData,
                ctLockManager = ctLockManager,
                localDataStore = localDataStore,
                controllerManager = controllerManager,
                loginInfoProvider = loginInfoProvider,
                networkMonitor = networkMonitor,
            )

        val inAppResponseForSendTestInApp =
            InAppResponse(
                config = config,
                controllerManager = controllerManager,
                isSendTest = true,
                storeRegistry = storeRegistry,
                triggerManager = triggersManager,
                templatesManager = templatesManager,
                coreMetaData = coreMetaData,
            )

        val pushPreviewStore =
            PushPreviewStore(
                context = context,
                databaseManager = databaseManager,
                executors = executors,
                clock = SYSTEM,
                logger = config.logger,
                accountId = config.accountId,
            )

        val inAppPreviewHandler =
            InAppPreviewHandler(
                executors = executors,
                networkManager = networkManager,
                inAppResponse = inAppResponseForSendTestInApp,
                context = context,
                logger = config.logger,
            )

        val analyticsManager =
            AnalyticsManager(
                context = context,
                config = config,
                baseEventQueueManager = baseEventQueueManager,
                validationPipelineProvider = validationPipelineProvider,
                validationConfig = validationConfig,
                coreMetaData = coreMetaData,
                deviceInfo = deviceInfo,
                callbackManager = callbackManager,
                controllerManager = controllerManager,
                ctLockManager = ctLockManager,
                currentTimeProvider = SYSTEM,
                executors = executors,
                localDataStore = localDataStore,
                inAppPreviewHandler = inAppPreviewHandler,
                pushPreviewStore = pushPreviewStore,
            )

        val inAppNotificationInflater =
            InAppNotificationInflater(
                storeRegistry = storeRegistry,
                templatesManager = templatesManager,
                executors = executors,
                fileResourceProvider = { FileResourceProvider.initInstance(context, config.logger, networkMonitor) },
            )

        networkManager.addNetworkHeadersListener(evaluationManager)
        networkManager.addNetworkHeadersListener(ndEvaluationManager)

        val pipManager = PIPManager { FileResourceProvider.initInstance(context, config.logger, networkMonitor) }

        // Made on first use, on a background thread (save, delete or restore of the in-app on screen).
        // Lazy is thread safe, and loadDBAdapter opens or upgrades the database if needed.
        val displayedInAppStore by lazy {
            DisplayedInAppStore(
                dao = databaseManager.loadDBAdapter(context).displayedInAppDAO(),
                cryptHandler = cryptHandler,
                logger = config.logger,
                accountId = accountId,
            )
        }
        val inAppController =
            InAppController(
                context = context,
                config = config,
                executors = executors,
                controllerManager = controllerManager,
                callbackManager = callbackManager,
                analyticsManager = analyticsManager,
                coreMetaData = coreMetaData,
                manifestInfo = ManifestInfo.getInstance(context),
                deviceInfo = deviceInfo,
                inAppQueue =
                    StoreRegistryInAppQueue(
                        storeRegistry = storeRegistry,
                        logTag = config.accountId,
                        onQueueDropped = validationResultStack::pushValidationResult,
                    ),
                evaluationManager = evaluationManager,
                templatesManager = templatesManager,
                inAppActionHandler = inAppActionHandler,
                inAppNotificationInflater = inAppNotificationInflater,
                inAppDelayManager = inAppDelayManager,
                inAppInActionManager = inAppInActionManager,
                clock = SYSTEM,
                networkMonitor = networkMonitor,
                pipManager = pipManager,
                validationResultStack = validationResultStack,
                displayedInAppStoreProvider = { displayedInAppStore },
            )
        controllerManager.inAppController = inAppController
        callbackManager.addChangeUserCallback(inAppController)

        // Native Display (ND) gets its own controller for event-stream evaluation, decoupled from the
        // in-app controller (SDK-6055 Phase 10). EventQueueManager fans the queued event out to both.
        controllerManager.nativeDisplayController =
            NativeDisplayController(
                config = config,
                deviceInfo = deviceInfo,
                ndEvaluationManager = ndEvaluationManager,
            )

        // Close the app-launch arbitration window when the content-fetch batch settles.
        contentFetchManager.onFetchBatchComplete = {
            controllerManager.inAppController?.onAppLaunchContentFetchComplete()
        }

        val batchListener = CompositeBatchListener()
        val appLaunchListener = AppLaunchListener()
        appLaunchListener.addListener(inAppController.onAppLaunchEventSent)
        batchListener.addListener(appLaunchListener)
        batchListener.addListener(FetchInAppListener(callbackManager))
        callbackManager.batchListener = batchListener

        val taskInitFeatureFlags = executors.ioTask<Unit>()
        taskInitFeatureFlags.execute("initFeatureFlags") {
            initFeatureFlags(
                context,
                controllerManager,
                config,
                deviceInfo,
                callbackManager,
                analyticsManager,
            )
        }

        val locationManager = LocationManager(context, config, coreMetaData, baseEventQueueManager)

        val ctWorkManager = CTWorkManager(context, config)

        val pushProviders =
            PushProviders.load(
                context = context,
                config = config,
                baseDatabaseManager = databaseManager,
                validationResultStack = validationResultStack,
                analyticsManager = analyticsManager,
                controllerManager = controllerManager,
                ctWorkManager = ctWorkManager,
                clock = SYSTEM,
                pushPreviewStore = pushPreviewStore,
            )

        val networkScope = NetworkScope()

        val inboxFetchCall =
            InboxFetchCall(
                ctApiProvider = { ctApiWrapper.ctApi },
                queueHeaderBuilder = queueHeaderBuilder,
                coreMetaData = coreMetaData,
                packageName = context.packageName,
                logger = config.logger,
            )
        val inboxFetchThrottle =
            FetchThrottle(
                windowMs = Constants.INBOX_V2_THROTTLE_WINDOW_MS,
            )
        val inboxV2Fetcher =
            InboxV2Fetcher(
                endpoint = inboxFetchCall,
                throttle = inboxFetchThrottle,
                inboxV2Response = inboxV2Response,
                logger = config.logger,
            )
        val inboxV2Bridge =
            InboxV2Bridge(
                fetcher = inboxV2Fetcher,
                networkScope = networkScope,
            )

        val inboxDeleteCoordinator =
            InboxDeleteCoordinator(
                networkScope = networkScope,
                ctApiProvider = { ctApiWrapper.ctApi },
                queueHeaderBuilder = queueHeaderBuilder,
                dbAdapterProvider = { databaseManager.loadDBAdapter(context) },
                coreMetaData = coreMetaData,
                packageName = context.packageName,
                logger = config.logger,
            )
        controllerManager.inboxDeleteCoordinator = inboxDeleteCoordinator

        val activityLifeCycleManager =
            ActivityLifeCycleManager(
                context = context,
                config = config,
                analyticsManager = analyticsManager,
                coreMetaData = coreMetaData,
                sessionManager = sessionManager,
                pushProviders = pushProviders,
                callbackManager = callbackManager,
                inAppController = inAppController,
                baseEventQueueManager = baseEventQueueManager,
                executors = executors,
                clock = SYSTEM,
                inboxV2Bridge = inboxV2Bridge,
            )

        AppBackgroundObserver(
                lifecycleOwner = ProcessLifecycleOwner.get(),
                accountId = config.accountId,
                logger = config.logger,
                onAppBackground = activityLifeCycleManager::appBackgrounded,
            )
            .register()

        val loginController =
            LoginController(
                context = context,
                config = config,
                deviceInfo = deviceInfo,
                validationResultStack = validationResultStack,
                baseEventQueueManager = baseEventQueueManager,
                analyticsManager = analyticsManager,
                coreMetaData = coreMetaData,
                controllerManager = controllerManager,
                sessionManager = sessionManager,
                localDataStore = localDataStore,
                callbackManager = callbackManager,
                dbManager = databaseManager,
                ctLockManager = ctLockManager,
                loginInfoProvider = loginInfoProvider,
                contentFetchManager = contentFetchManager,
                inboxV2Bridge = inboxV2Bridge,
            )

        // SDK-6254: device-id barrier — Job 2 (device-scoped state). The device id is resolved by
        // the "resolveDeviceId" job posted near the top of this method (Job 1), which is the FIRST
        // job on the per-account serial queue. This job builds every device-id-dependent component
        // exactly once, and is posted here — after the "migratingEncryption" and "loadInAppsDao"
        // tasks — on purpose: the stores built below read migrated/decrypted data, so the encryption
        // migration must run first. The queue order is therefore:
        //     resolveDeviceId → migratingEncryption → loadInAppsDao → initDeviceScopedState → app work
        // Every app-initiated task is ordered behind this one, so it never observes a half-built
        // device-scoped state. This replaces the old main-thread CleverTapAPI.deviceIDCreated()
        // callback that DeviceInfo used to reach back into.
        //
        // ORDERING CONTRACT — do not break:
        //  1. Both jobs MUST be posted inside getCoreState(), which runs synchronously in the
        //     CleverTapAPI constructor BEFORE asyncStartup() and before the constructor returns.
        //     That is what makes them enqueue ahead of every app-initiated task: the app can only
        //     call public methods once it holds the (not-yet-returned) instance.
        //  2. Public "action" methods (pushEvent/pushProfile/onUserLogin/push-token/in-app
        //     evaluation …) all enqueue onto this SAME per-account serial queue
        //     (postAsyncSafelyTask, keyed by accountId) via EventQueueManager, so they are
        //     ordered AFTER this job and see a fully-built device-scoped state.
        //  3. Off-queue readers (e.g. InAppResponse) must keep their null-guards — the barrier
        //     orders the serial queue, it does not make these fields non-null for other threads.
        // If you move either job out of getCoreState, reorder Job 2 before the migration task, or
        // route an action method off this queue, you reintroduce the dropped-in-apps / login-race /
        // stale-encryption window this fixed.
        val deviceScopedInit = executors.postAsyncSafelyTask<Unit>()
        deviceScopedInit.execute("initDeviceScopedState") {
            // Read the device id already resolved and cached by Job 1 (resolveDeviceId), which ran
            // first on this serial queue. No re-resolution here.
            val deviceId = deviceInfo.deviceID

            // Each device-scoped component is built in its own guarded step. A failure in one
            // (e.g. a storage error while opening the in-app store) must NOT skip the others — on
            // develop these were separate serial-queue tasks, so one throwing never stopped the
            // rest; keep that isolation here (SDK-6254). Failures are logged at INFO (visible at
            // the SDK's default log level, unlike verbose) with the failing component named. The
            // ID / profile listener notifications are owned by Job 1 and are unaffected by any
            // failure here.
            //
            // This barrier is the single, once-per-instance writer of these fields (getCoreState
            // runs once per instance; this job is the only place that builds the stores / FC
            // managers). They start null in StoreRegistry/ControllerManager, so no "if null" guard
            // is needed — build them unconditionally.
            fun step(component: String, block: () -> Unit) {
                try {
                    block()
                } catch (t: Throwable) {
                    config.logger.info(
                        config.accountId + ":async_deviceID",
                        "Error building device-scoped component '$component'; continuing with the rest",
                        t,
                    )
                }
            }

            step("inAppStore") {
                val inAppStore =
                    storeProvider.provideInAppStore(
                        context = context,
                        cryptHandler = cryptHandler,
                        deviceId = deviceId!!,
                        accountId = config.accountId,
                    )
                clearInAppQueueOfPreviousAppRun(inAppStore, config)
                storeRegistry.inAppStore = inAppStore
                evaluationManager.loadSuppressedCSAndEvaluatedSSInAppsIds()
                callbackManager.addChangeUserCallback(inAppStore)
            }

            step("impressionStore") {
                val impressionStore =
                    storeProvider.provideImpressionStore(
                        context = context,
                        deviceId = deviceId!!,
                        accountId = config.accountId,
                    )
                storeRegistry.impressionStore = impressionStore
                callbackManager.addChangeUserCallback(impressionStore)
            }

            // ND stores are created lazily via storeRegistry.ndStoreProvider; prime the
            // evaluator's in-memory eval/suppressed lists now that the device id is available.
            step("ndEvaluatedSuppressedLists") { ndEvaluationManager.loadEvaluatedAndSuppressedNdIds() }

            step("inAppFCManager") {
                controllerManager.inAppFCManager =
                    InAppFCManager(
                        context = context,
                        config = config,
                        deviceId = deviceId,
                        storeRegistry = storeRegistry,
                        impressionManager = impressionManager,
                        executors = executors,
                        clock = SYSTEM,
                    )
            }

            step("ndFCManager") {
                controllerManager.ndFCManager =
                    NdFCManager(
                        config = config,
                        storeRegistry = storeRegistry,
                        impressionManager = ndImpressionManager,
                        executors = executors,
                        clock = SYSTEM,
                    )
            }

            // Inflate the local profile now that the device id is known.
            step("localProfile") { localDataStore.inflateLocalProfileAsync(context) }

            // Feature Flags / Product Config may have been created before the id resolved; set
            // their guid now if so (when created afterwards they already receive the resolved id).
            step("featureFlagsGuid") {
                controllerManager.ctFeatureFlagsController?.takeIf { it.guid.isNullOrEmpty() }?.setGuidAndInit(deviceId)
            }
            step("productConfigGuid") {
                controllerManager.ctProductConfigController
                    ?.takeIf { it.settings.guid.isNullOrEmpty() }
                    ?.setGuidAndInit(deviceId)
            }
        }

        return CoreState(
            locationManager = locationManager,
            config = config,
            coreMetaData = coreMetaData,
            databaseManager = databaseManager,
            deviceInfo = deviceInfo,
            eventMediator = eventMediator,
            localDataStore = localDataStore,
            activityLifeCycleManager = activityLifeCycleManager,
            analyticsManager = analyticsManager,
            baseEventQueueManager = baseEventQueueManager,
            cTLockManager = ctLockManager,
            callbackManager = callbackManager,
            controllerManager = controllerManager,
            inAppController = inAppController,
            evaluationManager = evaluationManager,
            ndImpressionManager = ndImpressionManager,
            ndTriggerManager = ndTriggersManager,
            ndEvaluationManager = ndEvaluationManager,
            impressionManager = impressionManager,
            loginController = loginController,
            sessionManager = sessionManager,
            validationResultStack = validationResultStack,
            mainLooperHandler = mainLooperHandler,
            networkManager = networkManager,
            networkMonitor = networkMonitor,
            pushProviders = pushProviders,
            varCache = varCache,
            parser = parser,
            cryptHandler = cryptHandler,
            storeRegistry = storeRegistry,
            templatesManager = templatesManager,
            cTVariables = ctVariables,
            executors = executors,
            inboxV2Bridge = inboxV2Bridge,
        )
    }

    /**
     * Removes the in-apps that were still waiting when the app last ran. Every app start is a new session, and a
     * waiting in-app is never shown in a later session (the iOS SDK does the same when it creates a session).
     *
     * Example: 5 copies of a campaign are waiting, the campaign is stopped, and the app is closed. On the next app
     * start the queue is emptied here, so none of the 5 copies is shown.
     *
     * This must run before [inAppStore] is given to [StoreRegistry]. Until then no other thread can read the store, so
     * a waiting in-app cannot be taken for display before it is removed. A failure here must not stop the store from
     * being set, so it is only logged.
     */
    private fun clearInAppQueueOfPreviousAppRun(inAppStore: InAppStore, config: CleverTapInstanceConfig) {
        try {
            inAppStore.removeServerSideInApps()
        } catch (e: IllegalStateException) {
            // Android 9+ throws this when the prefs file cannot be loaded. The queue then reads as empty anyway.
            config.logger.verbose(config.accountId, "Could not remove the in-apps waiting from the last app run", e)
        }
    }

    private fun initFeatureFlags(
        context: Context?,
        controllerManager: ControllerManager,
        config: CleverTapInstanceConfig,
        deviceInfo: DeviceInfo,
        callbackManager: BaseCallbackManager?,
        analyticsManager: AnalyticsManager?,
    ) {
        config.logger.verbose(
            config.accountId + ":async_deviceID",
            "Initializing Feature Flags with device Id = " + deviceInfo.deviceID,
        )
        if (config.isAnalyticsOnly) {
            config.logger.debug(config.accountId, "Feature Flag is not enabled for this instance")
        } else {
            controllerManager.ctFeatureFlagsController =
                CTFeatureFlagsFactory.getInstance(
                    context = context,
                    guid = deviceInfo.deviceID,
                    config = config,
                    callbackManager = callbackManager,
                    analyticsManager = analyticsManager,
                )
            config.logger.verbose(config.accountId + ":async_deviceID", "Feature Flags initialized")
        }
    }
}
