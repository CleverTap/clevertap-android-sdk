package com.clevertap.demo.apisurface;

import android.os.Parcel;
import android.os.Parcelable;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.clevertap.android.sdk.CTInboxListener;
import com.clevertap.android.sdk.CTInboxStyleConfig;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.FetchInboxCallback;
import com.clevertap.android.sdk.InboxMessageButtonListener;
import com.clevertap.android.sdk.InboxMessageListener;
import com.clevertap.android.sdk.inbox.CTInboxImageData;
import com.clevertap.android.sdk.inbox.CTInboxMessage;
import com.clevertap.android.sdk.inbox.CTInboxMessageContent;
import com.clevertap.android.sdk.inbox.CTInboxMessageType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import kotlin.enums.EnumEntries;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Compile-only coverage of the clevertap-core public API from Java (SDK-6444): App Inbox styling, messages, contents,
 * carousel images, message types and inbox listeners. Not called by the app.
 */
@SuppressWarnings("unused")
final class CoreSurfaceInboxJava {

    private static final String TAG = "CoreSurfaceInboxJava";

    private CoreSurfaceInboxJava() {
    }

    static void listeners(@NonNull CleverTapAPI cleverTap) {
        cleverTap.setCTNotificationInboxListener(new CTInboxListener() {
            @Override
            public void inboxDidInitialize() {
                cleverTap.showAppInbox(styleConfig());
            }

            @Override
            public void inboxMessagesDidUpdate() {
                Log.d(TAG, "unread " + cleverTap.getInboxMessageUnreadCount());
            }
        });
        cleverTap.setCTInboxMessageListener(new InboxMessageListener() {
            @Override
            public void onInboxItemClicked(CTInboxMessage message, int contentPageIndex, int buttonIndex) {
                Log.d(TAG, "clicked " + message.getMessageId() + " page " + contentPageIndex
                        + " button " + buttonIndex);
            }
        });
        InboxMessageButtonListener buttonListener = payload -> Log.d(TAG, "button payload " + payload);
        cleverTap.setInboxMessageButtonListener(buttonListener);
        FetchInboxCallback fetchCallback = success -> Log.d(TAG, "inbox fetched " + success);
        cleverTap.fetchInbox(fetchCallback);
        cleverTap.initializeInbox();
    }

    @NonNull
    static CTInboxStyleConfig styleConfig() {
        CTInboxStyleConfig style = new CTInboxStyleConfig();
        style.setNavBarTitle("Messages");
        style.setNavBarTitleColor("#FFFFFF");
        style.setNavBarColor("#2D3E50");
        style.setBackButtonColor("#FFFFFF");
        style.setInboxBackgroundColor("#F5F5F5");
        style.setFirstTabTitle("All");
        style.setTabs(new ArrayList<>(Arrays.asList("Offers", "Updates")));
        style.setSelectedTabColor("#0000FF");
        style.setSelectedTabIndicatorColor("#0000FF");
        style.setUnselectedTabColor("#808080");
        style.setTabBackgroundColor("#FFFFFF");
        style.setNoMessageViewText("No messages yet");
        style.setNoMessageViewTextColor("#000000");
        return style;
    }

    static void readStyle(@NonNull CTInboxStyleConfig style) {
        Log.d(TAG, style.getNavBarTitle() + style.getNavBarTitleColor() + style.getNavBarColor()
                + style.getBackButtonColor() + style.getInboxBackgroundColor() + style.getFirstTabTitle()
                + style.getSelectedTabColor() + style.getSelectedTabIndicatorColor() + style.getUnselectedTabColor()
                + style.getTabBackgroundColor() + style.getNoMessageViewText() + style.getNoMessageViewTextColor());
        if (style.isUsingTabs()) {
            for (String tab : style.getTabs()) {
                Log.d(TAG, "tab " + tab);
            }
        }
        Parcel parcel = Parcel.obtain();
        try {
            style.writeToParcel(parcel, style.describeContents());
            parcel.setDataPosition(0);
            CTInboxStyleConfig copy = CTInboxStyleConfig.CREATOR.createFromParcel(parcel);
            Log.d(TAG, "copied style " + copy.getNavBarTitle());
        } finally {
            parcel.recycle();
        }
    }

    static void messages(@NonNull CleverTapAPI cleverTap) {
        for (CTInboxMessage message : cleverTap.getAllInboxMessages()) {
            readMessage(message);
        }
        CTInboxMessage message = cleverTap.getInboxMessageForId("message-1");
        if (message != null && !message.isRead()) {
            cleverTap.markReadInboxMessage(message);
        }
    }

