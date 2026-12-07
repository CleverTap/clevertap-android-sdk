package com.clevertap.android.sdk.network

import android.content.Context
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.ControllerManager
import com.clevertap.android.sdk.CoreMetaData
import com.clevertap.android.sdk.DeviceInfo
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.areAppNotificationsEnabled
import com.clevertap.android.sdk.db.BaseDatabaseManager
import com.clevertap.android.sdk.login.IdentityRepoFactory
import com.clevertap.android.sdk.utils.CTJsonConverter
import com.clevertap.android.sdk.validation.ValidationResultStack
import org.json.JSONException
import org.json.JSONObject

/** Int value of [CleverTapAPI.LogLevel.VERBOSE]. */
private const val DEBUG_LEVEL_VERBOSE = 3

/** Generates JsonObject of the header to be sent with the request for clevertap apis */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class QueueHeaderBuilder(
    private val context: Context,
    private val config: CleverTapInstanceConfig,
    private val coreMetaData: CoreMetaData,
    private val controllerManager: ControllerManager,
    private val deviceInfo: DeviceInfo,
    private val arpRepo: ArpRepo,
    private val ijRepo: IJRepo,
    private val databaseManager: BaseDatabaseManager,
    private val validationResultStack: ValidationResultStack,
    private val firstRequestTs: () -> Int,
    private val lastRequestTs: () -> Int,
    private val logger: ILogger,
) {
    fun buildHeader(caller: String?): JSONObject? {
        val accountId = config.accountId
        val token = config.accountToken
        if (accountId == null || token == null) {
            logger.debug(config.accountId, "Account ID/token not found, unable to configure queue request")
            return null
        }
        try {
            val header = JSONObject()
            addCaller(header, caller)
            addDeviceId(header)
            addType(header)
            // One read of the notification setting per header, shared by pushStatus in af and ddnd.
            val notificationsEnabled = context.areAppNotificationsEnabled()
            addAppFields(header, notificationsEnabled)
            addIJ(header)
            addConfigFields(header)
            addIdentities(header)
            addDoNotDisturb(header, notificationsEnabled)
            addBackgroundPing(header)
            addRenderedTargetList(header)
            addInstallReferrerData(header)
            addFirstRequestInSession(header)
            addFreshAppLaunch(header)
            addDebugFlag(header)
            addARP(header)
            addReferrerInfo(header)
            addWzrkParams(header)
            addInAppFC(header)
            addNdFC(header)
            return header
        } catch (e: JSONException) {
            logger.verbose(config.accountId, "CommsManager: Failed to attach header", e)
            return null
        }
    }

    private fun addCaller(header: JSONObject, caller: String?) {
        if (caller != null) {
            header.put(Constants.D_SRC, caller)
        }
    }

    private fun addDeviceId(header: JSONObject) {
        val deviceId = deviceInfo.deviceID
        if (!deviceId.isNullOrEmpty()) {
            header.put("g", deviceId)
        } else {
            logger.verbose(
                config.accountId,
                "CRITICAL: Couldn't finalise on a device ID! Using error device ID instead!",
            )
        }
    }

    private fun addType(header: JSONObject) {
        header.put("type", "meta")
    }

    private fun addAppFields(header: JSONObject, notificationsEnabled: Boolean) {
        deviceInfo.refreshPushStatus(notificationsEnabled)
        val appFields = deviceInfo.appLaunchedFields
        // These can't change while the app runs, so leave them out once a request has delivered them.
        if (deviceInfo.isLaunchFieldsSent) {
            CTJsonConverter.LAUNCH_AF_KEYS.forEach { appFields.remove(it) }
        }
        if (coreMetaData.isWebInterfaceInitializedExternally) {
            appFields.put("wv_init", true)
        }
        header.put("af", appFields)
    }

    private fun addIJ(header: JSONObject) {
        val i = ijRepo.getI(context)
        if (i > 0) {
            header.put("_i", i)
        }
        val j = ijRepo.getJ(context)
        if (j > 0) {
            header.put("_j", j)
        }
    }

    private fun addConfigFields(header: JSONObject) {
        val accountId = config.accountId
        val token = config.accountToken
        header.apply {
            put("id", accountId)
            put("tk", token)
            put("l_ts", lastRequestTs())
            put("f_ts", firstRequestTs())
        }
    }

    private fun addIdentities(header: JSONObject) {
        header.put("ct_pi", IdentityRepoFactory.getRepo(context, config, validationResultStack).identitySet.toString())
    }

    private fun addDoNotDisturb(header: JSONObject, notificationsEnabled: Boolean) {
        header.put(
            "ddnd",
            !(notificationsEnabled &&
                (controllerManager.pushProviders?.isNotificationSupported ?: true)),
        )
    }

    private fun addBackgroundPing(header: JSONObject) {
        if (coreMetaData.isBgPing) {
            header.put("bk", 1)
            coreMetaData.isBgPing = false
        }
    }

    private fun addRenderedTargetList(header: JSONObject) {
        val pushIds = databaseManager.loadDBAdapter(context).fetchPushNotificationIds()
        header.put("rtl", CTJsonConverter.pushIdsToJSONArray(pushIds))
    }

    private fun addInstallReferrerData(header: JSONObject) {
        if (!coreMetaData.isInstallReferrerDataSent) {
            header.put("rct", coreMetaData.referrerClickTime)
            header.put("ait", coreMetaData.appInstallTime)
        }
    }

    private fun addFirstRequestInSession(header: JSONObject) {
        header.put("frs", coreMetaData.isFirstRequestInSession)
        coreMetaData.isFirstRequestInSession = false
    }

    private fun addFreshAppLaunch(header: JSONObject) {
        header.put(Constants.META_FRESH_APP_LAUNCH, coreMetaData.isFreshAppLaunch)
    }

    private fun addDebugFlag(header: JSONObject) {
        if (CleverTapAPI.getDebugLevel() == DEBUG_LEVEL_VERBOSE) {
            header.put("debug", true)
        }
    }

    private fun addARP(header: JSONObject) {
        try {
            val arp = arpRepo.getARP(context)
            if (arp != null && arp.length() > 0) {
                header.put("arp", arp)
            }
        } catch (e: JSONException) {
            logger.verbose(config.accountId, "Failed to attach ARP", e)
        }
    }

    private fun addReferrerInfo(header: JSONObject) {
        try {
            val ref = buildReferrer()

            if (ref.length() > 0) {
                header.put("ref", ref)
            }
        } catch (e: JSONException) {
            logger.verbose(config.accountId, "Failed to attach ref", e)
        }
    }

    private fun buildReferrer(): JSONObject {
        return JSONObject().apply {
            coreMetaData.source?.let { put("us", it) }
            coreMetaData.medium?.let { put("um", it) }
            coreMetaData.campaign?.let { put("uc", it) }
        }
    }

    private fun addWzrkParams(header: JSONObject) {
        val wzrkParams = coreMetaData.wzrkParams
        if (wzrkParams != null && wzrkParams.length() > 0) {
            header.put("wzrk_ref", wzrkParams)
        }
    }

    private fun addInAppFC(header: JSONObject) {
        controllerManager.inAppFCManager?.let {
            Logger.v("Attaching InAppFC to Header")
            header.put("imp", it.shownTodayCount)
            header.put("tlc", it.getInAppsCount(context))
        }
            ?: logger.verbose(
                config.accountId,
                "controllerManager.getInAppFCManager() is NULL, not Attaching InAppFC to Header",
            )
    }

    /**
     * Native Display (ND) frequency-cap counters (SDK-6055). Mirrors [addInAppFC] but in ND's own keyspace: `ndmp` =
     * SDK's ND render count today, `ndtlc` = [[ti, today, lifetime], ...]. The `adUnit_eval` / `adUnit_suppressed` meta
     * are attached separately by the ND evaluator's NetworkHeadersListener (they are populated by local evaluation, not
     * by the counter store).
     */
    private fun addNdFC(header: JSONObject) {
        controllerManager.ndFCManager?.let {
            Logger.v("Attaching NdFC to Header")
            header.put(Constants.ND_MAX_PER_DAY_KEY, it.shownTodayCount)
            header.put(Constants.ND_TARGET_SHOWN_LIST, it.getNdCounts())
        }
            ?: logger.verbose(
                config.accountId,
                "controllerManager.getNdFCManager() is NULL, not Attaching NdFC to Header",
            )
    }
}
