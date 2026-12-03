package com.clevertap.demo.apisurface;

import android.content.Context;
import android.os.Parcel;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.clevertap.android.sdk.ActivityLifecycleCallback;
import com.clevertap.android.sdk.Application;
import com.clevertap.android.sdk.BuildConfig;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.CleverTapInstanceConfig;
import com.clevertap.android.sdk.Logger;
import com.clevertap.android.sdk.cryption.EncryptionLevel;
import com.clevertap.android.sdk.pushnotification.PushType;
import java.util.ArrayList;
import java.util.Arrays;
import kotlin.enums.EnumEntries;

/**
 * Compile-only coverage of the clevertap-core public API from Java (SDK-6444): instance config, logging, build info,
 * lifecycle registration and encryption levels. Not called by the app.
 */
@SuppressWarnings("unused")
final class CoreSurfaceConfigJava {

    private static final String TAG = "CoreSurfaceConfigJava";

    private CoreSurfaceConfigJava() {
    }

    /** An {@link Application} subclass, as an app that relies on the SDK's auto-integration would declare. */
    public static class SurfaceApplication extends Application {

        @Override
        public void onCreate() {
            ActivityLifecycleCallback.register(this);
            super.onCreate();
        }
    }

    static void registerLifecycle(@NonNull android.app.Application application) {
        if (!ActivityLifecycleCallback.registered) {
            ActivityLifecycleCallback.register(application);
        }
        ActivityLifecycleCallback.register(application, "custom-clevertap-id-1");
    }

    @Nullable
    static CleverTapInstanceConfig defaultConfig(@NonNull Context context) {
        return CleverTapInstanceConfig.getDefaultInstance(context);
    }

    @Nullable
    static CleverTapInstanceConfig buildConfig(@NonNull Context context) {
        CleverTapInstanceConfig config =
                CleverTapInstanceConfig.createInstance(context, "TEST-R78-ZZZ-5Z7Z", "TEST-abc");
        CleverTapInstanceConfig regional =
                CleverTapInstanceConfig.createInstance(context, "TEST-R78-ZZZ-5Z7Z", "TEST-abc", "eu1");
        if (config == null || regional == null) {
            Log.w(TAG, "Account ID or token missing");
            return null;
        }
        config.setDebugLevel(CleverTapAPI.LogLevel.DEBUG);
        config.setDebugLevel(3);
        config.setAnalyticsOnly(false);
        config.enablePersonalization(true);
        config.setBackgroundSync(true);
        config.setDisableAppLaunchedEvent(false);
        config.setEnableCustomCleverTapId(true);
        config.setEncryptionInTransit(true);
        config.setEncryptionLevel(EncryptionLevel.MEDIUM);
        config.setIdentityKeys("Email", "Phone");
        config.setProxyDomain("analytics.example.com");
        config.setSpikyProxyDomain("spiky.analytics.example.com");
        config.setCustomHandshakeDomain("handshake.example.com");
        config.useGoogleAdId(false);
        config.addPushType(new PushType(
                "fcm",
                "fcm_token",
                "com.clevertap.android.sdk.pushnotification.fcm.FcmPushProvider",
                "com.google.firebase.messaging.FirebaseMessagingService"));
        return config;
    }

    static void readConfig(@NonNull CleverTapInstanceConfig config) {
        String accountId = config.getAccountId();
        String accountToken = config.getAccountToken();
        String region = config.getAccountRegion();
        String proxy = config.getProxyDomain();
        String spikyProxy = config.getSpikyProxyDomain();
        String handshake = config.getCustomHandshakeDomain();
        String fcmSenderId = config.getFcmSenderId();
        String packageName = config.getPackageName();
        String[] identityKeys = config.getIdentityKeys();
        ArrayList<PushType> pushTypes = config.getPushTypes();
        for (PushType pushType : pushTypes) {
            Log.d(TAG, "push type " + pushType.getType() + " " + pushType.toString() + " " + pushType.hashCode()
                    + " fcm=" + pushType.equals(pushTypes.get(0)));
        }
        Log.d(TAG, accountId + accountToken + (region != null ? region : "default region")
                + proxy + spikyProxy + handshake + fcmSenderId + packageName
                + (identityKeys != null ? Arrays.toString(identityKeys) : "[]")
                + " debug=" + config.getDebugLevel()
                + " analyticsOnly=" + config.isAnalyticsOnly()
                + " customId=" + config.getEnableCustomCleverTapId()
                + " encryption=" + config.getEncryptionLevel()
                + " inTransit=" + config.isEncryptionInTransitEnabled()
                + " ssl=" + config.isSslPinningEnabled());
    }

    @Nullable
    static CleverTapInstanceConfig parcelRoundTrip(@NonNull CleverTapInstanceConfig config) {
        Parcel parcel = Parcel.obtain();
        try {
            config.writeToParcel(parcel, config.describeContents());
            parcel.setDataPosition(0);
            return CleverTapInstanceConfig.CREATOR.createFromParcel(parcel);
        } finally {
            parcel.recycle();
        }
    }

    static void log(@NonNull CleverTapInstanceConfig config) {
        Throwable error = new IllegalStateException("sample");
        Logger logger = config.getLogger();
        logger.setDebugLevel(CleverTapAPI.LogLevel.VERBOSE.intValue());
        logger.debug("debug message");
        logger.debug("Surface", "debug message");
        logger.debug("Surface", "debug message", error);
        logger.debug("debug message", error);
        logger.info("info message");
        logger.info("Surface", "info message");
        logger.info("Surface", "info message", error);
        logger.info("info message", error);
        logger.verbose("verbose message");
        logger.verbose("Surface", "verbose message");
        logger.verbose("Surface", "verbose message", error);
        logger.verbose("verbose message", error);

        Logger.d("static debug");
        Logger.d("Surface", "static debug");
        Logger.d("Surface", "static debug", error);
        Logger.d("static debug", error);
        Logger.i("static info");
        Logger.i("Surface", "static info");
        Logger.i("Surface", "static info", error);
        Logger.i("static info", error);
        Logger.v("static verbose");
        Logger.v("Surface", "static verbose");
        Logger.v("Surface", "static verbose", error);
        Logger.v("static verbose", error);
    }

    static String buildInfo() {
        BuildConfig unused = new BuildConfig();
        return BuildConfig.LIBRARY_PACKAGE_NAME + " " + BuildConfig.BUILD_TYPE + " " + BuildConfig.DEBUG
                + " " + BuildConfig.SDK_VERSION_STRING + " " + BuildConfig.VERSION_NAME
                + " (" + BuildConfig.VERSION_CODE + ")";
    }

    static void encryptionLevels() {
        for (EncryptionLevel level : EncryptionLevel.values()) {
            Log.d(TAG, "level " + level.name());
        }
        EnumEntries<EncryptionLevel> entries = EncryptionLevel.getEntries();
        EncryptionLevel full = EncryptionLevel.valueOf("FULL_DATA");
        Log.d(TAG, entries.size() + " " + full + " " + EncryptionLevel.NONE + " " + EncryptionLevel.FULL_DATA);
        // getEncryptionLevel() returns an int; fromInt maps it back to the enum.
        EncryptionLevel fromConfig = EncryptionLevel.fromInt(full.intValue());
        Log.d(TAG, "encrypts=" + fromConfig.shouldEncrypt());
    }
}