    static void readMessage(@NonNull CTInboxMessage message) {
        String title = message.getTitle();
        String body = message.getBody();
        String imageUrl = message.getImageUrl();
        String actionUrl = message.getActionUrl();
        String bgColor = message.getBgColor();
        String orientation = message.getOrientation();
        String campaignId = message.getCampaignId();
        CTInboxMessageType type = message.getType();
        List<String> tags = message.getTags();
        JSONObject customData = message.getCustomData();
        JSONObject data = message.getData();
        JSONObject wzrkParams = message.getWzrkParams();
        Log.d(TAG, message.getMessageId() + " " + title + " " + body + " " + imageUrl + " " + actionUrl + " "
                + bgColor + " " + orientation + " " + campaignId + " " + (type != null ? type.toString() : "unknown")
                + " " + tags + " " + customData + " " + data.length() + " " + wzrkParams
                + " sent=" + message.getDate() + " expires=" + message.getExpires());

        ArrayList<String> carouselImages = message.getCarouselImages();
        for (CTInboxImageData image : message.getCarouselImagesData()) {
            Log.d(TAG, "image " + image.getUrl() + " (" + image.getContentDescription() + ")");
        }
        for (CTInboxMessageContent content : message.getInboxMessageContents()) {
            readContent(content);
        }
        Log.d(TAG, carouselImages.size() + " carousel images");
    }

    static void readContent(@NonNull CTInboxMessageContent content) {
        Log.d(TAG, content.getTitle() + " " + content.getTitleColor() + " " + content.getMessage() + " "
                + content.getMessageColor() + " " + content.getIcon() + " " + content.getIconContentDescription()
                + " " + content.getMedia() + " " + content.getMediaContentDescription() + " "
                + content.getPosterUrl() + " " + content.getContentType() + " " + content.getActionUrl());
        if (content.mediaIsImage() || content.mediaIsGIF()) {
            Log.d(TAG, "image media");
        } else if (content.mediaIsStreamable()) {
            Log.d(TAG, "audio=" + content.mediaIsAudio() + " video=" + content.mediaIsVideo());
        }
        JSONArray links = content.getLinks();
        if (links == null) {
            return;
        }
        for (int i = 0; i < links.length(); i++) {
            JSONObject link = links.optJSONObject(i);
            if (link == null) {
                continue;
            }
            HashMap<String, String> keyValues = content.getLinkKeyValue(link);
            Log.d(TAG, "link " + content.getLinkText(link) + " " + content.getLinkColor(link) + " "
                    + content.getLinkBGColor(link) + " " + content.getLinktype(link) + " "
                    + content.getLinkUrl(link) + " " + content.getLinkCopyText(link) + " "
                    + (keyValues != null ? keyValues : "{}") + " fallback=" + content.isFallbackSettingsEnabled(link));
        }
    }

    @Nullable
    static CTInboxMessage messageFromJson() {
        try {
            CTInboxMessage message = new CTInboxMessage(new JSONObject("{\"_id\":\"message-1\"}"));
            Parcel parcel = Parcel.obtain();
            try {
                message.writeToParcel(parcel, message.describeContents());
                parcel.setDataPosition(0);
                Parcelable.Creator<CTInboxMessage> creator = CTInboxMessage.getCREATOR();
                CTInboxMessage copy = CTInboxMessage.CREATOR.createFromParcel(parcel);
                Log.d(TAG, "same creator " + (creator == CTInboxMessage.CREATOR));
                return copy;
            } finally {
                parcel.recycle();
            }
        } catch (JSONException e) {
            return null;
        }
    }

    static void contentParcel(@NonNull CTInboxMessageContent content) {
        Parcel parcel = Parcel.obtain();
        try {
            content.writeToParcel(parcel, content.describeContents());
            parcel.setDataPosition(0);
            Log.d(TAG, "copy " + CTInboxMessageContent.CREATOR.createFromParcel(parcel).getTitle());
        } finally {
            parcel.recycle();
        }
    }

    static void imageData() {
        CTInboxImageData image = new CTInboxImageData("https://example.com/a.png", "A red shoe");
        CTInboxImageData copy = image.copy(image.component1(), "A blue shoe: " + image.component2());
        Log.d(TAG, copy.toString() + " equal=" + copy.equals(image) + " hash=" + copy.hashCode());
    }

    static void messageTypes() {
        for (CTInboxMessageType type : CTInboxMessageType.values()) {
            Log.d(TAG, type.name() + " -> " + type);
        }
        EnumEntries<CTInboxMessageType> entries = CTInboxMessageType.getEntries();
        CTInboxMessageType simple = CTInboxMessageType.valueOf("SimpleMessage");
        List<CTInboxMessageType> all = Arrays.asList(CTInboxMessageType.SimpleMessage,
                CTInboxMessageType.IconMessage, CTInboxMessageType.CarouselMessage,
                CTInboxMessageType.CarouselImageMessage);
        Log.d(TAG, entries.size() + " " + simple + " " + all);
    }
}
