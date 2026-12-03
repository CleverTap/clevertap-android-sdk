package com.clevertap.android.sdk.pushnotification

import androidx.annotation.RestrictTo

/**
 * Push constants. Only [FCM] is public API: pass it wherever the SDK takes a [PushType] for Firebase Cloud Messaging,
 * for example `getDevicePushToken(PushConstants.FCM)`. The other members are SDK-internal.
 */
public object PushConstants {

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) public const val LOG_TAG: String = "PushProvider"

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) public const val FCM_LOG_TAG: String = "FCM"

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) public const val FCM_DELIVERY_TYPE: String = "fcm"

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    public const val CT_FIREBASE_PROVIDER_CLASS: String =
        "com.clevertap.android.sdk.pushnotification.fcm.FcmPushProvider"

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    public const val FIREBASE_SDK_CLASS: String = "com.google.firebase.messaging.FirebaseMessagingService"

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) public const val FCM_PROPERTY_REG_ID: String = "fcm_token"

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) public const val FCM_PUSH_TYPE: String = "FCM"

    /**
     * The Firebase Cloud Messaging push type. Public API, as in 8.x (SDK-6444), the counterpart of the HMS SDK's
     * `HmsConstants.HPS`.
     */
    @JvmField
    public val FCM: PushType =
        PushType(
            type = FCM_DELIVERY_TYPE,
            prefKey = FCM_PROPERTY_REG_ID,
            className = CT_FIREBASE_PROVIDER_CLASS,
            messagingSDKClassName = FIREBASE_SDK_CLASS,
        )
}
