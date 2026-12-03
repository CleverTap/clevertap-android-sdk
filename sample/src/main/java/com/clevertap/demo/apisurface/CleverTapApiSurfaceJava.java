package com.clevertap.demo.apisurface;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.location.Location;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import com.clevertap.android.sdk.CTFeatureFlagsListener;
import com.clevertap.android.sdk.CTInboxListener;
import com.clevertap.android.sdk.CTInboxStyleConfig;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.CleverTapInstanceConfig;
import com.clevertap.android.sdk.InAppNotificationListener;
import com.clevertap.android.sdk.SyncListener;
import com.clevertap.android.sdk.UTMDetail;
import com.clevertap.android.sdk.displayunits.DisplayUnitCache;
import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnit;
import com.clevertap.android.sdk.events.EventDetail;
import com.clevertap.android.sdk.featureFlags.CTFeatureFlagsController;
import com.clevertap.android.sdk.inapp.CTInAppNotification;
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplate;
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplateContext;
import com.clevertap.android.sdk.inapp.customtemplates.FunctionPresenter;
import com.clevertap.android.sdk.inapp.customtemplates.TemplatePresenter;
import com.clevertap.android.sdk.inbox.CTInboxMessage;
import com.clevertap.android.sdk.interfaces.NotificationHandler;
import com.clevertap.android.sdk.interfaces.OnInitCleverTapIDListener;
import com.clevertap.android.sdk.product_config.CTProductConfigController;
import com.clevertap.android.sdk.product_config.CTProductConfigListener;
import com.clevertap.android.sdk.pushnotification.CTPushNotificationListener;
import com.clevertap.android.sdk.pushnotification.INotificationRenderer;
import com.clevertap.android.sdk.pushnotification.NotificationInfo;
import com.clevertap.android.sdk.pushnotification.PushNotificationHandler;
import com.clevertap.android.sdk.pushnotification.PushConstants;
import com.clevertap.android.sdk.pushnotification.PushType;
import com.clevertap.android.sdk.pushnotification.amp.CTPushAmpListener;
import com.clevertap.android.sdk.usereventlogs.UserEventLog;
import com.clevertap.android.sdk.variables.Var;
import com.clevertap.android.sdk.variables.annotations.Variable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;
import org.json.JSONObject;

/**
 * Compile-only coverage of the public {@link CleverTapAPI} API (SDK-6444), written the way a Java client app would
 * use it. Not called by the app.
 */
@SuppressWarnings("unused")
public final class CleverTapApiSurfaceJava {

    private static final String TAG = "ApiSurfaceJava";

    /** The FCM push type. */
    private static final PushType FCM = PushConstants.FCM;

    /** Holder for annotation-based variables. */
    public static final class AppVariables {

        @Variable
        public static boolean darkMode = false;

        @Variable(name = "checkout_banner", group = "checkout")
        public static String checkoutBanner = "Free shipping over $50";
    }

    private CleverTapApiSurfaceJava() {
    }

    // ---------------------------------------------------------------------------------------------- instances

    public static void instances(@NonNull Context context, @NonNull CleverTapInstanceConfig config) {
        CleverTapAPI defaultInstance = CleverTapAPI.getDefaultInstance(context);
        CleverTapAPI withId = CleverTapAPI.getDefaultInstance(context, "custom-user-42");
        CleverTapAPI configured = CleverTapAPI.instanceWithConfig(context, config);
        CleverTapAPI configuredWithId = CleverTapAPI.instanceWithConfig(context, config, "custom-user-42");
        CleverTapAPI global = CleverTapAPI.getGlobalInstance(context, config.getAccountId());
        // A copy of the registered instances, keyed by account ID.
        HashMap<String, CleverTapAPI> instances = CleverTapAPI.getInstances();
        Log.d(TAG, "Instances: " + instances.keySet());
        // Kept for 8.x compatibility; apps should not need it.
        CleverTapAPI.setInstances(instances);
        if (defaultInstance != null) {
            Log.d(TAG, "Default account: " + defaultInstance.getAccountId());
        }
        if (withId != null && configured != null && configuredWithId != null && global != null) {
            Log.d(TAG, "All instances ready");
        }

        CleverTapAPI.changeCredentials("TEST-ACC-ID", "TEST-TOKEN");
        CleverTapAPI.changeCredentials("TEST-ACC-ID", "TEST-TOKEN", "eu1");
        CleverTapAPI.changeCredentials("TEST-ACC-ID", "TEST-TOKEN", "proxy.example.com", "spiky.example.com");
        CleverTapAPI.changeCredentials("TEST-ACC-ID", "TEST-TOKEN", "proxy.example.com", "spiky.example.com",
                "handshake.example.com");

        CleverTapAPI.setDebugLevel(3);
        CleverTapAPI.setDebugLevel(CleverTapAPI.LogLevel.VERBOSE);
        int level = CleverTapAPI.getDebugLevel();
        Log.d(TAG, "Debug level " + level);
    }

