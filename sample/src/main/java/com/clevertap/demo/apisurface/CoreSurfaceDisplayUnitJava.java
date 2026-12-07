package com.clevertap.demo.apisurface;

import android.os.Parcel;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.displayunits.CTDisplayUnitType;
import com.clevertap.android.sdk.displayunits.DisplayUnitCache;
import com.clevertap.android.sdk.displayunits.DisplayUnitListener;
import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnit;
import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnitContent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import kotlin.enums.EnumEntries;
import org.json.JSONObject;

/**
 * Compile-only coverage of the clevertap-core public API from Java (SDK-6444): Native Display units, their contents
 * and types, the display unit listener and a custom display unit cache. Not called by the app.
 */
@SuppressWarnings("unused")
final class CoreSurfaceDisplayUnitJava {

    private static final String TAG = "CoreSurfaceDisplayUnitJava";

    private CoreSurfaceDisplayUnitJava() {
    }

    /** An in-memory display unit cache, as an app that wants to own Native Display storage would provide. */
    static final class InMemoryDisplayUnitCache implements DisplayUnitCache {

        private final Map<String, CleverTapDisplayUnit> units = new LinkedHashMap<>();

        @Nullable
        @Override
        public ArrayList<CleverTapDisplayUnit> getAllDisplayUnits() {
            return units.isEmpty() ? null : new ArrayList<>(units.values());
        }

        @Nullable
        @Override
        public CleverTapDisplayUnit getDisplayUnitForID(@Nullable String unitID) {
            return unitID == null ? null : units.get(unitID);
        }

        @Override
        public void updateDisplayUnits(List<CleverTapDisplayUnit> displayUnits) {
            units.clear();
            for (CleverTapDisplayUnit unit : displayUnits) {
                String id = unit.getUnitID();
                if (id != null) {
                    units.put(id, unit);
                }
            }
        }

        @Override
        public void reset() {
            units.clear();
        }
    }

    static void register(@NonNull CleverTapAPI cleverTap) {
        cleverTap.setDisplayUnitCache(new InMemoryDisplayUnitCache());
        cleverTap.setDisplayUnitListener(new DisplayUnitListener() {
            @Override
            public void onDisplayUnitsLoaded(ArrayList<CleverTapDisplayUnit> units) {
                for (CleverTapDisplayUnit unit : units) {
                    render(cleverTap, unit);
                }
            }
        });
    }

    static void query(@NonNull CleverTapAPI cleverTap) {
        ArrayList<CleverTapDisplayUnit> all = cleverTap.getAllDisplayUnits();
        if (all != null) {
            Log.d(TAG, all.size() + " display units");
        }
        CleverTapDisplayUnit unit = cleverTap.getDisplayUnitForId("unit-1");
        if (unit != null) {
            render(cleverTap, unit);
        }
    }

    static void render(@NonNull CleverTapAPI cleverTap, @NonNull CleverTapDisplayUnit unit) {
        String unitId = unit.getUnitID();
        CTDisplayUnitType type = unit.getType();
        HashMap<String, String> extras = unit.getCustomExtras();
        JSONObject json = unit.getJsonObject();
        JSONObject wzrkFields = unit.getWZRKFields();
        String error = unit.getError();
        Log.d(TAG, unitId + " " + (type != null ? type.toString() : "unknown") + " bg=" + unit.getBgColor()
                + " extras=" + (extras != null ? extras : "{}") + " json=" + json + " wzrk=" + wzrkFields
                + " error=" + error + " " + unit.toString());
        if (unitId == null) {
            return;
        }
        cleverTap.pushDisplayUnitViewedEventForID(unitId);
        ArrayList<CleverTapDisplayUnitContent> contents = unit.getContents();
        if (contents == null) {
            return;
        }
        for (int i = 0; i < contents.size(); i++) {
            CleverTapDisplayUnitContent content = contents.get(i);
            readContent(content);
            HashMap<String, Object> metaData = unit.getMetaDataForContent(i);
            cleverTap.pushDisplayUnitElementViewedEventForID(unitId, metaData);
            cleverTap.pushDisplayUnitElementClickedEventForID(unitId, metaData);
        }
        cleverTap.pushDisplayUnitClickedEventForID(unitId);
    }

    static void readContent(@NonNull CleverTapDisplayUnitContent content) {
        HashMap<String, Object> metaData = content.getMetaData();
        Log.d(TAG, content.getTitle() + " " + content.getTitleColor() + " " + content.getMessage() + " "
                + content.getMessageColor() + " " + content.getIcon() + " " + content.getMedia() + " "
                + content.getPosterUrl() + " " + content.getActionUrl() + " " + content.getContentType()
                + " error=" + content.getError() + " meta=" + (metaData != null ? metaData : "{}") + " "
                + content.toString());
        if (content.mediaIsImage() || content.mediaIsGIF()) {
            Log.d(TAG, "image");
        } else if (content.mediaIsVideo() || content.mediaIsAudio()) {
            Log.d(TAG, "streamable");
        }
    }

    static void parcels(@NonNull CleverTapDisplayUnit unit, @NonNull CleverTapDisplayUnitContent content) {
        Parcel parcel = Parcel.obtain();
        try {
            unit.writeToParcel(parcel, unit.describeContents());
            content.writeToParcel(parcel, content.describeContents());
            parcel.setDataPosition(0);
            CleverTapDisplayUnit unitCopy = CleverTapDisplayUnit.CREATOR.createFromParcel(parcel);
            CleverTapDisplayUnitContent contentCopy = CleverTapDisplayUnitContent.CREATOR.createFromParcel(parcel);
            Log.d(TAG, unitCopy.getUnitID() + " " + contentCopy.getTitle());
        } finally {
            parcel.recycle();
        }
    }

    static void types() {
        for (CTDisplayUnitType type : CTDisplayUnitType.values()) {
            Log.d(TAG, type.name() + " -> " + type.toString());
        }
        EnumEntries<CTDisplayUnitType> entries = CTDisplayUnitType.getEntries();
        CTDisplayUnitType parsed = CTDisplayUnitType.valueOf("CAROUSEL");
        CTDisplayUnitType[] all = {CTDisplayUnitType.SIMPLE, CTDisplayUnitType.SIMPLE_WITH_IMAGE,
                CTDisplayUnitType.CAROUSEL, CTDisplayUnitType.CAROUSEL_WITH_IMAGE, CTDisplayUnitType.MESSAGE_WITH_ICON,
                CTDisplayUnitType.CUSTOM_KEY_VALUE};
        Log.d(TAG, entries.size() + " " + parsed.name() + " " + all.length);
    }
}
