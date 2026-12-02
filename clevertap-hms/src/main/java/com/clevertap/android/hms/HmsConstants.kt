package com.clevertap.android.hms

import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.pushnotification.PushType

/** Huawei (HMS) push constants. Only [HPS], the push type that identifies the Huawei push provider, is public API. */
public object HmsConstants {
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val HMS_DELIVERY_TYPE: String = "hps"
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val HPS_PROPERTY_REG_ID: String = "hps_token"
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal const val CT_HUAWEI_PROVIDER_CLASS: String = "com.clevertap.android.hms.HmsPushProvider"
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal const val HUAWEI_SDK_CLASS: String = "com.huawei.hms.push.HmsMessageService"
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val HMS_LOG_TAG: String = "HPS"

    @JvmField
    public val HPS: PushType =
        PushType(
            type = HMS_DELIVERY_TYPE,
            prefKey = HPS_PROPERTY_REG_ID,
            className = CT_HUAWEI_PROVIDER_CLASS,
            messagingSDKClassName = HUAWEI_SDK_CLASS,
        )
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val HCM_SCOPE: String = "HCM"
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val APP_ID_KEY: String = "client/app_id"
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val MIN_CT_ANDROID_SDK_VERSION: Int = 30800
}
