package com.clevertap.demo.apisurface;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import com.clevertap.android.pushtemplates.BuildConfig;
import com.clevertap.android.pushtemplates.PTConstants;
import com.clevertap.android.pushtemplates.PTPushNotificationReceiver;
import com.clevertap.android.pushtemplates.PushTemplateNotificationHandler;
import com.clevertap.android.pushtemplates.PushTemplateReceiver;
import com.clevertap.android.pushtemplates.TemplateRenderer;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.CleverTapInstanceConfig;
import com.clevertap.android.sdk.pushnotification.PushType;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Compile-only coverage of the clevertap-pushtemplates public API from Java (SDK-6444). Not called by the app.
 */
@SuppressWarnings("unused")
public final class PushTemplatesSurfaceJava {

    private static final String TAG = "PTSurfaceJava";

    /** Every {@code pt_*} payload key a Push Templates campaign can carry. */
    static final List<String> ALL_PAYLOAD_KEYS = Arrays.asList(
            PTConstants.PT_BG, PTConstants.PT_BIGTEXT_LIST, PTConstants.PT_BIG_IMG, PTConstants.PT_BIG_IMG_ALT,
            PTConstants.PT_BIG_IMG_ALT_ALT_TEXT, PTConstants.PT_BIG_IMG_ALT_TEXT, PTConstants.PT_BIG_IMG_COLLAPSED,
            PTConstants.PT_BIG_IMG_COLLAPSED_ALT_TEXT, PTConstants.PT_BTN_BORDER_CLR,
            PTConstants.PT_BTN_BORDER_CLR_COLLAPSED, PTConstants.PT_BTN_BORDER_RADIUS,
            PTConstants.PT_BTN_BORDER_WIDTH, PTConstants.PT_BTN_CLR, PTConstants.PT_BTN_CLR_COLLAPSED,
            PTConstants.PT_BTN_DL, PTConstants.PT_BTN_GRAD_CLR1, PTConstants.PT_BTN_GRAD_CLR1_COLLAPSED,
            PTConstants.PT_BTN_GRAD_CLR2, PTConstants.PT_BTN_GRAD_CLR2_COLLAPSED, PTConstants.PT_BTN_GRAD_DIR,
            PTConstants.PT_BTN_NAME, PTConstants.PT_BTN_STYLE, PTConstants.PT_BTN_TEXT_CLR,
            PTConstants.PT_BTN_TEXT_CLR_COLLAPSED, PTConstants.PT_BUY_NOW_DL, PTConstants.PT_CANCEL_NOTIF_ID,
            PTConstants.PT_CHIP_TEXT, PTConstants.PT_CHIP_TYPE, PTConstants.PT_CHRONO_BG_CLR,
            PTConstants.PT_CHRONO_BORDER_CLR, PTConstants.PT_CHRONO_BORDER_RADIUS,
            PTConstants.PT_CHRONO_BORDER_WIDTH, PTConstants.PT_CHRONO_GRAD_CLR1, PTConstants.PT_CHRONO_GRAD_CLR2,
            PTConstants.PT_CHRONO_GRAD_DIR, PTConstants.PT_CHRONO_STYLE, PTConstants.PT_CHRONO_TITLE_COLOUR,
            PTConstants.PT_COLLAPSE_KEY, PTConstants.PT_COUNTDOWN, PTConstants.PT_CURRENT_POSITION,
            PTConstants.PT_DEEPLINK_LIST, PTConstants.PT_DEFAULT_DL, PTConstants.PT_DIR, PTConstants.PT_DISMISS,
            PTConstants.PT_DISMISS_INTENT, PTConstants.PT_DISMISS_ON_CLICK, PTConstants.PT_EVENT_NAME_KEY,
            PTConstants.PT_EVENT_PROPERTY_KEY, PTConstants.PT_EVENT_PROPERTY_SEPERATOR, PTConstants.PT_FLIP_INTERVAL,
            PTConstants.PT_GIF, PTConstants.PT_GIF_ALT, PTConstants.PT_GIF_COLLAPSED, PTConstants.PT_GIF_FRAMES,
            PTConstants.PT_GIF_FRAMES_ALT, PTConstants.PT_GIF_FRAMES_COLLAPSED, PTConstants.PT_ID,
            PTConstants.PT_IMAGE_LIST, PTConstants.PT_IMG_BORDER_CLR, PTConstants.PT_IMG_BORDER_WIDTH,
            PTConstants.PT_IMG_CORNER_RADIUS, PTConstants.PT_INPUT_AUTO_OPEN, PTConstants.PT_INPUT_FEEDBACK,
            PTConstants.PT_INPUT_KEY, PTConstants.PT_INPUT_LABEL, PTConstants.PT_JSON,
            PTConstants.PT_MANUAL_CAROUSEL_CURRENT, PTConstants.PT_MANUAL_CAROUSEL_TYPE, PTConstants.PT_META_CLR,
            PTConstants.PT_MSG, PTConstants.PT_MSG_ALT, PTConstants.PT_MSG_COLOR, PTConstants.PT_MSG_SUMMARY,
            PTConstants.PT_MSG_SUMMARY_ALT, PTConstants.PT_NOTIF_ICON, PTConstants.PT_PRICE_LIST,
            PTConstants.PT_PRODUCT_DISPLAY_ACTION, PTConstants.PT_PRODUCT_DISPLAY_ACTION_COLOUR,
            PTConstants.PT_PRODUCT_DISPLAY_ACTION_TEXT_COLOUR, PTConstants.PT_PRODUCT_DISPLAY_LINEAR,
            PTConstants.PT_PROGRESS, PTConstants.PT_PROGRESS_END_ICON, PTConstants.PT_PROGRESS_INDETERMINATE,
            PTConstants.PT_PROGRESS_MAX, PTConstants.PT_PROGRESS_POINTS, PTConstants.PT_PROGRESS_SEGMENTS,
            PTConstants.PT_PROGRESS_START_ICON, PTConstants.PT_PROGRESS_TRACKER_ICON, PTConstants.PT_PROMOTE,
            PTConstants.PT_RATING_TOAST, PTConstants.PT_RENDER_TERMINAL, PTConstants.PT_SCALE_TYPE,
            PTConstants.PT_SCALE_TYPE_ALT, PTConstants.PT_SCALE_TYPE_COLLAPSED, PTConstants.PT_SILENT_CHANNEL_ID,
            PTConstants.PT_SMALLTEXT_LIST, PTConstants.PT_SMALL_ICON_COLOUR, PTConstants.PT_SMALL_VIEW,
            PTConstants.PT_SOUND_FILE_NAME, PTConstants.PT_STICKY, PTConstants.PT_STYLED_BY_PROGRESS,
            PTConstants.PT_SUBTITLE, PTConstants.PT_TEXT1, PTConstants.PT_TEXT1_COLOR, PTConstants.PT_TEXT2,
            PTConstants.PT_TEXT2_COLOR, PTConstants.PT_TIMER_END, PTConstants.PT_TIMER_THRESHOLD,
            PTConstants.PT_TITLE, PTConstants.PT_TITLE_ALT, PTConstants.PT_TITLE_COLOR, PTConstants.PT_WHEN
    );

