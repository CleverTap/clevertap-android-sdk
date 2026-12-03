package com.clevertap.demo.apisurface;

import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.CleverTapInstanceConfig;
import com.clevertap.android.sdk.interfaces.NotificationHandler;
import com.clevertap.android.sdk.pushnotification.CTPushNotificationListener;
import com.clevertap.android.sdk.pushnotification.ICleverTapLiveUpdateNotificationFactory;
import com.clevertap.android.sdk.pushnotification.INotificationRenderer;
import com.clevertap.android.sdk.pushnotification.NotificationInfo;
import com.clevertap.android.sdk.pushnotification.PushConstants;
import com.clevertap.android.sdk.pushnotification.PushNotificationHandler;
import com.clevertap.android.sdk.pushnotification.PushType;
import com.clevertap.android.sdk.pushnotification.amp.CTPushAmpListener;
import com.clevertap.android.sdk.pushnotification.fcm.CTFcmMessageHandler;
import com.clevertap.android.sdk.pushnotification.fcm.CTFirebaseMessagingReceiver;
import com.clevertap.android.sdk.pushnotification.fcm.FcmMessageListenerService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.HashMap;
import org.json.JSONArray;

/**
 * Compile-only coverage of the clevertap-core public API from Java (SDK-6444): push rendering and handling, FCM
 * integration classes, push listeners and Live Update notification factories. Not called by the app.
 */
@SuppressWarnings("unused")
final class CoreSurfacePushJava {

    private static final String TAG = "CoreSurfacePushJava";

    private CoreSurfacePushJava() {
    }

    /** A messaging service that keeps the SDK's FCM handling and adds its own logging. */
    public static class SurfaceFcmService extends FcmMessageListenerService {

        @Override
        public void onMessageReceived(@NonNull RemoteMessage message) {
            Log.d(TAG, "FCM message from " + message.getFrom());
            super.onMessageReceived(message);
        }

        @Override
        public void onNewToken(@NonNull String token) {
            super.onNewToken(token);
        }
    }

    /** An app's own FirebaseMessagingService delegates to a CTFcmMessageHandler subclass. */
    public static class SurfaceFcmMessageHandler extends CTFcmMessageHandler {

        @Override
        public boolean createNotification(@Nullable Context applicationContext, @Nullable RemoteMessage message) {
            return super.createNotification(applicationContext, message);
        }

        @Override
        public boolean onNewToken(@Nullable Context applicationContext, @Nullable String token) {
            return super.onNewToken(applicationContext, token);
        }

        @Override
        public void processPushAmp(@Nullable Context context, @Nullable RemoteMessage message) {
            super.processPushAmp(context, message);
        }
    }

