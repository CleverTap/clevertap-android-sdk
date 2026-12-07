package com.clevertap.demo.apisurface

import android.content.Context
import android.os.Parcel
import android.util.Log
import com.clevertap.android.sdk.ActivityLifecycleCallback
import com.clevertap.android.sdk.Application
import com.clevertap.android.sdk.BuildConfig
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.cryption.EncryptionLevel
import com.clevertap.android.sdk.pushnotification.PushType

/**
 * Compile-only coverage of the clevertap-core public API from Kotlin (SDK-6444): instance config, logging, build info,
 * lifecycle registration and encryption levels. Not called by the app.
 */
@Suppress("unused")
internal object CoreSurfaceConfigKotlin {

    private const val TAG = "CoreSurfaceConfigKt"

    /** An [Application] subclass, as an app that relies on the SDK's auto-integration would declare. */
    class SurfaceApplication : Application() {
        override fun onCreate() {
            ActivityLifecycleCallback.register(application = this)
            super.onCreate()
        }
    }

    fun registerLifecycle(application: android.app.Application) {
        if (!ActivityLifecycleCallback.registered) {
            ActivityLifecycleCallback.register(application = application)
        }
        ActivityLifecycleCallback.register(application = application, cleverTapID = "custom-clevertap-id-1")
    }

    fun defaultConfig(context: Context): CleverTapInstanceConfig? = CleverTapInstanceConfig.getDefaultInstance(context)

    fun buildConfig(context: Context): CleverTapInstanceConfig? {
        val regional =
            CleverTapInstanceConfig.createInstance(
                context = context,
                accountId = "TEST-R78-ZZZ-5Z7Z",
                accountToken = "TEST-abc",
                accountRegion = "eu1",
            )
        Log.d(TAG, "regional account ${regional?.accountRegion}")
        val config =
            CleverTapInstanceConfig.createInstance(
                context = context,
                accountId = "TEST-R78-ZZZ-5Z7Z",
                accountToken = "TEST-abc",
            ) ?: return null
        return config.apply {
            setDebugLevel(CleverTapAPI.LogLevel.DEBUG)
            debugLevel = 3
            isAnalyticsOnly = false
            enableCustomCleverTapId = true
            proxyDomain = "analytics.example.com"
            spikyProxyDomain = "spiky.analytics.example.com"
            customHandshakeDomain = "handshake.example.com"
            enablePersonalization(true)
            setBackgroundSync(true)
            setDisableAppLaunchedEvent(false)
            setEncryptionInTransit(true)
            setEncryptionLevel(EncryptionLevel.MEDIUM)
            setIdentityKeys("Email", "Phone")
            useGoogleAdId(false)
            addPushType(
                PushType(
                    type = "fcm",
                    prefKey = "fcm_token",
                    className = "com.clevertap.android.sdk.pushnotification.fcm.FcmPushProvider",
                    messagingSDKClassName = "com.google.firebase.messaging.FirebaseMessagingService",
                ),
            )
        }
    }

    fun readConfig(config: CleverTapInstanceConfig) {
        with(config) {
            pushTypes.forEach { pushType ->
                val description = pushType.toString()
                Log.d(TAG, "push type ${pushType.type} $description ${pushType.hashCode()}")
                Log.d(TAG, "is first: ${pushType.equals(pushTypes.first())}")
            }
            Log.d(
                TAG,
                "$accountId $accountToken ${accountRegion ?: "default region"} $proxyDomain $spikyProxyDomain " +
                    "$customHandshakeDomain $fcmSenderId $packageName ${identityKeys.orEmpty().joinToString()} " +
                    "debug=$debugLevel analyticsOnly=$isAnalyticsOnly customId=$enableCustomCleverTapId " +
                    "encryption=$encryptionLevel inTransit=$isEncryptionInTransitEnabled ssl=$isSslPinningEnabled",
            )
        }
    }

    fun parcelRoundTrip(config: CleverTapInstanceConfig): CleverTapInstanceConfig {
        val parcel = Parcel.obtain()
        try {
            config.writeToParcel(parcel, config.describeContents())
            parcel.setDataPosition(0)
            return CleverTapInstanceConfig.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }

    fun log(config: CleverTapInstanceConfig) {
        val error = IllegalStateException("sample")
        config.logger.apply {
            setDebugLevel(CleverTapAPI.LogLevel.VERBOSE.intValue())
            debug("debug message")
            debug("Surface", "debug message")
            debug("Surface", "debug message", error)
            debug("debug message", error)
            info("info message")
            info("Surface", "info message")
            info("Surface", "info message", error)
            info("info message", error)
            verbose("verbose message")
            verbose("Surface", "verbose message")
            verbose("Surface", "verbose message", error)
            verbose("verbose message", error)
        }
        Logger.run {
            d("static debug")
            d("Surface", "static debug")
            d("Surface", "static debug", error)
            d("static debug", error)
            i("static info")
            i("Surface", "static info")
            i("Surface", "static info", error)
            i("static info", error)
            v("static verbose")
            v("Surface", "static verbose")
            v("Surface", "static verbose", error)
            v("static verbose", error)
        }
    }

    fun buildInfo(): String {
        BuildConfig()
        return "${BuildConfig.LIBRARY_PACKAGE_NAME} ${BuildConfig.BUILD_TYPE} ${BuildConfig.DEBUG} " +
            "${BuildConfig.SDK_VERSION_STRING} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    }

    fun encryptionLevels() {
        EncryptionLevel.entries.forEach { Log.d(TAG, "level ${it.name}") }
        val all = EncryptionLevel.values()
        val full = EncryptionLevel.valueOf("FULL_DATA")
        Log.d(TAG, "${all.size} $full ${EncryptionLevel.NONE} ${EncryptionLevel.FULL_DATA}")
        // getEncryptionLevel() returns an Int; fromInt maps it back to the enum.
        val fromConfig = EncryptionLevel.fromInt(full.intValue())
        Log.d(TAG, "encrypts=${fromConfig.shouldEncrypt()}")
    }
}