    private PushTemplatesSurfaceJava() {
    }

    // ----- PTConstants: build a Basic template payload the way a custom push handler would see it

    static Bundle basicTemplatePayload() {
        Bundle payload = new Bundle();
        payload.putString(PTConstants.PT_ID, "pt_basic");
        payload.putString(PTConstants.PT_TITLE, "Flash sale");
        payload.putString(PTConstants.PT_MSG, "50% off for the next 2 hours");
        payload.putString(PTConstants.PT_MSG_SUMMARY, "Tap to shop");
        payload.putString(PTConstants.PT_BIG_IMG, "https://example.com/sale.png");
        payload.putString(PTConstants.PT_BG, "#FFFFFF");
        payload.putString(PTConstants.PT_TITLE_COLOR, "#000000");
        payload.putString(PTConstants.PT_DEFAULT_DL, "myapp://sale");
        payload.putString(PTConstants.PT_COLLAPSE_KEY, "sale");
        return payload;
    }

    static boolean isPushTemplatesPayload(@NonNull Bundle extras) {
        for (String key : extras.keySet()) {
            if (ALL_PAYLOAD_KEYS.contains(key)) {
                return true;
            }
        }
        return false;
    }

    static PTConstants constantsObject() {
        // A Kotlin object holding only constants: Java sees an INSTANCE that has no use.
        return PTConstants.INSTANCE;
    }

