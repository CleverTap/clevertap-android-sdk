package com.clevertap.demo.apisurface;

import android.os.Parcel;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.InAppNotificationButtonListener;
import com.clevertap.android.sdk.InAppNotificationListener;
import com.clevertap.android.sdk.inapp.CTInAppNotification;
import com.clevertap.android.sdk.inapp.CTInAppNotificationButton;
import com.clevertap.android.sdk.inapp.CTInAppType;
import com.clevertap.android.sdk.inapp.CTLocalInApp;
import com.clevertap.android.sdk.inapp.callbacks.FetchInAppsCallback;
import java.util.List;
import java.util.Map;
import kotlin.enums.EnumEntries;
import org.json.JSONObject;

/**
 * Compile-only coverage of the clevertap-core public API from Java (SDK-6444): in-app notifications, their buttons
 * and types, local in-apps, in-app listeners and the in-app fetch callback. Not called by the app.
 */
@SuppressWarnings("unused")
final class CoreSurfaceInAppJava {

    private static final String TAG = "CoreSurfaceInAppJava";

    private CoreSurfaceInAppJava() {
    }

    static void listeners(@NonNull CleverTapAPI cleverTap) {
        cleverTap.setInAppNotificationListener(new InAppNotificationListener() {
            @Override
            public boolean beforeShow(Map<String, Object> extras) {
                return !"true".equals(String.valueOf(extras.get("suppress")));
            }

            @Override
            public void onShow(CTInAppNotification notification) {
                readNotification(notification);
            }

            @Override
            public void onDismissed(Map<String, Object> extras, @Nullable Map<String, Object> actionExtras) {
                Log.d(TAG, "dismissed " + extras + " action " + (actionExtras != null ? actionExtras : "none"));
            }
        });
        InAppNotificationButtonListener buttonListener = payload -> Log.d(TAG, "in-app button " + payload);
        cleverTap.setInAppNotificationButtonListener(buttonListener);
        cleverTap.fetchInApps(new FetchInAppsCallback() {
            @Override
            public void onInAppsFetched(boolean isSuccess) {
                Log.d(TAG, "in-apps fetched " + isSuccess);
            }
        });
    }

    static void readNotification(@NonNull CTInAppNotification notification) {
        CTInAppType type = notification.getInAppType();
        JSONObject actionExtras = notification.getActionExtras();
        Log.d(TAG, notification.getId() + " campaign=" + notification.getCampaignId() + " type="
                + (type != null ? type.toString() : "unknown") + " title=" + notification.getTitle()
                + " message=" + notification.getMessage() + " json=" + notification.getJsonDescription()
                + " actionExtras=" + (actionExtras != null ? actionExtras : "{}"));
        List<CTInAppNotificationButton> buttons = notification.getButtons();
        for (CTInAppNotificationButton button : buttons) {
            Map<String, String> keyValues = button.getKeyValues();
            Log.d(TAG, "button " + button.getText() + " kv=" + (keyValues != null ? keyValues : "{}")
                    + " first=" + button.equals(buttons.get(0)) + " hash=" + button.hashCode());
        }
    }

    static void parcels(@NonNull CTInAppNotification notification) {
        Parcel parcel = Parcel.obtain();
        try {
            notification.writeToParcel(parcel, notification.describeContents());
            parcel.setDataPosition(0);
            CTInAppNotification copy = CTInAppNotification.CREATOR.createFromParcel(parcel);
            Log.d(TAG, "copy " + copy.getId());
        } finally {
            parcel.recycle();
        }
        if (notification.getButtons().isEmpty()) {
            return;
        }
        CTInAppNotificationButton button = notification.getButtons().get(0);
        Parcel buttonParcel = Parcel.obtain();
        try {
            button.writeToParcel(buttonParcel, button.describeContents());
            buttonParcel.setDataPosition(0);
            CTInAppNotificationButton copy = CTInAppNotificationButton.CREATOR.createFromParcel(buttonParcel);
            Log.d(TAG, "button copy " + copy.getText());
        } finally {
            buttonParcel.recycle();
        }
    }

    static void localInApps(@NonNull CleverTapAPI cleverTap) {
        JSONObject halfInterstitial = CTLocalInApp.builder()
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
                .build();
        cleverTap.promptPushPrimer(halfInterstitial);

        JSONObject alert = CTLocalInApp.builder()
                .setInAppType(CTLocalInApp.InAppType.ALERT)
                .setTitleText("Get notified")
                .setMessageText("Enable notifications")
                .followDeviceOrientation(false)
                .setPositiveBtnText("Allow")
                .setNegativeBtnText("Cancel")
                .setImageUrl("https://example.com/bell.png", "A notification bell")
                .build();
        cleverTap.promptPushPrimer(alert);

        for (CTLocalInApp.InAppType type : CTLocalInApp.InAppType.values()) {
            Log.d(TAG, type.name() + " -> " + type.getType());
        }
        EnumEntries<CTLocalInApp.InAppType> entries = CTLocalInApp.InAppType.getEntries();
        Log.d(TAG, entries.size() + " " + CTLocalInApp.InAppType.valueOf("ALERT").getType());
    }

    static void inAppTypes() {
        for (CTInAppType type : CTInAppType.values()) {
            Log.d(TAG, type.name() + " -> " + type.toString());
        }
        EnumEntries<CTInAppType> entries = CTInAppType.getEntries();
        CTInAppType parsed = CTInAppType.valueOf("CTInAppTypeCover");
        CTInAppType[] all = {CTInAppType.CTInAppTypeHTML, CTInAppType.CTInAppTypeCoverHTML,
                CTInAppType.CTInAppTypeInterstitialHTML, CTInAppType.CTInAppTypeHeaderHTML,
                CTInAppType.CTInAppTypeFooterHTML, CTInAppType.CTInAppTypeHalfInterstitialHTML,
                CTInAppType.CTInAppTypeCover, CTInAppType.CTInAppTypeInterstitial,
                CTInAppType.CTInAppTypeHalfInterstitial, CTInAppType.CTInAppTypeHeader,
                CTInAppType.CTInAppTypeFooter, CTInAppType.CTInAppTypeAlert,
                CTInAppType.CTInAppTypeCoverImageOnly, CTInAppType.CTInAppTypeInterstitialImageOnly,
                CTInAppType.CTInAppTypeHalfInterstitialImageOnly, CTInAppType.CTInAppTypeCustomCodeTemplate,
                CTInAppType.CTInAppTypePIP, CTInAppType.UNKNOWN};
        Log.d(TAG, entries.size() + " " + parsed.name() + " " + all.length);
    }
}
