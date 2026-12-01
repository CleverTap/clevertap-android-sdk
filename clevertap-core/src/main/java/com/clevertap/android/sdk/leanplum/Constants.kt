package com.clevertap.android.sdk.leanplum

import androidx.annotation.RestrictTo

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object Constants {
    const val IDENTITY = "Identity"
    const val STATE_PREFIX = "state_"

    const val CHARGED_EVENT_PARAM = "event"
    const val VALUE_PARAM = "value"
    const val CURRENCY_CODE_PARAM = "currencyCode"
    const val INFO_PARAM = "info"
    const val GP_PURCHASE_DATA_PARAM = "googlePlayPurchaseData"
    const val GP_PURCHASE_DATA_SIGNATURE_PARAM = "googlePlayPurchaseDataSignature"
    const val IAP_ITEM_PARAM = "item"
}