    // ----- TemplateRenderer

    static void configureLogging() {
        TemplateRenderer.setDebugLevel(3);
        if (TemplateRenderer.getDebugLevel() >= 2) {
            Log.d(TAG, "PushTemplates debug logging on");
        }
    }

    static void renderManually(Context context, CleverTapInstanceConfig config, String channelId) {
        Bundle extras = basicTemplatePayload();

        TemplateRenderer defaultRenderer = new TemplateRenderer(context, extras);
        TemplateRenderer renderer = new TemplateRenderer(context, extras, config);

        String title = renderer.getTitle(extras, context);
        String message = renderer.getMessage(extras);
        Object collapseKey = renderer.getCollapseKey(extras);
        String iconKey = renderer.getActionButtonIconKey();
        if (title == null || message == null) {
            Log.d(TAG, "Not a renderable template");
            return;
        }
        Log.d(TAG, "title=" + title + " collapseKey=" + collapseKey + " iconKey=" + iconKey);

        renderer.setSmallIcon(android.R.drawable.ic_dialog_info, context);
        int notificationId = 42;
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId);
        NotificationCompat.Builder rendered =
                renderer.renderNotification(extras, context, builder, config, notificationId);
        if (rendered == null) {
            return;
        }
        JSONArray actions = new JSONArray();
        try {
            actions.put(new JSONObject().put("l", "Shop now").put("id", "shop").put("dl", "myapp://sale"));
        } catch (JSONException e) {
            Log.w(TAG, "Bad action", e);
        }
        NotificationCompat.Builder withActions =
                renderer.setActionButtons(context, extras, notificationId, rendered, actions);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(notificationId, withActions.build());
        }
        Log.d(TAG, "default renderer title=" + defaultRenderer.getTitle(extras, context));
    }

    // ----- PushTemplateNotificationHandler

    static void registerHandler() {
        CleverTapAPI.setNotificationHandler(new PushTemplateNotificationHandler());
    }

    static boolean forwardMessage(Context context, Bundle message) {
        PushTemplateNotificationHandler handler = new LoggingTemplateHandler();
        return handler.onMessageReceived(context, message, "fcm");
    }

    /** App subclass that logs before delegating to Push Templates. */
    static class LoggingTemplateHandler extends PushTemplateNotificationHandler {
        @Override
        public boolean onMessageReceived(@Nullable Context applicationContext, @Nullable Bundle message,
                @Nullable String pushType) {
            Log.d(TAG, "Template push received via " + pushType);
            return super.onMessageReceived(applicationContext, message, pushType);
        }

        @Override
        public boolean onNewToken(@Nullable Context applicationContext, @Nullable String token,
                @Nullable PushType pushType) {
            Log.d(TAG, "New token for " + pushType);
            return super.onNewToken(applicationContext, token, pushType);
        }
    }

    // ----- Receivers

    /** Replaces PTPushNotificationReceiver in the manifest to log notification clicks. */
    public static class AppPTPushNotificationReceiver extends PTPushNotificationReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d(TAG, "Template notification clicked: " + intent.getAction());
            super.onReceive(context, intent);
        }
    }

    /** Replaces PushTemplateReceiver in the manifest to log template interactions. */
    public static class AppPushTemplateReceiver extends PushTemplateReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d(TAG, "Template interaction: " + intent.getAction());
            super.onReceive(context, intent);
        }
    }

    // ----- BuildConfig (exposed as public API)

    static String moduleVersion() {
        BuildConfig instance = new BuildConfig();
        return BuildConfig.LIBRARY_PACKAGE_NAME + " "
                + BuildConfig.VERSION_NAME + " ("
                + BuildConfig.VERSION_CODE + ", "
                + BuildConfig.SDK_VERSION_STRING + ", "
                + BuildConfig.BUILD_TYPE + ", debug="
                + BuildConfig.DEBUG + ") " + instance;
    }
}
