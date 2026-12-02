package com.clevertap.android.sdk.inapp.data

import android.content.res.Configuration
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.inapp.CTInAppNotificationMedia
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplateInAppData.CREATOR.createFromJson
import com.clevertap.android.sdk.inapp.customtemplates.TemplatesManager
import com.clevertap.android.sdk.inapp.evaluation.LimitAdapter
import com.clevertap.android.sdk.network.ContentFetchItem
import com.clevertap.android.sdk.orEmptyArray
import com.clevertap.android.sdk.safeGetJSONArrayOrNullIfEmpty
import com.clevertap.android.sdk.safeGetJSONObjectListOrEmpty
import com.clevertap.android.sdk.toList
import org.json.JSONArray
import org.json.JSONObject

object InAppDelayConstants{
    const val INAPP_DELAY_AFTER_TRIGGER = "delayAfterTrigger"
    const val INAPP_DEFAULT_DELAY_SECONDS = 0
    const val INAPP_MIN_DELAY_SECONDS = 1
    const val INAPP_MAX_DELAY_SECONDS = 1200
}

/**
 * Constants for in-action in-apps feature
 */
object InAppInActionConstants {
    const val INAPP_INACTION_DURATION = "inactionDuration"
    const val INAPP_DEFAULT_INACTION_SECONDS = 0
    const val INAPP_MIN_INACTION_SECONDS = 1
    const val INAPP_MAX_INACTION_SECONDS = 1200
}

/**
 * Class that wraps functionality for response and return relevant methods to get data
 */