    public static void logLevels() {
        for (CleverTapAPI.LogLevel logLevel : CleverTapAPI.LogLevel.values()) {
            Log.d(TAG, logLevel.name() + " = " + logLevel.intValue());
        }
        CleverTapAPI.LogLevel parsed = CleverTapAPI.LogLevel.valueOf("DEBUG");
        int entryCount = CleverTapAPI.LogLevel.getEntries().size();
        CleverTapAPI.LogLevel[] all = {
                CleverTapAPI.LogLevel.OFF,
                CleverTapAPI.LogLevel.INFO,
                CleverTapAPI.LogLevel.DEBUG,
                CleverTapAPI.LogLevel.VERBOSE,
        };
        Log.d(TAG, parsed + " of " + entryCount + "/" + all.length);
    }

    public static void lifecycle(@NonNull Activity activity) {
        CleverTapAPI.onActivityResumed(activity);
        CleverTapAPI.onActivityResumed(activity, "custom-user-42");
        CleverTapAPI.onActivityPaused();
        CleverTapAPI.setAppForeground(true);
        if (CleverTapAPI.isAppForeground()) {
            Log.d(TAG, "App in foreground");
        }
    }

    // ---------------------------------------------------------------------------------------------- events

    public static void events(@NonNull CleverTapAPI cleverTap) {
        cleverTap.pushEvent("App Opened");
        Map<String, Object> props = new HashMap<>();
        props.put("Product", "Casio Watch");
        props.put("Price", 59.99);
        cleverTap.pushEvent("Product Viewed", props);

        HashMap<String, Object> charge = new HashMap<>();
        charge.put("Amount", 300);
        charge.put("Payment Mode", "Credit card");
        charge.put("Charged ID", 24052013);
        HashMap<String, Object> item = new HashMap<>();
        item.put("Product category", "books");
        item.put("Book name", "The Millionaire next door");
        item.put("Quantity", 1);
        ArrayList<HashMap<String, Object>> items = new ArrayList<>();
        items.add(item);
        cleverTap.pushChargedEvent(charge, items);

        cleverTap.pushError("Payment gateway timeout", 504);
        cleverTap.recordScreen("Checkout");
        cleverTap.pushDeepLink(Uri.parse("myapp://product/42?utm_source=newsletter"));
        cleverTap.pushInstallReferrer("utm_source=google&utm_medium=cpc&utm_campaign=spring");
        cleverTap.pushInstallReferrer("google", "cpc", "spring");
        cleverTap.flush();
    }

    public static void eventHistory(@NonNull CleverTapAPI cleverTap) {
        int count = cleverTap.getUserEventLogCount("Product Viewed");
        UserEventLog log = cleverTap.getUserEventLog("Product Viewed");
        if (log != null) {
            Log.d(TAG, log.getEventName() + " x" + log.getCountOfEvents() + " (" + count + ")");
        }
        Map<String, UserEventLog> history = cleverTap.getUserEventLogHistory();
        Log.d(TAG, "Tracked events: " + history.keySet());
        Log.d(TAG, "Launches: " + cleverTap.getUserAppLaunchCount()
                + ", last visit: " + cleverTap.getUserLastVisitTs());
        Log.d(TAG, "Screens: " + cleverTap.getScreenCount() + ", elapsed: " + cleverTap.getTimeElapsed());
        UTMDetail utm = cleverTap.getUTMDetails();
        Log.d(TAG, "UTM: " + utm.getSource() + "/" + utm.getMedium() + "/" + utm.getCampaign());
    }

