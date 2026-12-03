package com.clevertap.demo.apisurface;

import android.content.Context;
import android.util.Log;
import android.webkit.WebView;
import androidx.annotation.NonNull;
import androidx.annotation.XmlRes;
import com.clevertap.android.sdk.CTFeatureFlagsListener;
import com.clevertap.android.sdk.CTWebInterface;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.PushPermissionResponseListener;
import com.clevertap.android.sdk.SyncListener;
import com.clevertap.android.sdk.UTMDetail;
import com.clevertap.android.sdk.events.EventDetail;
import com.clevertap.android.sdk.featureFlags.CTFeatureFlagsController;
import com.clevertap.android.sdk.interfaces.OnInitCleverTapIDListener;
import com.clevertap.android.sdk.leanplum.LeanplumCT;
import com.clevertap.android.sdk.product_config.CTProductConfigController;
import com.clevertap.android.sdk.product_config.CTProductConfigListener;
import com.clevertap.android.sdk.product_config.ProductConfigSettings;
import com.clevertap.android.sdk.usereventlogs.UserEventLog;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONObject;

/**
 * Compile-only coverage of the clevertap-core public API from Java (SDK-6444): UTM and event details, user event
 * logs, the web interface, the Leanplum bridge, profile/ID listeners, and the deprecated product config and feature
 * flags. Not called by the app.
 */
@SuppressWarnings("unused")
final class CoreSurfaceAnalyticsJava {

    private static final String TAG = "CoreSurfaceAnalyticsJava";

    private CoreSurfaceAnalyticsJava() {
    }

    static void utmAndEventDetails(@NonNull CleverTapAPI cleverTap) {
        UTMDetail utm = cleverTap.getUTMDetails();
        Log.d(TAG, "utm " + utm.getSource() + "/" + utm.getMedium() + "/" + utm.getCampaign());

        UTMDetail manual = new UTMDetail();
        manual.setSource("newsletter");
        manual.setMedium("email");
        manual.setCampaign("spring_sale");

        EventDetail detail = cleverTap.getDetails("Product Viewed");
        if (detail != null) {
            Log.d(TAG, detail.getName() + " x" + detail.getCount() + " first=" + detail.getFirstTime()
                    + " last=" + detail.getLastTime());
        }
        EventDetail built = new EventDetail(3, 1700000000, 1700003600, "Product Viewed");
        Log.d(TAG, "built " + built.getName());
    }

    static void userEventLogs(@NonNull CleverTapAPI cleverTap) {
        UserEventLog log = cleverTap.getUserEventLog("Product Viewed");
        if (log != null) {
            Log.d(TAG, log.getEventName() + " (" + log.getNormalizedEventName() + ") x" + log.getCountOfEvents()
                    + " " + log.getFirstTs() + ".." + log.getLastTs() + " on " + log.getDeviceID());
        }
        for (Map.Entry<String, UserEventLog> entry : cleverTap.getUserEventLogHistory().entrySet()) {
            Log.d(TAG, entry.getKey() + " -> " + entry.getValue());
        }
        UserEventLog built = new UserEventLog("Product Viewed", "productviewed", 1700000000000L, 1700003600000L, 3,
                "__g1234");
        UserEventLog copy = built.copy(built.component1(), built.component2(), built.component3(),
                built.component4(), built.component5() + 1, built.component6());
        Log.d(TAG, copy.toString() + " equal=" + copy.equals(built) + " hash=" + copy.hashCode());
    }

    static void webInterface(@NonNull CleverTapAPI cleverTap, @NonNull WebView webView) {
        CTWebInterface web = new CTWebInterface(cleverTap);
        webView.addJavascriptInterface(web, "CleverTap");
        // The methods below are normally invoked from JavaScript; they are called here to prove they resolve.
        Log.d(TAG, "web sdk version " + web.getSdkVersion());
        web.pushEvent("Web Event");
        web.pushEvent("Web Event", "{\"source\":\"web\"}");
        web.pushChargedEvent("{\"Amount\":300}", "[{\"Product\":\"Shoes\"}]");
        web.pushProfile("{\"Name\":\"Jane\"}");
        web.onUserLogin("{\"Identity\":\"jane-1\"}");
        web.addMultiValueForKey("Interests", "running");
        web.addMultiValuesForKey("Interests", "[\"cycling\",\"yoga\"]");
        web.removeMultiValueForKey("Interests", "yoga");
        web.removeMultiValuesForKey("Interests", "[\"cycling\"]");
        web.setMultiValueForKey("Interests", "[\"hiking\"]");
        web.removeValueForKey("Interests");
        web.incrementValue("Points", 10);
        web.decrementValue("Points", 2.5);
        web.promptPushPermission(true);
        web.triggerInAppAction("{\"type\":\"close\"}", "Close", "button-1");
        web.dismissInAppNotification();
    }