internal class InAppResponseAdapter(
    responseJson: JSONObject,
    templatesManager: TemplatesManager
) {

    companion object {

        private const val IN_APP_DEFAULT_DAILY = 10
        private const val IN_APP_DEFAULT_SESSION = 10

        private const val IN_APP_SESSION_KEY = Constants.INAPP_MAX_PER_SESSION_KEY
        private const val IN_APP_DAILY_KEY = Constants.INAPP_MAX_PER_DAY_KEY

        @JvmStatic
        fun getListOfWhenLimits(limitJSON: JSONObject): List<LimitAdapter> {
            val frequencyLimits = limitJSON.optJSONArray(Constants.INAPP_FC_LIMITS).orEmptyArray()

            return frequencyLimits.toList<JSONObject>().map { LimitAdapter(it) }.toMutableList()
        }
    }

    // ------------------------------------------------------------------------- //
    //  delayAfterTrigger ALWAYS comes WITH content - it's a display delay       //
    //  inactionDuration ALWAYS comes WITHOUT content - need to fetch after timer//
    //  An in-app can have EITHER delay OR in-action, NEVER both initially       //
    //  After in-action fetch, the returned content CAN have delayAfterTrigger   //
    //  Client-Side (inapp_notifs_cs) does NOT support inactionDuration          //
    // ------------------------------------------------------------------------- //

    // Legacy in-apps: supports immediate + delayed durations
    private val legacyInApps: Pair<Boolean, List<JSONObject>> =
        responseJson.safeGetJSONObjectListOrEmpty(Constants.INAPP_JSON_RESPONSE_KEY)
    val partitionedLegacyInApps: DurationPartitionedInApps.ImmediateAndDelayed =
        InAppDurationPartitioner.partitionLegacyInApps(legacyInApps.second)

    // Legacy metadata in-apps: supports inAction duration only
    private val legacyMetaInApps: Pair<Boolean, List<JSONObject>> =
        responseJson.safeGetJSONObjectListOrEmpty(Constants.INAPP_NOTIFS_META_KEY)
    val partitionedLegacyMetaInApps: DurationPartitionedInApps.InActionOnly =
        InAppDurationPartitioner.partitionLegacyMetaInApps(legacyMetaInApps.second)

    // Client-side in-apps: supports immediate + delayed durations
    private val clientSideInApps: Pair<Boolean, List<JSONObject>> =
        responseJson.safeGetJSONObjectListOrEmpty(Constants.INAPP_NOTIFS_KEY_CS)
    val partitionedClientSideInApps: DurationPartitionedInApps.ImmediateAndDelayed =
        InAppDurationPartitioner.partitionClientSideInApps(clientSideInApps.second)

    // True when the response carries `inapp_notifs_cs`, even as an empty array. An empty array is the
    // server saying "no client-side campaign is running", which is different from the key being absent.
    val hasClientSideInAppsKey: Boolean = clientSideInApps.first

    // Server-side metadata in-apps: supports unknown + inAction durations
    private val serverSideInApps: Pair<Boolean, List<JSONObject>> =
        responseJson.safeGetJSONObjectListOrEmpty(Constants.INAPP_NOTIFS_KEY_SS)
    val partitionedServerSideInAppsMeta: DurationPartitionedInApps.UnknownAndInAction =
        InAppDurationPartitioner.partitionServerSideMetaInApps(serverSideInApps.second)

    // App-launch server-side in-apps: supports immediate + delayed durations
    private val appLaunchServerSideInApps: Pair<Boolean, List<JSONObject>> =
        responseJson.safeGetJSONObjectListOrEmpty(Constants.INAPP_NOTIFS_APP_LAUNCHED_KEY)
    val partitionedAppLaunchServerSideInApps: DurationPartitionedInApps.ImmediateAndDelayed =
        InAppDurationPartitioner.partitionAppLaunchServerSideInApps(appLaunchServerSideInApps.second)

    // App-launch server-side metadata in-apps: supports inAction duration only
    private val appLaunchServerSideMetaInApps: Pair<Boolean, List<JSONObject>> =
        responseJson.safeGetJSONObjectListOrEmpty(Constants.INAPP_NOTIFS_APP_LAUNCHED_META_KEY)
    val partitionedAppLaunchServerSideMetaInApps: DurationPartitionedInApps.InActionOnly =
        InAppDurationPartitioner.partitionAppLaunchServerSideMetaInApps(
            appLaunchServerSideMetaInApps.second
        )

    private val preloadImages: List<String>
    private val preloadGifs: List<String>
    private val preloadFiles: List<String>
    val preloadAssets: List<String>
    val preloadAssetsMeta: List<Pair<String, CtCacheType>>

    init {
        val imageList = mutableListOf<String>()
        val gifList = mutableListOf<String>()
        val filesList = mutableListOf<String>()

        fetchMediaUrls(
            imageList = imageList,
            gifList = gifList
        )
        fetchFilesUrlsForTemplates(
            filesList = filesList,
            templatesManager = templatesManager
        )

        preloadImages = imageList
        preloadGifs = gifList
        preloadFiles = filesList

        preloadAssets = imageList + gifList + filesList
        preloadAssetsMeta = (imageList.map { Pair(it, CtCacheType.IMAGE) } +
                gifList.map { Pair(it, CtCacheType.GIF) } +
                filesList.map {
                    Pair(it, CtCacheType.FILES)
                }).distinctBy { it.first }
    }

    private fun fetchMediaUrls(
        imageList: MutableList<String>,
        gifList: MutableList<String>
    ) {
        if (clientSideInApps.first) {
            clientSideInApps.second.forEach { jsonObject ->
                val portrait = jsonObject.optJSONObject(Constants.KEY_MEDIA)

                if (portrait != null) {
                    val portraitMedia = CTInAppNotificationMedia.create(
                        portrait,
                        Configuration.ORIENTATION_PORTRAIT
                    )

                    if (portraitMedia != null && portraitMedia.mediaUrl.isNotBlank()) {
                        if (portraitMedia.isImage()) {
                            imageList.add(portraitMedia.mediaUrl)
                        } else if (portraitMedia.isGIF()) {
                            gifList.add(portraitMedia.mediaUrl)
                        }
                    }
                }
                val landscape = jsonObject.optJSONObject(Constants.KEY_MEDIA_LANDSCAPE)
                if (landscape != null) {
                    val landscapeMedia = CTInAppNotificationMedia.create(landscape, Configuration.ORIENTATION_LANDSCAPE)

                    if (landscapeMedia != null && landscapeMedia.mediaUrl.isNotBlank()) {
                        if (landscapeMedia.isImage()) {
                            imageList.add(landscapeMedia.mediaUrl)
                        } else if (landscapeMedia.isGIF()) {
                            gifList.add(landscapeMedia.mediaUrl)
                        }
                    }
                }
            }
        }
    }

    private fun fetchFilesUrlsForTemplates(
        filesList: MutableList<String>,
        templatesManager: TemplatesManager
    ) {
        if (clientSideInApps.first) {
            clientSideInApps.second.forEach { inApp ->
                createFromJson(inApp)?.getFileArgsUrls(templatesManager, filesList)
            }
        }
    }

    val inAppsPerSession: Int = responseJson.optInt(IN_APP_SESSION_KEY, IN_APP_DEFAULT_SESSION)

    val inAppsPerDay: Int = responseJson.optInt(IN_APP_DAILY_KEY, IN_APP_DEFAULT_DAILY)

    val inAppMode: String = responseJson.optString(Constants.INAPP_DELIVERY_MODE_KEY, "")

    val staleInApps: Pair<Boolean, JSONArray?> = responseJson.safeGetJSONArrayOrNullIfEmpty(Constants.INAPP_NOTIFS_STALE_KEY)

    // content_fetch directives on this response, parsed to typed items (empty if absent). Downstream
    // (arbitration) consumes these instead of re-reading the raw JSON by key.
    val contentFetchItems: List<ContentFetchItem> =
        responseJson.optJSONArray(Constants.CONTENT_FETCH_JSON_RESPONSE_KEY)
            ?.let { ContentFetchItem.listFrom(it) } ?: emptyList()
}

enum class CtCacheType {
    IMAGE, GIF, FILES
}