    @SuppressWarnings("deprecation")
    public static void deprecatedEventHistory(@NonNull CleverTapAPI cleverTap) {
        int count = cleverTap.getCount("Product Viewed");
        int first = cleverTap.getFirstTime("Product Viewed");
        int last = cleverTap.getLastTime("Product Viewed");
        EventDetail detail = cleverTap.getDetails("Product Viewed");
        if (detail != null) {
            Log.d(TAG, detail.getName() + " x" + detail.getCount());
        }
        Map<String, EventDetail> history = cleverTap.getHistory();
        if (history != null) {
            Log.d(TAG, "Events: " + history.size());
        }
        Log.d(TAG, count + " " + first + " " + last + " " + cleverTap.getPreviousVisitTime() + " "
                + cleverTap.getTotalVisits());
        String attributionId = cleverTap.getCleverTapAttributionIdentifier();
        Log.d(TAG, "Attribution: " + attributionId);
    }

    // ---------------------------------------------------------------------------------------------- profile

    public static void profile(@NonNull CleverTapAPI cleverTap, @NonNull Location location) {
        Map<String, Object> login = new HashMap<>();
        login.put("Identity", "user-42");
        login.put("Email", "jane@example.com");
        cleverTap.onUserLogin(login);
        cleverTap.onUserLogin(login, "custom-user-42");

        Map<String, Object> update = new HashMap<>();
        update.put("Name", "Jane Doe");
        update.put("DOB", new Date());
        cleverTap.pushProfile(update);

        cleverTap.addMultiValueForKey("Interests", "Cricket");
        cleverTap.addMultiValuesForKey("Interests", new ArrayList<>(Arrays.asList("Chess", "Hiking")));
        cleverTap.removeMultiValueForKey("Interests", "Cricket");
        cleverTap.removeMultiValuesForKey("Interests", new ArrayList<>(Collections.singletonList("Chess")));
        cleverTap.setMultiValuesForKey("Interests", new ArrayList<>(Arrays.asList("Music", "Travel")));
        cleverTap.incrementValue("Score", 10);
        cleverTap.decrementValue("Score", 2.5);
        cleverTap.removeValueForKey("Nickname");

        Object name = cleverTap.getProperty("Name");
        if (name != null) {
            Log.d(TAG, "Name: " + name);
        }
        JSONObject fullProfile = cleverTap.getProfile();
        if (fullProfile != null) {
            Log.d(TAG, "Profile keys: " + fullProfile.length());
        }

        cleverTap.setLocation(location);
        Location current = cleverTap.getLocation();
        if (current != null) {
            Log.d(TAG, "At " + current.getLatitude() + "," + current.getLongitude());
        }
        cleverTap.setLocale("en_IN");
        String locale = cleverTap.getLocale();
        Log.d(TAG, "Locale: " + (locale != null ? locale : "default"));
    }

    public static void identity(@NonNull CleverTapAPI cleverTap) {
        OnInitCleverTapIDListener idListener = new OnInitCleverTapIDListener() {
            @Override
            public void onInitCleverTapID(String cleverTapID) {
                Log.d(TAG, "CleverTap ID: " + cleverTapID);
            }
        };
        cleverTap.getCleverTapID(idListener);
        cleverTap.removeCleverTapIDListener(idListener);
        // Blocking: call from a worker thread.
        String id = cleverTap.getCleverTapID();
        Log.d(TAG, "Sync ID: " + id);
    }

    public static void privacy(@NonNull CleverTapAPI cleverTap) {
        cleverTap.setOptOut(true);
        cleverTap.setOptOut(true, true);
        cleverTap.setOffline(false);
        cleverTap.enableDeviceNetworkInfoReporting(true);
        cleverTap.enablePersonalization();
        cleverTap.disablePersonalization();
        cleverTap.unmute();
        cleverTap.setLibrary("Flutter");
    }

    @SuppressWarnings("deprecation")
    public static void syncListener(@NonNull CleverTapAPI cleverTap) {
        cleverTap.setSyncListener(new SyncListener() {
            @Override
            public void profileDataUpdated(JSONObject updates) {
                Log.d(TAG, "Profile updated: " + updates);
            }

            @Override
            public void profileDidInitialize(String cleverTapID) {
                Log.d(TAG, "Profile initialized: " + cleverTapID);
            }
        });
        SyncListener current = cleverTap.getSyncListener();
        Log.d(TAG, "Sync listener set: " + (current != null));
    }