    static void leanplum(@NonNull Context context, @NonNull CleverTapAPI cleverTap) {
        Object singleton = LeanplumCT.INSTANCE;
        Map<String, Object> params = new HashMap<>();
        params.put("level", 3);
        Map<String, String> traffic = new HashMap<>();
        traffic.put("publisherName", "partner");

        LeanplumCT.initWithContext(context);
        LeanplumCT.initWithInstance(cleverTap);
        LeanplumCT.setLogLevel(CleverTapAPI.LogLevel.INFO);
        LeanplumCT.setUserId("jane-1");
        LeanplumCT.setUserAttributes(params);
        LeanplumCT.setUserAttributes("jane-1", params);
        LeanplumCT.setTrafficSourceInfo(traffic);
        LeanplumCT.advanceTo("Onboarding");
        LeanplumCT.advanceTo("Onboarding", "step 2");
        LeanplumCT.advanceTo("Onboarding", params);
        LeanplumCT.advanceTo("Onboarding", "step 2", params);
        LeanplumCT.track("Level Up");
        LeanplumCT.track("Level Up", 1.0);
        LeanplumCT.track("Level Up", "info");
        LeanplumCT.track("Level Up", params);
        LeanplumCT.track("Level Up", 1.0, "info");
        LeanplumCT.track("Level Up", 1.0, params);
        LeanplumCT.track("Level Up", 1.0, "info", params);
        LeanplumCT.trackPurchase(LeanplumCT.getPurchaseEventName(), 9.99, "USD", params);
        LeanplumCT.trackGooglePlayPurchase("sku.gold", 999_000L, "USD", "{purchase}", "signature");
        LeanplumCT.trackGooglePlayPurchase("sku.gold", 999_000L, "USD", "{purchase}", "signature", params);
        LeanplumCT.trackGooglePlayPurchase("Gold Purchase", "sku.gold", 999_000L, "USD", "{purchase}", "signature",
                params);
    }

    static void profileListeners(@NonNull CleverTapAPI cleverTap) {
        cleverTap.setSyncListener(new SyncListener() {
            @Override
            public void profileDataUpdated(JSONObject updates) {
                Log.d(TAG, "profile updated " + updates);
            }

            @Override
            public void profileDidInitialize(String cleverTapId) {
                Log.d(TAG, "profile initialized " + cleverTapId);
            }
        });
        OnInitCleverTapIDListener idListener = cleverTapId -> Log.d(TAG, "CleverTap ID " + cleverTapId);
        cleverTap.getCleverTapID(idListener);
        cleverTap.removeCleverTapIDListener(idListener);

        PushPermissionResponseListener permissionListener =
                accepted -> Log.d(TAG, "push permission accepted=" + accepted);
        cleverTap.registerPushPermissionNotificationResponseListener(permissionListener);
    }

    @SuppressWarnings("deprecation")
    static void productConfig(@NonNull CleverTapAPI cleverTap, @XmlRes int defaultsXml) {
        cleverTap.setCTProductConfigListener(new CTProductConfigListener() {
            @Override
            public void onActivated() {
                Log.d(TAG, "product config activated");
            }

            @Override
            public void onFetched() {
                Log.d(TAG, "product config fetched");
            }

            @Override
            public void onInit() {
                Log.d(TAG, "product config initialized");
            }
        });
        CTProductConfigController productConfig = cleverTap.productConfig();
        if (productConfig == null) {
            return;
        }
        HashMap<String, Object> defaults = new HashMap<>();
        defaults.put("welcome_text", "Hello");
        productConfig.setDefaults(defaults);
        productConfig.setDefaults(defaultsXml);
        productConfig.setMinimumFetchIntervalInSeconds(3600);
        productConfig.fetch();
        productConfig.fetch(60);
        productConfig.fetchAndActivate();
        productConfig.fetchProductConfig();
        productConfig.activate();
        Boolean enabled = productConfig.getBoolean("feature_enabled");
        Double ratio = productConfig.getDouble("ratio");
        Long limit = productConfig.getLong("limit");
        String text = productConfig.getString("welcome_text");
        ProductConfigSettings settings = productConfig.getSettings();
        Log.d(TAG, enabled + " " + ratio + " " + limit + " " + text + " guid=" + settings.getGuid()
                + " lastFetch=" + productConfig.getLastFetchTimeStampInMillis()
                + " initialized=" + productConfig.isInitialized());
        productConfig.reset();
    }

    @SuppressWarnings("deprecation")
    static void featureFlags(@NonNull CleverTapAPI cleverTap) {
        CTFeatureFlagsListener listener = () -> Log.d(TAG, "feature flags updated");
        cleverTap.setCTFeatureFlagsListener(listener);
        CTFeatureFlagsController featureFlags = cleverTap.featureFlag();
        if (featureFlags == null) {
            return;
        }
        if (!featureFlags.isInitialized()) {
            Log.d(TAG, "feature flags not initialized yet");
        }
        featureFlags.fetchFeatureFlags();
        Boolean darkMode = featureFlags.get("dark_mode", false);
        Log.d(TAG, "dark mode " + (darkMode != null && darkMode));
    }
}
