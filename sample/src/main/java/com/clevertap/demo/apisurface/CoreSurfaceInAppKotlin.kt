package com.clevertap.demo.apisurface

import android.os.Parcel
import android.util.Log
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.InAppNotificationButtonListener
import com.clevertap.android.sdk.InAppNotificationListener
import com.clevertap.android.sdk.inapp.CTInAppNotification
import com.clevertap.android.sdk.inapp.CTInAppNotificationButton
import com.clevertap.android.sdk.inapp.CTInAppType
import com.clevertap.android.sdk.inapp.CTLocalInApp
import com.clevertap.android.sdk.inapp.callbacks.FetchInAppsCallback

/**
 * Compile-only coverage of the clevertap-core public API from Kotlin (SDK-6444): in-app notifications, their buttons
 * and types, local in-apps, in-app listeners and the in-app fetch callback. Not called by the app.
 */
@Suppress("unused")
internal object CoreSurfaceInAppKotlin {

    private const val TAG = "CoreSurfaceInAppKt"

    fun listeners(cleverTap: CleverTapAPI) {
        cleverTap.setInAppNotificationListener(
            object : InAppNotificationListener {
                override fun beforeShow(extras: Map<String, Any>): Boolean = extras["suppress"] != "true"

                override fun onShow(ctInAppNotification: CTInAppNotification) = readNotification(ctInAppNotification)

                override fun onDismissed(extras: Map<String, Any>, actionExtras: Map<String, Any>?) {
                    Log.d(TAG, "dismissed $extras action ${actionExtras ?: "none"}")
                }
            },
        )
        cleverTap.setInAppNotificationButtonListener(
            InAppNotificationButtonListener { payload -> Log.d(TAG, "in-app button $payload") },
        )
        cleverTap.fetchInApps(FetchInAppsCallback { isSuccess -> Log.d(TAG, "in-apps fetched $isSuccess") })
    }

    fun readNotification(notification: CTInAppNotification) {
        with(notification) {
            Log.d(
                TAG,
                "$id campaign=$campaignId type=${inAppType?.toString() ?: "unknown"} title=$title " +
                    "message=$message json=$jsonDescription actionExtras=${actionExtras ?: "{}"}",
            )
            buttons.forEach { button ->
                Log.d(
                    TAG,
                    "button ${button.text} kv=${button.getKeyValues().orEmpty()} " +
                        "first=${button.equals(buttons.first())} hash=${button.hashCode()}",
                )
            }
        }
    }

    fun parcels(notification: CTInAppNotification) {
        val parcel = Parcel.obtain()
        try {
            notification.writeToParcel(parcel, notification.describeContents())
            parcel.setDataPosition(0)
            Log.d(TAG, "copy ${CTInAppNotification.CREATOR.createFromParcel(parcel).id}")
        } finally {
            parcel.recycle()
        }
        val button = notification.buttons.firstOrNull() ?: return
        val buttonParcel = Parcel.obtain()
        try {
            button.writeToParcel(buttonParcel, button.describeContents())
            buttonParcel.setDataPosition(0)
            Log.d(TAG, "button copy ${CTInAppNotificationButton.CREATOR.createFromParcel(buttonParcel).text}")
        } finally {
            buttonParcel.recycle()
        }
    }

    fun localInApps(cleverTap: CleverTapAPI) {
        val halfInterstitial =
            CTLocalInApp.builder()
                .setInAppType(CTLocalInApp.InAppType.HALF_INTERSTITIAL)
                .setTitleText("Get notified")
                .setMessageText("Please enable notifications on your device to use push notifications.")
                .followDeviceOrientation(true)
                .setPositiveBtnText("Allow")
                .setNegativeBtnText("Cancel")
                .setBackgroundColor("#FFFFFF")
                .setBtnBorderColor("#0000FF")
                .setTitleTextColor("#0000FF")
                .setMessageTextColor("#000000")
                .setBtnTextColor("#FFFFFF")
                .setBtnBackgroundColor("#0000FF")
                .setBtnBorderRadius("2")
                .setImageUrl("https://example.com/bell.png")
                .setFallbackToSettings(true)
                .build()
        cleverTap.promptPushPrimer(halfInterstitial)

        val alert =
            CTLocalInApp.builder()
                .setInAppType(CTLocalInApp.InAppType.ALERT)
                .setTitleText("Get notified")
                .setMessageText("Enable notifications")
                .followDeviceOrientation(false)
                .setPositiveBtnText("Allow")
                .setNegativeBtnText("Cancel")
                .setImageUrl("https://example.com/bell.png", "A notification bell")
                .build()
        cleverTap.promptPushPrimer(alert)

        CTLocalInApp.InAppType.entries.forEach { Log.d(TAG, "${it.name} -> ${it.type}") }
        Log.d(TAG, "${CTLocalInApp.InAppType.values().size} ${CTLocalInApp.InAppType.valueOf("ALERT").type}")
    }

    fun inAppTypes() {
        CTInAppType.entries.forEach { type ->
            val wireName = type.toString()
            Log.d(TAG, "${type.name} -> $wireName")
        }
        val all =
            listOf(
                CTInAppType.CTInAppTypeHTML,
                CTInAppType.CTInAppTypeCoverHTML,
                CTInAppType.CTInAppTypeInterstitialHTML,
                CTInAppType.CTInAppTypeHeaderHTML,
                CTInAppType.CTInAppTypeFooterHTML,
                CTInAppType.CTInAppTypeHalfInterstitialHTML,
                CTInAppType.CTInAppTypeCover,
                CTInAppType.CTInAppTypeInterstitial,
                CTInAppType.CTInAppTypeHalfInterstitial,
                CTInAppType.CTInAppTypeHeader,
                CTInAppType.CTInAppTypeFooter,
                CTInAppType.CTInAppTypeAlert,
                CTInAppType.CTInAppTypeCoverImageOnly,
                CTInAppType.CTInAppTypeInterstitialImageOnly,
                CTInAppType.CTInAppTypeHalfInterstitialImageOnly,
                CTInAppType.CTInAppTypeCustomCodeTemplate,
                CTInAppType.CTInAppTypePIP,
                CTInAppType.UNKNOWN,
            )
        Log.d(TAG, "${CTInAppType.values().size} ${CTInAppType.valueOf("CTInAppTypeCover")} ${all.size}")
    }
}