    // ---------------------------------------------------------------------------------------------- push

    public static void push(@NonNull CleverTapAPI cleverTap, @NonNull Context context, @NonNull Bundle extras) {
        cleverTap.pushFcmRegistrationId("fcm-token-abc", true);
        cleverTap.pushRegistrationToken("fcm-token-abc", FCM, true);
        String token = cleverTap.getDevicePushToken(FCM);
        String pushToken = cleverTap.getPushToken(FCM);
        Log.d(TAG, "Tokens: " + token + " / " + pushToken);

        cleverTap.setDevicePushTokenRefreshListener(new CleverTapAPI.DevicePushTokenRefreshListener() {
            @Override
            public void devicePushTokenDidRefresh(@Nullable String token, @Nullable PushType type) {
                Log.d(TAG, "Token refreshed for " + type + ": " + token);
            }
        });
        CleverTapAPI.DevicePushTokenRefreshListener lambda =
                (newToken, type) -> Log.d(TAG, "Token " + newToken);
        cleverTap.setDevicePushTokenRefreshListener(lambda);
        CleverTapAPI.DevicePushTokenRefreshListener current = cleverTap.getDevicePushTokenRefreshListener();
        if (current != null) {
            current.devicePushTokenDidRefresh("fcm-token-abc", FCM);
        }

        cleverTap.pushNotificationViewedEvent(extras);
        cleverTap.pushNotificationClickedEvent(extras);

        cleverTap.setCTPushNotificationListener(new CTPushNotificationListener() {
            @Override
            public void onNotificationClickedPayloadReceived(HashMap<String, Object> payload) {
                Log.d(TAG, "Clicked: " + payload);
            }
        });
        CTPushNotificationListener clickListener = cleverTap.getCTPushNotificationListener();
        cleverTap.setCTPushAmpListener(new CTPushAmpListener() {
            @Override
            public void onPushAmpPayloadReceived(Bundle payload) {
                CleverTapAPI.createNotification(context, payload);
            }
        });
        CTPushAmpListener ampListener = cleverTap.getCTPushAmpListener();
        Log.d(TAG, "Listeners: " + clickListener + ", " + ampListener);

        Future<?> rendering = cleverTap.renderPushNotification(new LoggingRenderer(), context, extras);
        if (rendering != null) {
            rendering.cancel(false);
        }

        cleverTap.registerPushPermissionNotificationResponseListener(granted ->
                Log.d(TAG, "Push permission granted: " + granted));
        if (!cleverTap.isPushPermissionGranted()) {
            cleverTap.promptForPushPermission(true);
            try {
                JSONObject primer = new JSONObject()
                        .put("inAppType", "half-interstitial")
                        .put("titleText", "Get notified")
                        .put("messageText", "Turn on notifications for order updates")
                        .put("positiveBtnText", "Allow")
                        .put("negativeBtnText", "Later")
                        .put("fallbackToSettings", true);
                cleverTap.promptPushPrimer(primer);
            } catch (Exception e) {
                Log.e(TAG, "Invalid primer", e);
            }
        }
    }

    public static void unregisterPermission(@NonNull CleverTapAPI cleverTap,
            @NonNull com.clevertap.android.sdk.PushPermissionResponseListener listener) {
        cleverTap.unregisterPushPermissionNotificationResponseListener(listener);
    }