    /** A receiver subclass, declared in the manifest in place of the SDK's receiver. */
    public static class SurfaceMessagingReceiver extends CTFirebaseMessagingReceiver {

        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d(TAG, "FCM broadcast " + intent.getAction());
            super.onReceive(context, intent);
        }
    }

    /** A notification handler for payloads that a companion SDK renders. */
    static final class SurfaceNotificationHandler implements NotificationHandler {

        @Override
        public boolean onMessageReceived(@Nullable Context applicationContext, Bundle message, String pushType) {
            Log.d(TAG, "message via " + pushType + ": " + message.keySet());
            return true;
        }

        @Override
        public boolean onNewToken(Context applicationContext, String token, PushType pushType) {
            Log.d(TAG, "new " + pushType.getType() + " token");
            return true;
        }
    }

    /** Renders CleverTap payloads with the app's own layout. */
    static final class SurfaceRenderer implements INotificationRenderer {

        private int smallIcon;

        @Nullable
        @Override
        public Object getCollapseKey(Bundle extras) {
            return extras.getString("wzrk_ck");
        }

        @Nullable
        @Override
        public String getMessage(Bundle extras) {
            return extras.getString("nm");
        }

        @Nullable
        @Override
        public String getTitle(Bundle extras, Context context) {
            String title = extras.getString("nt");
            return title != null ? title : context.getApplicationInfo().loadLabel(context.getPackageManager())
                    .toString();
        }

        @Nullable
        @Override
        public NotificationCompat.Builder renderNotification(Bundle extras, Context context,
                NotificationCompat.Builder nb, CleverTapInstanceConfig config, int notificationId) {
            return nb.setContentTitle(getTitle(extras, context))
                    .setContentText(getMessage(extras))
                    .setSmallIcon(smallIcon);
        }

        @Override
        public void setSmallIcon(int smallIcon, Context context) {
            this.smallIcon = smallIcon;
        }

        @Nullable
        @Override
        public String getActionButtonIconKey() {
            return "ico";
        }

        @Override
        public NotificationCompat.Builder setActionButtons(Context context, Bundle extras, int notificationId,
                NotificationCompat.Builder nb, JSONArray actions) {
            return INotificationRenderer.super.setActionButtons(context, extras, notificationId, nb, actions);
        }
    }

    static void handlers(@NonNull Context context, @NonNull Bundle extras) {
        CleverTapAPI.setNotificationHandler(new SurfaceNotificationHandler());
        NotificationHandler sdkHandler = PushNotificationHandler.getPushNotificationHandler();
        sdkHandler.onMessageReceived(context, extras, "fcm");
        // The returned handler is typed as the interface; the concrete class is only reachable with a cast.
        if (sdkHandler instanceof PushNotificationHandler) {
            PushNotificationHandler pushHandler = (PushNotificationHandler) sdkHandler;
            pushHandler.onMessageReceived(context, extras, "fcm");
            pushHandler.onNewToken(context, "token", PushConstants.FCM);
        }
        sdkHandler.onNewToken(context, "token", PushConstants.FCM);

        NotificationInfo info = CleverTapAPI.getNotificationInfo(extras);
        if (info.fromCleverTap && info.shouldRender) {
            Log.d(TAG, "CleverTap payload " + info.toString());
        }
    }

    static void render(@NonNull CleverTapAPI cleverTap, @NonNull CleverTapInstanceConfig config,
            @NonNull Context context, @NonNull Bundle extras) {
        SurfaceRenderer renderer = new SurfaceRenderer();
        renderer.setSmallIcon(android.R.drawable.ic_dialog_info, context);
        Log.d(TAG, "collapse " + renderer.getCollapseKey(extras) + " icon key " + renderer.getActionButtonIconKey());
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, "general");
        renderer.renderNotification(extras, context, builder, config, 1);
        INotificationRenderer asInterface = renderer;
        asInterface.setActionButtons(context, extras, 1, builder, new JSONArray());
        cleverTap.renderPushNotification(renderer, context, extras);
    }

    static void fcmHandler(@NonNull Context context) {
        RemoteMessage message = new RemoteMessage.Builder("123456@fcm.googleapis.com").addData("nm", "Hi").build();
        CTFcmMessageHandler handler = new CTFcmMessageHandler();
        if (!handler.createNotification(context, message)) {
            Log.d(TAG, "not a CleverTap message");
        }
        handler.processPushAmp(context, message);
        handler.onNewToken(context, "token");
    }

    static void listeners(@NonNull CleverTapAPI cleverTap) {
        cleverTap.setCTPushNotificationListener(new CTPushNotificationListener() {
            @Override
            public void onNotificationClickedPayloadReceived(HashMap<String, Object> payload) {
                Log.d(TAG, "clicked " + payload);
            }
        });
        cleverTap.setCTPushAmpListener(new CTPushAmpListener() {
            @Override
            public void onPushAmpPayloadReceived(Bundle extras) {
                Log.d(TAG, "push amp " + extras);
            }
        });
    }

    static void liveUpdates() {
        CleverTapAPI.setLiveUpdateNotificationFactory(new ICleverTapLiveUpdateNotificationFactory() {
            @Nullable
            @Override
            public Notification onCreateNotification(@NonNull Context context, @NonNull Bundle extras) {
                return new NotificationCompat.Builder(context, "live_updates")
                        .setSmallIcon(android.R.drawable.stat_notify_sync)
                        .setContentTitle(extras.getString("nt", "Order update"))
                        .setOngoing(true)
                        .build();
            }
        });
    }
}
