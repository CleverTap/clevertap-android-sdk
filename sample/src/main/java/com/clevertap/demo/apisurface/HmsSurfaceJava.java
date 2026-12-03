package com.clevertap.demo.apisurface;

import android.content.Context;
import android.util.Log;
import androidx.annotation.Nullable;
import com.clevertap.android.hms.BuildConfig;
import com.clevertap.android.hms.CTHmsMessageHandler;
import com.clevertap.android.hms.CTHmsMessageService;
import com.clevertap.android.hms.HmsConstants;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.pushnotification.PushType;
import com.huawei.hms.push.HmsMessageService;
import com.huawei.hms.push.RemoteMessage;

/**
 * Compile-only coverage of the clevertap-hms public API from Java (SDK-6444). Not called by the app.
 */
@SuppressWarnings("unused")
public final class HmsSurfaceJava {

    private static final String TAG = "HmsSurfaceJava";

    private HmsSurfaceJava() {
    }

    // ----- HmsConstants

    static void logHuaweiToken(Context context) {
        CleverTapAPI cleverTapAPI = CleverTapAPI.getDefaultInstance(context);
        if (cleverTapAPI == null) {
            return;
        }
        PushType hps = HmsConstants.HPS;
        String token = cleverTapAPI.getDevicePushToken(hps);
        Log.d(TAG, hps.getType() + " token: " + (token != null ? token : "<none>"));
    }

    static HmsConstants constantsObject() {
        // A Kotlin object holding one constant: Java sees an INSTANCE that has no use.
        return HmsConstants.INSTANCE;
    }

    // ----- CTHmsMessageHandler: the app has its own HmsMessageService and forwards to CleverTap

    /** An app's own Huawei service that hands CleverTap messages and tokens to the SDK. */
    public static class AppHmsMessageService extends HmsMessageService {
        private final CTHmsMessageHandler handler = new CTHmsMessageHandler();

        @Override
        public void onMessageReceived(RemoteMessage remoteMessage) {
            boolean rendered = handler.createNotification(getApplicationContext(), remoteMessage);
            if (!rendered) {
                Log.d(TAG, "Not a CleverTap message, handling it in the app");
            }
        }

        @Override
        public void onNewToken(String token) {
            handler.onNewToken(getApplicationContext(), token);
        }
    }

    /** Push Amp payloads arrive as data messages; the app forwards them to CleverTap. */
    static void forwardPushAmp(Context context, RemoteMessage remoteMessage) {
        new CTHmsMessageHandler().processPushAmp(context, remoteMessage);
    }

    /** App subclass of the handler that adds logging. */
    static class LoggingHmsMessageHandler extends CTHmsMessageHandler {
        @Override
        public boolean createNotification(@Nullable Context context, @Nullable RemoteMessage remoteMessage) {
            Log.d(TAG, "HMS message from " + (remoteMessage != null ? remoteMessage.getFrom() : "<null>"));
            return super.createNotification(context, remoteMessage);
        }

        @Override
        public boolean onNewToken(@Nullable Context context, @Nullable String token) {
            Log.d(TAG, "New HMS token");
            return super.onNewToken(context, token);
        }

        @Override
        public void processPushAmp(@Nullable Context context, @Nullable RemoteMessage message) {
            Log.d(TAG, "HMS push amp payload");
            super.processPushAmp(context, message);
        }
    }

    // ----- CTHmsMessageService: the app extends CleverTap's service instead of writing its own

    /** Registered in the manifest in place of CTHmsMessageService to add logging. */
    public static class AppCTHmsMessageService extends CTHmsMessageService {
        @Override
        public void onMessageReceived(RemoteMessage remoteMessage) {
            Log.d(TAG, "HMS message received: " + remoteMessage.getMessageId());
            super.onMessageReceived(remoteMessage);
        }

        @Override
        public void onNewToken(String token) {
            Log.d(TAG, "HMS token refreshed");
            super.onNewToken(token);
        }
    }

    // ----- BuildConfig (exposed as public API)

    static String moduleVersion() {
        BuildConfig instance = new BuildConfig();
        return BuildConfig.LIBRARY_PACKAGE_NAME + " " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE
                + ", " + BuildConfig.SDK_VERSION_STRING + ", " + BuildConfig.BUILD_TYPE + ", debug="
                + BuildConfig.DEBUG + ") " + instance;
    }
}
