package com.clevertap.android.sdk.inapp

import android.content.res.Configuration
import android.os.Bundle
import android.os.Parcel
import android.os.Parcelable
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.copy
import com.clevertap.android.sdk.inapp.CTInAppNotificationMedia.Companion.create
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplateInAppData
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplateInAppData.CREATOR.createFromJson
import com.clevertap.android.sdk.utils.Clock
import com.clevertap.android.sdk.utils.getStringOrNull
import com.clevertap.android.sdk.utils.toValidColorOrFallback
import kotlin.reflect.KClass
import org.json.JSONException
import org.json.JSONObject

/**
 * An in-app notification campaign, parsed from its JSON payload. The SDK passes it to
 * [com.clevertap.android.sdk.InAppNotificationListener.onShow]; all properties are read-only.
 */
public class CTInAppNotification : Parcelable {

    /** The in-app's id from the payload (`ti`); an empty string if the payload has none. */
    public var id: String? = null
        private set

    /** The campaign id from the payload (`wzrk_id`); an empty string if the payload has none. */
    public var campaignId: String? = null
        private set

    /**
     * The template of this in-app, or [CTInAppType.UNKNOWN] for an unrecognised type. `null` for an HTML in-app whose
     * position and size match no preset layout.
     */
    public var inAppType: CTInAppType? = null
        private set

    /** `true` when the campaign is excluded from the global frequency caps (`efc` or `excludeGlobalFCaps` is 1). */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var isExcludeFromCaps: Boolean = false
        private set

    private var _actionExtras: JSONObject? = null
    /**
     * A copy of the action extras. Legacy field: it is only restored from a [Parcel] and is never set from the payload,
     * so it is `null` for in-apps built by the SDK.
     */
    public val actionExtras: JSONObject?
        get() = _actionExtras?.copy()

    private var _jsonDescription: JSONObject
    /** A copy of the JSON payload this in-app was built from. */
    public val jsonDescription: JSONObject
        get() = _jsonDescription.copy()

    /**
     * Legacy field: it is only restored from a [Parcel] and is never set from the payload, so it is `null` for in-apps
     * built by the SDK.
     */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var landscapeImageUrl: String? = null
        private set

    /** The maximum number of times per session this in-app may be shown (`mdc`); -1 when not set. */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var maxPerSession: Int = 0
        private set

    private val _buttons = ArrayList<CTInAppNotificationButton>()

    /** The buttons of a native in-app template, in payload order; empty for HTML in-apps. */
    public val buttons: List<CTInAppNotificationButton>
        get() = _buttons

    /** `true` when the in-app supports landscape orientation; `false` for HTML in-apps. */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var isLandscape: Boolean = false
        private set

    /**
     * `true` when the in-app supports portrait orientation (the default when the payload doesn't say); `false` for HTML
     * in-apps.
     */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var isPortrait: Boolean = false
        private set

    /** The title text of a native in-app template; `null` if the payload has no title object. */
    public var title: String? = null
        private set

    /** The message text of a native in-app template; `null` if the payload has no message object. */
    public var message: String? = null
        private set

    /**
     * When the in-app expires, in Unix epoch seconds (`wzrk_ttl`); defaults to two days after it was parsed
     * ([defaultTtl]).
     */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var timeToLive: Long = 0
        private set

    /** The maximum number of times per day this in-app may be shown (`tdc`); -1 when not set. */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var totalDailyCount: Int = 0
        private set

    /** The maximum number of times in total this in-app may be shown (`tlc`); -1 when not set. */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var totalLifetimeCount: Int = 0
        private set

    /** `true` for an in-app built with [CTLocalInApp] rather than sent by a campaign. */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var isLocalInApp: Boolean = false
        private set

    /**
     * `true` when a local push-permission in-app should open the notification settings if the permission was already
     * denied (see [CTLocalInApp.Builder.Builder6.setFallbackToSettings]).
     */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var fallBackToNotificationSettings: Boolean = false
        private set

    /** `true` when the in-app requests the push notification permission (`rfp`). */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var isRequestForPushPermission: Boolean = false
        private set