    public static void staticPush(@NonNull Context context, @NonNull Bundle extras) {
        NotificationInfo info = CleverTapAPI.getNotificationInfo(extras);
        if (info.fromCleverTap) {
            if (info.shouldRender) {
                CleverTapAPI.createNotification(context, extras);
                CleverTapAPI.createNotification(context, extras, 1001);
            } else {
                CleverTapAPI.processPushNotification(context, extras);
            }
        }
        CleverTapAPI.handleLiveUpdateDismissed(context, extras);

        CleverTapAPI.createNotificationChannelGroup(context, "orders", "Orders");
        CleverTapAPI.createNotificationChannel(context, "general", "General", "General updates", 3, true);
        CleverTapAPI.createNotificationChannel(context, "shipping", "Shipping", "Shipping updates", 4, "orders",
                true);
        CleverTapAPI.createNotificationChannel(context, "promo", "Promotions", "Offers", 3, false, "chime.mp3");
        CleverTapAPI.createNotificationChannel(context, "delivery", "Delivery", "Delivery updates", 4, "orders",
                true, "bell.mp3");
        CleverTapAPI.deleteNotificationChannel(context, "promo");
        CleverTapAPI.deleteNotificationChannelGroup(context, "orders");

        Bitmap image = CleverTapAPI.getNotificationBitmapWithTimeout(context, extras,
                "https://example.com/banner.png", true, 5_000L);
        Bitmap sized = CleverTapAPI.getNotificationBitmapWithTimeoutAndSize(context, extras,
                "https://example.com/banner.png", true, 5_000L, 512 * 1024);
        if (image == null || sized == null) {
            Log.d(TAG, "Bitmap download failed");
        }

        CleverTapAPI.setNotificationHandler(PushNotificationHandler.getPushNotificationHandler());
        NotificationHandler handler = CleverTapAPI.getNotificationHandler();
        CleverTapAPI.setSignedCallNotificationHandler(new NotificationHandler() {
            @Override
            public boolean onMessageReceived(@Nullable Context appContext, Bundle message, @Nullable String type) {
                return message.containsKey("source");
            }

            @Override
            public boolean onNewToken(Context appContext, String token, PushType pushType) {
                return false;
            }
        });
        NotificationHandler signedCall = CleverTapAPI.getSignedCallNotificationHandler();
        Log.d(TAG, "Handlers: " + handler + ", " + signedCall);

        CleverTapAPI.setLiveUpdateNotificationFactory((ctx, bundle) ->
                new NotificationCompat.Builder(ctx, "live")
                        .setContentTitle(bundle.getString("nt", "Order update"))
                        .setOngoing(true)
                        .build());
        if (CleverTapAPI.getLiveUpdateNotificationFactory() != null) {
            Log.d(TAG, "Live updates factory installed");
        }
    }

    /** Minimal custom renderer for {@link CleverTapAPI#renderPushNotification}. */
    private static final class LoggingRenderer implements INotificationRenderer {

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
            return extras.getString("nt");
        }

        @Nullable
        @Override
        public NotificationCompat.Builder renderNotification(Bundle extras, Context context,
                NotificationCompat.Builder nb, CleverTapInstanceConfig config, int notificationId) {
            return nb.setContentTitle(getTitle(extras, context)).setContentText(getMessage(extras));
        }

        @Override
        public void setSmallIcon(int smallIcon, Context context) {
        }