    /**
     * Per-campaign dismiss-gesture flag. Default to `true` when the JSON key is absent or an explicit null (parsed
     * null-safely via [org.json.JSONObject.optBoolean]).
     */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal var swipeToDismiss: Boolean = true
        private set

    internal var customTemplateData: CustomTemplateInAppData? = null
        private set

    internal var pipConfigJson: JSONObject? = null
        private set

    internal var type: String? = null
        private set

    internal var backgroundColor: String = Constants.WHITE
        private set

    internal var buttonCount: Int = 0
        private set

    internal var customExtras: JSONObject? = null
        private set

    internal var customInAppUrl: String? = null
        private set

    internal var isDarkenScreen: Boolean = false
        private set

    internal var error: String? = null

    /**
     * True when this In-App was shown again from storage after the app process was killed. It was already counted when
     * first shown, so it must not be counted again.
     */
    internal var isRestored: Boolean = false

    internal var height: Int = 0
        private set

    internal var heightPercentage: Int = 0
        private set

    internal var aspectRatio: Double = HTML_DEFAULT_ASPECT_RATIO
        private set

    /**
     * How this in-app treats the system bars, or `null` when it keeps its usual layout. Only a full-screen Advanced
     * In-App Builder (AIB) in-app has a mode: a centred 100% x 100% custom-HTML in-app with no URL, JavaScript on, and
     * no `"format": "custom-html"` (which the custom HTML editor sends; AIB sends no format), the same rule iOS uses
     * for the in-apps whose overlay runs under the system bars. Headers, footers, custom-HTML-editor in-apps, URL
     * in-apps and native templates are never affected.
     *
     * Example: `"w": {"pos": "c", "xp": 100, "yp": 100}` → [SafeAreaMode.CONTENT]; the same with `"safeArea": "none"` →
     * [SafeAreaMode.NONE]; with `"format": "custom-html"` or `"pos": "t"` → `null`.
     */
    internal var safeAreaMode: SafeAreaMode? = null
        private set

    internal var showCloseButton: Boolean = false
        private set

    internal var html: String? = null
        private set

    internal var isTablet: Boolean = false
        private set

    internal var isJsEnabled: Boolean = false
        private set

    private val _mediaList = ArrayList<CTInAppNotificationMedia>()

    internal val mediaList: List<CTInAppNotificationMedia>
        get() = _mediaList

    internal var messageColor: String = Constants.BLACK
        private set

    internal var position: Char = 0.toChar()
        private set

    internal var isShowClose: Boolean = false
        private set

    internal var titleColor: String = Constants.BLACK
        private set

    internal var isVideoSupported: Boolean = false
        private set

    internal var width: Int = 0
        private set

    internal var widthPercentage: Int = 0
        private set

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal constructor(jsonObject: JSONObject, videoSupported: Boolean) {
        isVideoSupported = videoSupported
        _jsonDescription = jsonObject
        try {
            type = jsonObject.getStringOrNull(Constants.KEY_TYPE)
            if (type == null || type == Constants.KEY_CUSTOM_HTML) {
                legacyConfigureWithJson(jsonObject)
            } else {
                configureWithJson(jsonObject)
            }
            // Take the server value when present (boolean or 0/1); absent key or explicit JSON null
            // falls back to true.
            swipeToDismiss = parseDismissFlag(jsonObject, Constants.KEY_SWIPE_TO_DISMISS)
        } catch (e: JSONException) {
            error = "Invalid JSON: ${e.localizedMessage}"
        }
    }