        @Nullable
        @Override
        public String getActionButtonIconKey() {
            return "ico";
        }
    }

    // ---------------------------------------------------------------------------------------------- inbox

    public static void inbox(@NonNull CleverTapAPI cleverTap) {
        cleverTap.setCTNotificationInboxListener(new CTInboxListener() {
            @Override
            public void inboxDidInitialize() {
                cleverTap.showAppInbox();
            }

            @Override
            public void inboxMessagesDidUpdate() {
                Log.d(TAG, "Unread: " + cleverTap.getInboxMessageUnreadCount());
            }
        });
        CTInboxListener inboxListener = cleverTap.getCTNotificationInboxListener();
        Log.d(TAG, "Inbox listener: " + inboxListener);
        cleverTap.initializeInbox();
        cleverTap.fetchInbox();
        cleverTap.fetchInbox(success -> Log.d(TAG, "Inbox fetched: " + success));

        cleverTap.setCTInboxMessageListener((message, contentPageIndex, buttonIndex) ->
                Log.d(TAG, "Clicked " + message.getMessageId() + " page " + contentPageIndex));
        cleverTap.setInboxMessageButtonListener(payload -> Log.d(TAG, "Inbox button: " + payload));

        Log.d(TAG, cleverTap.getInboxMessageCount() + " messages");
        ArrayList<CTInboxMessage> all = cleverTap.getAllInboxMessages();
        ArrayList<CTInboxMessage> unread = cleverTap.getUnreadInboxMessages();
        if (!unread.isEmpty()) {
            CTInboxMessage first = unread.get(0);
            cleverTap.pushInboxNotificationViewedEvent(first.getMessageId());
            cleverTap.pushInboxNotificationClickedEvent(first.getMessageId());
            cleverTap.markReadInboxMessage(first);
            cleverTap.markReadInboxMessage(first.getMessageId());
            CTInboxMessage byId = cleverTap.getInboxMessageForId(first.getMessageId());
            if (byId != null) {
                cleverTap.deleteInboxMessage(byId);
            }
        }
        ArrayList<String> ids = new ArrayList<>();
        for (CTInboxMessage message : all) {
            ids.add(message.getMessageId());
        }
        cleverTap.markReadInboxMessagesForIDs(ids);
        cleverTap.deleteInboxMessage("msg-123");
        cleverTap.deleteInboxMessagesForIDs(ids);

        cleverTap.showAppInbox(new CTInboxStyleConfig());
        cleverTap.dismissAppInbox();
    }

    // ---------------------------------------------------------------------------------------------- in-app

    public static void inApps(@NonNull CleverTapAPI cleverTap) {
        cleverTap.setInAppNotificationListener(new InAppNotificationListener() {
            @Override
            public boolean beforeShow(Map<String, Object> extras) {
                return true;
            }

            @Override
            public void onShow(CTInAppNotification notification) {
                Log.d(TAG, "Showing " + notification.getCampaignId());
            }

            @Override
            public void onDismissed(Map<String, Object> extras, @Nullable Map<String, Object> actionExtras) {
                Log.d(TAG, "Dismissed " + extras);
            }
        });
        InAppNotificationListener inAppListener = cleverTap.getInAppNotificationListener();
        Log.d(TAG, "In-app listener: " + inAppListener);
        cleverTap.setInAppNotificationButtonListener(payload -> Log.d(TAG, "In-app button: " + payload));

        cleverTap.suspendInAppNotifications();
        cleverTap.discardInAppNotifications();
        cleverTap.discardInAppNotifications(true);
        cleverTap.resumeInAppNotifications();
        cleverTap.dismissPipInApp();
        cleverTap.fetchInApps(isSuccess -> Log.d(TAG, "In-apps fetched: " + isSuccess));
        cleverTap.clearInAppResources(true);
        cleverTap.clearFileResources(false);

        cleverTap.syncRegisteredInAppTemplates();
        CustomTemplateContext active = cleverTap.getActiveContextForTemplate("promo-banner");
        if (active != null) {
            active.setDismissed();
        }
    }

    public static void customTemplates() {
        TemplatePresenter templatePresenter = new TemplatePresenter() {
            @Override
            public void onPresent(@NonNull CustomTemplateContext.TemplateContext context) {
                Log.d(TAG, "Present " + context.getString("title"));
                context.setPresented();
            }

            @Override
            public void onClose(@NonNull CustomTemplateContext.TemplateContext context) {
                context.setDismissed();
            }
        };
        FunctionPresenter functionPresenter = context -> {
            Log.d(TAG, "Run " + context.getTemplateName());
            context.setDismissed();
        };
        CleverTapAPI.registerCustomInAppTemplates(config -> {
            Set<CustomTemplate> templates = new HashSet<>();
            templates.add(new CustomTemplate.TemplateBuilder()
                    .name("promo-banner")
                    .stringArgument("title", "Spring sale")
                    .presenter(templatePresenter)
                    .build());
            return templates;
        });
        String json = "{\"promo-banner\":{\"type\":\"template\",\"arguments\":{\"title\":{\"type\":\"string\","
                + "\"value\":\"Spring sale\"}}}}";
        CleverTapAPI.registerCustomInAppTemplates(json, templatePresenter, functionPresenter);
    }

    // ---------------------------------------------------------------------------------------------- native display

    public static void nativeDisplay(@NonNull CleverTapAPI cleverTap) {
        cleverTap.setDisplayUnitListener(units -> {
            for (CleverTapDisplayUnit unit : units) {
                cleverTap.pushDisplayUnitViewedEventForID(unit.getUnitID());
            }
        });
        cleverTap.fetchNativeDisplayMeta();
        ArrayList<CleverTapDisplayUnit> units = cleverTap.getAllDisplayUnits();
        if (units != null && !units.isEmpty()) {
            String unitId = units.get(0).getUnitID();
            cleverTap.pushDisplayUnitClickedEventForID(unitId);
            HashMap<String, Object> element = new HashMap<>();
            element.put("element", "hero-cta");
            cleverTap.pushDisplayUnitElementViewedEventForID(unitId, element);
            cleverTap.pushDisplayUnitElementClickedEventForID(unitId, element);
            CleverTapDisplayUnit unit = cleverTap.getDisplayUnitForId(unitId);
            if (unit != null) {
                Log.d(TAG, "Unit type " + unit.getType());
            }
        }
        cleverTap.setDisplayUnitCache(new DisplayUnitCache() {
            private final Map<String, CleverTapDisplayUnit> store = new HashMap<>();

            @Nullable
            @Override
            public ArrayList<CleverTapDisplayUnit> getAllDisplayUnits() {
                return new ArrayList<>(store.values());
            }

            @Nullable
            @Override
            public CleverTapDisplayUnit getDisplayUnitForID(@Nullable String unitID) {
                return store.get(unitID);
            }

            @Override
            public void updateDisplayUnits(List<CleverTapDisplayUnit> displayUnits) {
                for (CleverTapDisplayUnit unit : displayUnits) {
                    store.put(unit.getUnitID(), unit);
                }
            }

            @Override
            public void reset() {
                store.clear();
            }
        });
    }

    // ---------------------------------------------------------------------------------------------- variables

    public static void variables(@NonNull CleverTapAPI cleverTap) {
        Var<Integer> cartLimit = cleverTap.defineVariable("cart_limit", 10);
        Var<String> heroImage = cleverTap.defineFileVariable("home.hero_image");
        if (cartLimit != null && heroImage != null) {
            Log.d(TAG, cartLimit.name() + "=" + cartLimit.value() + ", " + heroImage.stringValue());
        }
        cleverTap.parseVariables(new AppVariables());
        cleverTap.parseVariablesForClasses(AppVariables.class);

        Var<Integer> fetched = cleverTap.getVariable("cart_limit");
        Object raw = cleverTap.getVariableValue("cart_limit");
        Log.d(TAG, "cart_limit " + (fetched != null ? fetched.value() : raw));

        cleverTap.syncVariables();
        cleverTap.fetchVariables();
        cleverTap.fetchVariables(isSuccess -> Log.d(TAG, "Variables fetched: " + isSuccess));

        VariablesLogger changed = new VariablesLogger("changed");
        VariablesLogger once = new VariablesLogger("changed once");
        cleverTap.addVariablesChangedCallback(changed);
        cleverTap.addOneTimeVariablesChangedCallback(once);
        cleverTap.onVariablesChangedAndNoDownloadsPending(changed);
        cleverTap.onceVariablesChangedAndNoDownloadsPending(once);
        cleverTap.removeVariablesChangedCallback(changed);
        cleverTap.removeOneTimeVariablesChangedCallback(once);
        cleverTap.removeAllVariablesChangedCallbacks();
        cleverTap.removeAllOneTimeVariablesChangedCallbacks();

        List<Map<String, Object>> variants = cleverTap.variants();
        Log.d(TAG, "AB variants: " + variants.size());
    }

    private static final class VariablesLogger
            extends com.clevertap.android.sdk.variables.callbacks.VariablesChangedCallback {

        private final String label;

        VariablesLogger(String label) {
            this.label = label;
        }

        @Override
        public void variablesChanged() {
            Log.d(TAG, "Variables " + label);
        }
    }

    // ---------------------------------------------------------------------------------------------- legacy

    @SuppressWarnings("deprecation")
    public static void legacyFeatureFlagsAndProductConfig(@NonNull CleverTapAPI cleverTap) {
        cleverTap.setCTFeatureFlagsListener(new CTFeatureFlagsListener() {
            @Override
            public void featureFlagsUpdated() {
                Log.d(TAG, "Feature flags updated");
            }
        });
        CTFeatureFlagsController featureFlags = cleverTap.featureFlag();
        if (featureFlags != null) {
            Log.d(TAG, "Dark mode flag: " + featureFlags.get("dark_mode", false));
        }
        cleverTap.setCTProductConfigListener(new CTProductConfigListener() {
            @Override
            public void onActivated() {
            }

            @Override
            public void onFetched() {
            }

            @Override
            public void onInit() {
            }
        });
        CTProductConfigController productConfig = cleverTap.productConfig();
        if (productConfig != null) {
            productConfig.fetchAndActivate();
        }
    }
}