    private constructor(parcel: Parcel) {
        id = parcel.readString()
        campaignId = parcel.readString()
        inAppType = parcel.readValue(CTInAppType::class.java.getClassLoader()) as? CTInAppType?
        html = parcel.readString()
        isExcludeFromCaps = parcel.readByte().toInt() != 0x00
        isShowClose = parcel.readByte().toInt() != 0x00
        isDarkenScreen = parcel.readByte().toInt() != 0x00
        maxPerSession = parcel.readInt()
        totalLifetimeCount = parcel.readInt()
        totalDailyCount = parcel.readInt()
        position = parcel.readInt().toChar()
        height = parcel.readInt()
        heightPercentage = parcel.readInt()
        width = parcel.readInt()
        widthPercentage = parcel.readInt()
        _jsonDescription = JSONObject(parcel.readString() ?: EMPTY_JSON)
        error = parcel.readString()
        customExtras =
            if (parcel.readByte().toInt() == 0x00) {
                null
            } else {
                JSONObject(parcel.readString() ?: EMPTY_JSON)
            }
        _actionExtras =
            if (parcel.readByte().toInt() == 0x00) {
                null
            } else {
                JSONObject(parcel.readString() ?: EMPTY_JSON)
            }
        type = parcel.readString()
        title = parcel.readString()
        titleColor = (parcel.readString() ?: titleColor).toValidColorOrFallback(Constants.BLACK)
        backgroundColor = (parcel.readString() ?: backgroundColor).toValidColorOrFallback(Constants.WHITE)
        message = parcel.readString()
        messageColor = (parcel.readString() ?: messageColor).toValidColorOrFallback(Constants.BLACK)
        try {
            parcel.createTypedArrayList<CTInAppNotificationButton>(CTInAppNotificationButton.CREATOR)?.let {
                _buttons.addAll(it)
            }
        } catch (_: Throwable) {
            // no-op
        }
        try {
            parcel.createTypedArrayList<CTInAppNotificationMedia>(CTInAppNotificationMedia.CREATOR)?.let {
                _mediaList.addAll(it)
            }
        } catch (_: Throwable) {
            // no-op
        }
        showCloseButton = parcel.readByte().toInt() != 0x00
        buttonCount = parcel.readInt()
        isTablet = parcel.readByte().toInt() != 0x00
        customInAppUrl = parcel.readString()
        isJsEnabled = parcel.readByte().toInt() != 0x00
        isPortrait = parcel.readByte().toInt() != 0x00
        isLandscape = parcel.readByte().toInt() != 0x00
        isLocalInApp = parcel.readByte().toInt() != 0x00
        fallBackToNotificationSettings = parcel.readByte().toInt() != 0x00
        landscapeImageUrl = parcel.readString()
        timeToLive = parcel.readLong()
        customTemplateData =
            parcel.readParcelable<CustomTemplateInAppData?>(CustomTemplateInAppData::class.java.getClassLoader())
        aspectRatio = parcel.readDouble()
        isRequestForPushPermission = parcel.readByte().toInt() != 0x00
        swipeToDismiss = parcel.readByte().toInt() != 0x00
        safeAreaMode = parcel.readString()?.let { name -> SafeAreaMode.entries.firstOrNull { it.name == name } }
        pipConfigJson = _jsonDescription.optJSONObject("pip")
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeString(id)
        dest.writeString(campaignId)
        dest.writeValue(inAppType)
        dest.writeString(html)
        dest.writeByte(
            (if (this.isExcludeFromCaps) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeByte(
            (if (this.isShowClose) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeByte(
            (if (this.isDarkenScreen) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeInt(maxPerSession)
        dest.writeInt(totalLifetimeCount)
        dest.writeInt(totalDailyCount)
        dest.writeInt(position.code)
        dest.writeInt(height)
        dest.writeInt(heightPercentage)
        dest.writeInt(width)
        dest.writeInt(widthPercentage)
        dest.writeString(_jsonDescription.toString())
        dest.writeString(error)
        if (customExtras == null) {
            dest.writeByte((0x00).toByte())
        } else {
            dest.writeByte((0x01).toByte())
            dest.writeString(customExtras.toString())
        }
        if (_actionExtras == null) {
            dest.writeByte((0x00).toByte())
        } else {
            dest.writeByte((0x01).toByte())
            dest.writeString(_actionExtras.toString())
        }
        dest.writeString(type)
        dest.writeString(title)
        dest.writeString(titleColor)
        dest.writeString(backgroundColor)
        dest.writeString(message)
        dest.writeString(messageColor)
        dest.writeTypedList<CTInAppNotificationButton?>(_buttons)
        dest.writeTypedList<CTInAppNotificationMedia?>(_mediaList)
        dest.writeByte(
            (if (this.showCloseButton) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeInt(buttonCount)
        dest.writeByte(
            (if (isTablet) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeString(customInAppUrl)
        dest.writeByte(
            (if (this.isJsEnabled) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeByte(
            (if (isPortrait) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeByte(
            (if (isLandscape) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeByte(
            (if (isLocalInApp) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeByte(
            (if (fallBackToNotificationSettings) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeString(landscapeImageUrl)
        dest.writeLong(timeToLive)
        dest.writeParcelable(customTemplateData, flags)
        dest.writeDouble(aspectRatio)
        dest.writeByte(
            (if (isRequestForPushPermission) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeByte(
            (if (swipeToDismiss) {
                    0x01
                } else {
                    0x00
                })
                .toByte(),
        )
        dest.writeString(safeAreaMode?.name)
    }

    /**
     * True for the image-only native templates whose whole image is tappable. Used to tag the whole-image tap as
     * [Constants.INAPP_ELEMENT_ID_IMAGE] instead of a CTA button.
     */
    internal fun isImageOnlyInApp(): Boolean =
        inAppType == CTInAppType.CTInAppTypeCoverImageOnly ||
            inAppType == CTInAppType.CTInAppTypeHalfInterstitialImageOnly ||
            inAppType == CTInAppType.CTInAppTypeInterstitialImageOnly

    /**
     * True for HTML in-apps (including the advanced-builder media template, which is delivered as the in-app's HTML
     * content). Media-error reporting is scoped to HTML in-apps: aspect ratio only affects window sizing and isn't
     * guaranteed to be set, so gating on the in-app type is the reliable signal and still excludes native templates (so
     * a native CTA's wzrk_c2a is never misread).
     */
    internal fun isHtml(): Boolean =
        inAppType == CTInAppType.CTInAppTypeHTML ||
            inAppType == CTInAppType.CTInAppTypeCoverHTML ||
            inAppType == CTInAppType.CTInAppTypeInterstitialHTML ||
            inAppType == CTInAppType.CTInAppTypeHeaderHTML ||
            inAppType == CTInAppType.CTInAppTypeFooterHTML ||
            inAppType == CTInAppType.CTInAppTypeHalfInterstitialHTML

    internal fun getInAppMediaForOrientation(orientation: Int): CTInAppNotificationMedia? {
        var returningMedia: CTInAppNotificationMedia? = null
        for (inAppNotificationMedia in _mediaList) {
            if (orientation == inAppNotificationMedia.orientation) {
                returningMedia = inAppNotificationMedia
                break
            }
        }
        return returningMedia
    }

    internal fun createNotificationForAction(actionData: CustomTemplateInAppData?): CTInAppNotification? {
        try {
            val notificationJson = JSONObject()
            notificationJson.put(Constants.INAPP_ID_IN_PAYLOAD, id)
            notificationJson.put(Constants.NOTIFICATION_ID_TAG, campaignId)
            notificationJson.put(Constants.KEY_TYPE, InAppActionType.CUSTOM_CODE.toString())
            notificationJson.put(Constants.KEY_EFC, 1)
            notificationJson.put(Constants.KEY_EXCLUDE_GLOBAL_CAPS, 1)
            notificationJson.put(Constants.KEY_WZRK_TTL, timeToLive)

            if (_jsonDescription.has(Constants.INAPP_WZRK_PIVOT)) {
                notificationJson.put(
                    Constants.INAPP_WZRK_PIVOT,
                    _jsonDescription.optString(
                        Constants.INAPP_WZRK_PIVOT,
                    ),
                )
            }

            if (_jsonDescription.has(Constants.INAPP_WZRK_CGID)) {
                notificationJson.put(
                    Constants.INAPP_WZRK_CGID,
                    _jsonDescription.optString(
                        Constants.INAPP_WZRK_CGID,
                    ),
                )
            }

            val notification = CTInAppNotification(notificationJson, isVideoSupported)
            notification.setCustomTemplateData(actionData)
            return notification
        } catch (_: JSONException) {
            return null
        }
    }

    internal fun setCustomTemplateData(inAppData: CustomTemplateInAppData?) {
        customTemplateData = inAppData
        inAppData?.writeFieldsToJson(_jsonDescription)
    }

    private fun configureWithJson(jsonObject: JSONObject) {
        try {
            id = jsonObject.optString(Constants.INAPP_ID_IN_PAYLOAD, "")
            campaignId = jsonObject.optString(Constants.NOTIFICATION_ID_TAG, "")
            type = jsonObject.getString(Constants.KEY_TYPE) // won't be null based on constructor
            isLocalInApp = jsonObject.optBoolean(CTLocalInApp.Companion.IS_LOCAL_INAPP, false)
            fallBackToNotificationSettings =
                jsonObject.optBoolean(
                    CTLocalInApp.Companion.FALLBACK_TO_NOTIFICATION_SETTINGS,
                    false,
                )
            isExcludeFromCaps =
                jsonObject.optInt(Constants.KEY_EFC, -1) == 1 ||
                    jsonObject.optInt(Constants.KEY_EXCLUDE_GLOBAL_CAPS, -1) == 1
            totalLifetimeCount = jsonObject.optInt(Constants.KEY_TLC, -1)
            totalDailyCount = jsonObject.optInt(Constants.KEY_TDC, -1)
            maxPerSession = jsonObject.optInt(Constants.INAPP_MAX_DISPLAY_COUNT, -1)
            inAppType = CTInAppType.fromString(type)
            isTablet = jsonObject.optBoolean(Constants.KEY_IS_TABLET, false)
            backgroundColor =
                jsonObject
                    .optString(
                        Constants.KEY_BG,
                        backgroundColor,
                    )
                    .toValidColorOrFallback(Constants.WHITE)
            isPortrait =
                !jsonObject.has(Constants.KEY_PORTRAIT) ||
                    jsonObject.getBoolean(
                        Constants.KEY_PORTRAIT,
                    )
            isLandscape = jsonObject.optBoolean(Constants.KEY_LANDSCAPE, false)
            timeToLive = jsonObject.optLong(Constants.WZRK_TIME_TO_LIVE, defaultTtl())

            val titleObject = jsonObject.optJSONObject(Constants.KEY_TITLE)
            if (titleObject != null) {
                title = titleObject.optString(Constants.KEY_TEXT, "")
                titleColor =
                    titleObject
                        .optString(
                            Constants.KEY_COLOR,
                            titleColor,
                        )
                        .toValidColorOrFallback(Constants.BLACK)
            }

            val msgObject = jsonObject.optJSONObject(Constants.KEY_MESSAGE)
            if (msgObject != null) {
                message = msgObject.optString(Constants.KEY_TEXT, "")
                messageColor =
                    msgObject
                        .optString(
                            Constants.KEY_COLOR,
                            messageColor,
                        )
                        .toValidColorOrFallback(Constants.BLACK)
            }

            showCloseButton = jsonObject.optBoolean(Constants.KEY_HIDE_CLOSE, false)

            val media = jsonObject.optJSONObject(Constants.KEY_MEDIA)
            if (media != null) {
                val portraitMedia = create(media, Configuration.ORIENTATION_PORTRAIT)
                if (portraitMedia != null) {
                    _mediaList.add(portraitMedia)
                }
            }

            val mediaLandscape = jsonObject.optJSONObject(Constants.KEY_MEDIA_LANDSCAPE)
            if (mediaLandscape != null) {
                val landscapeMedia = create(mediaLandscape, Configuration.ORIENTATION_LANDSCAPE)
                if (landscapeMedia != null) {
                    _mediaList.add(landscapeMedia)
                }
            }

            val buttonArray = jsonObject.optJSONArray(Constants.KEY_BUTTONS)
            if (buttonArray != null) {
                for (i in 0..<buttonArray.length()) {
                    val buttonJson = buttonArray.optJSONObject(i)
                    if (buttonJson != null) {
                        _buttons.add(CTInAppNotificationButton(buttonJson))
                        buttonCount++
                    }
                }
            }
            isRequestForPushPermission = jsonObject.optBoolean(Constants.KEY_REQUEST_FOR_NOTIFICATION_PERMISSION, false)
            customTemplateData = createFromJson(jsonObject)
            pipConfigJson = jsonObject.optJSONObject("pip")

            when (inAppType) {
                CTInAppType.CTInAppTypeFooter,
                CTInAppType.CTInAppTypeHeader,
                CTInAppType.CTInAppTypeCover,
                CTInAppType.CTInAppTypeHalfInterstitial -> {
                    for (inAppMedia in _mediaList) {
                        if (inAppMedia.isAudio() || inAppMedia.isVideo()) {
                            inAppMedia.mediaUrl = ""
                            Logger.d("Unable to download media. Video/audio not supported for this template")
                        }
                    }
                }

                CTInAppType.CTInAppTypeCoverImageOnly,
                CTInAppType.CTInAppTypeHalfInterstitialImageOnly,
                CTInAppType.CTInAppTypeInterstitialImageOnly -> {
                    if (_mediaList.isEmpty()) {
                        error = "No media type for template"
                    }
                }

                CTInAppType.CTInAppTypePIP -> {
                    if (_mediaList.isEmpty()) {
                        error = "PIP type requires media"
                    }
                }

                else -> {
                    // do nothing
                }
            }
        } catch (e: JSONException) {
            error = "Invalid JSON: ${e.localizedMessage}"
        }
    }

    private fun legacyConfigureWithJson(jsonObject: JSONObject) {
        val b: Bundle = getBundleFromJsonObject(jsonObject)
        if (!validateNotifBundle(b)) {
            error = "Invalid JSON"
            return
        }
        try {
            id = jsonObject.optString(Constants.INAPP_ID_IN_PAYLOAD, "")
            campaignId = jsonObject.optString(Constants.NOTIFICATION_ID_TAG, "")
            isExcludeFromCaps =
                jsonObject.optInt(Constants.KEY_EFC, -1) == 1 ||
                    jsonObject.optInt(
                        Constants.KEY_EXCLUDE_GLOBAL_CAPS,
                        -1,
                    ) == 1
            totalLifetimeCount = jsonObject.optInt(Constants.KEY_TLC, -1)
            totalDailyCount = jsonObject.optInt(Constants.KEY_TDC, -1)
            isJsEnabled = jsonObject.optBoolean(Constants.INAPP_JS_ENABLED, false)
            timeToLive = jsonObject.optLong(Constants.WZRK_TIME_TO_LIVE, defaultTtl())
            isRequestForPushPermission = jsonObject.optBoolean(Constants.KEY_REQUEST_FOR_NOTIFICATION_PERMISSION, false)

            val data = jsonObject.optJSONObject(Constants.INAPP_DATA_TAG)
            if (data != null) {
                html = data.getString(Constants.INAPP_HTML_TAG)
                customInAppUrl = data.optString(Constants.KEY_URL, "")
                customExtras =
                    if (data.optJSONObject(Constants.KEY_KV) != null) {
                        data.getJSONObject(Constants.KEY_KV)
                    } else {
                        JSONObject()
                    }

                val displayParams = jsonObject.optJSONObject(Constants.INAPP_WINDOW)
                if (displayParams != null) {
                    isDarkenScreen = displayParams.getBoolean(Constants.INAPP_NOTIF_DARKEN_SCREEN)
                    isShowClose = displayParams.getBoolean(Constants.INAPP_NOTIF_SHOW_CLOSE)
                    position = displayParams.getString(Constants.INAPP_POSITION)[0]
                    width = displayParams.optInt(Constants.INAPP_X_DP, 0)
                    widthPercentage = displayParams.optInt(Constants.INAPP_X_PERCENT, 0)
                    height = displayParams.optInt(Constants.INAPP_Y_DP, 0)
                    heightPercentage = displayParams.optInt(Constants.INAPP_Y_PERCENT, 0)
                    maxPerSession = displayParams.optInt(Constants.INAPP_MAX_DISPLAY_COUNT, -1)
                    aspectRatio =
                        displayParams.optDouble(
                            Constants.INAPP_ASPECT_RATIO,
                            HTML_DEFAULT_ASPECT_RATIO,
                        )
                    if (aspectRatio <= 0.0f) {
                        aspectRatio = HTML_DEFAULT_ASPECT_RATIO
                    }
                }

                if (html != null) {
                    when (position) {
                        't' -> {
                            if (
                                aspectRatio != -1.0 ||
                                    (widthPercentage == FULL_SIZE_PERCENT &&
                                        heightPercentage <= BANNER_MAX_HEIGHT_PERCENT)
                            ) {
                                inAppType = CTInAppType.CTInAppTypeHeaderHTML
                            }
                        }

                        'b' -> {
                            if (
                                aspectRatio != -1.0 ||
                                    (widthPercentage == FULL_SIZE_PERCENT &&
                                        heightPercentage <= BANNER_MAX_HEIGHT_PERCENT)
                            ) {
                                inAppType = CTInAppType.CTInAppTypeFooterHTML
                            }
                        }

                        'c' -> {
                            if (
                                widthPercentage == HTML_INTERSTITIAL_WIDTH_PERCENT &&
                                    heightPercentage == HTML_INTERSTITIAL_HEIGHT_PERCENT
                            ) {
                                inAppType = CTInAppType.CTInAppTypeInterstitialHTML
                            } else if (widthPercentage == FULL_SIZE_PERCENT && heightPercentage == FULL_SIZE_PERCENT) {
                                inAppType = CTInAppType.CTInAppTypeCoverHTML
                            } else if (
                                widthPercentage == HTML_INTERSTITIAL_WIDTH_PERCENT &&
                                    heightPercentage == HTML_HALF_INTERSTITIAL_HEIGHT_PERCENT
                            ) {
                                inAppType = CTInAppType.CTInAppTypeHalfInterstitialHTML
                            }
                        }
                    }
                    safeAreaMode = resolveSafeAreaMode(jsonObject)
                }
            }
        } catch (_: JSONException) {
            error = "Invalid JSON"
        }
    }

    /**
     * The safe-area mode for a full-screen AIB in-app, `null` for anything else. Runs after [inAppType] and
     * [customInAppUrl] are set. The `safeArea` key sits at the root of the in-app payload ([inAppJson]), next to
     * `tap_outside_dismiss`, where the iOS SDK reads it too; a missing or unknown value is [SafeAreaMode.CONTENT], as
     * on iOS.
     *
     * JavaScript must be on: the page gets the insets, and in content mode is moved clear of the system UI, by a
     * script. Without it the in-app keeps today's letterboxed layout rather than run edge to edge with nothing moved.
     */
    private fun resolveSafeAreaMode(inAppJson: JSONObject): SafeAreaMode? {
        val isFullScreen = inAppType == CTInAppType.CTInAppTypeCoverHTML
        val isScriptedInlineHtml = customInAppUrl.isNullOrEmpty() && isJsEnabled
        val isCustomHtmlEditor = inAppJson.optString(SafeAreaMode.FORMAT_KEY) == Constants.KEY_CUSTOM_HTML
        if (!isFullScreen || !isScriptedInlineHtml || isCustomHtmlEditor) {
            return null
        }
        return SafeAreaMode.fromWireValue(inAppJson.optString(SafeAreaMode.PAYLOAD_KEY, ""))
    }

    private fun isKeyValid(b: Bundle, key: String?, type: KClass<*>): Boolean {
        return b.containsKey(key) && type.isInstance(b.get(key))
    }

    private fun validateNotifBundle(notif: Bundle): Boolean {
        try {
            val w = notif.getBundle(Constants.INAPP_WINDOW)
            val d = notif.getBundle("d")
            if (w == null || d == null) {
                return false
            }

            // Check that either xdp or xp is set
            if (!isKeyValid(w, Constants.INAPP_X_DP, Integer::class)) {
                if (!isKeyValid(w, Constants.INAPP_X_PERCENT, Integer::class)) {
                    return false
                }
            }

            // Check that either ydp or yp is set
            if (!isKeyValid(w, Constants.INAPP_Y_DP, Integer::class)) {
                if (!isKeyValid(w, Constants.INAPP_Y_PERCENT, Integer::class)) {
                    return false
                }
            }

            // Check that dk is set
            if (!(isKeyValid(w, Constants.INAPP_NOTIF_DARKEN_SCREEN, Boolean::class))) {
                return false
            }

            // Check that sc is set
            if (!(isKeyValid(w, Constants.INAPP_NOTIF_SHOW_CLOSE, Boolean::class))) {
                return false
            }

            // Check that html is set
            if (!(isKeyValid(d, Constants.INAPP_HTML_TAG, String::class))) {
                return false
            }

            // Check that pos contains the right value
            if ((isKeyValid(w, Constants.INAPP_POSITION, String::class))) {
                val pos = w.getString(Constants.INAPP_POSITION)!![0]
                when (pos) {
                    Constants.INAPP_POSITION_TOP,
                    Constants.INAPP_POSITION_RIGHT,
                    Constants.INAPP_POSITION_BOTTOM,
                    Constants.INAPP_POSITION_LEFT,
                    Constants.INAPP_POSITION_CENTER -> {}

                    else -> return false
                }
            } else {
                return false
            }

            return true
        } catch (t: Throwable) {
            Logger.v("Failed to parse in-app notification!", t)
            return false
        }
    }

    public companion object {
        /** Sentinel aspect ratio meaning an HTML in-app has no aspect ratio set. */
        @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val HTML_DEFAULT_ASPECT_RATIO: Double = -1.0

        private const val EMPTY_JSON = "{}"

        // HTML in-app size presets (percent of the screen) that select the CTInAppType.
        private const val FULL_SIZE_PERCENT = 100
        private const val BANNER_MAX_HEIGHT_PERCENT = 30
        private const val HTML_INTERSTITIAL_WIDTH_PERCENT = 90
        private const val HTML_INTERSTITIAL_HEIGHT_PERCENT = 85
        private const val HTML_HALF_INTERSTITIAL_HEIGHT_PERCENT = 50

        /** [Parcelable.Creator] that restores a [CTInAppNotification] from a [Parcel]. */
        @JvmField
        public val CREATOR: Parcelable.Creator<CTInAppNotification> =
            object : Parcelable.Creator<CTInAppNotification> {
                override fun createFromParcel(`in`: Parcel): CTInAppNotification {
                    return CTInAppNotification(`in`)
                }

                override fun newArray(size: Int): Array<CTInAppNotification?> {
                    return arrayOfNulls<CTInAppNotification>(size)
                }
            }

        /**
         * Returns the expiry used when an in-app payload has no `wzrk_ttl`: two days from now.
         *
         * @return the default expiry, in Unix epoch seconds
         */
        @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @JvmStatic
        internal fun defaultTtl(): Long {
            return (Clock.SYSTEM.currentTimeMillis() + 2 * Constants.ONE_DAY_IN_MILLIS) / 1000
        }

        /**
         * Parses a per-campaign dismiss-gesture flag. Uses the server value when present as a real boolean or as 0/1 (1
         * -> true, 0 -> false). A missing key, an explicit JSON null, or any other/unparseable value falls back to
         * true.
         */
        private fun parseDismissFlag(json: JSONObject, key: String): Boolean {
            return when (val value = json.opt(key)) {
                is Boolean -> value
                is Number -> value.toInt() != 0
                else -> true // absent, JSONObject.NULL, or unexpected type
            }
        }

        private fun getBundleFromJsonObject(notif: JSONObject): Bundle {
            val b = Bundle()
            val iterator: MutableIterator<*> = notif.keys()
            while (iterator.hasNext()) {
                val key = iterator.next() as String
                try {
                    val value = notif.get(key)
                    if (value is String) {
                        b.putString(key, value)
                    } else if (value is Char) {
                        b.putChar(key, value)
                    } else if (value is Int) {
                        b.putInt(key, value)
                    } else if (value is Float) {
                        b.putFloat(key, value)
                    } else if (value is Double) {
                        b.putDouble(key, value)
                    } else if (value is Long) {
                        b.putLong(key, value)
                    } else if (value is Boolean) {
                        b.putBoolean(key, value)
                    } else if (value is JSONObject) {
                        b.putBundle(key, getBundleFromJsonObject(value))
                    }
                } catch (_: JSONException) {
                    Logger.v("Key had unknown object. Discarding")
                }
            }
            return b
        }
    }
}
