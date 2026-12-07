package com.clevertap.android.sdk;

import com.clevertap.android.sdk.interfaces.OnInitCleverTapIDListener;

import org.json.JSONObject;

/**
 * <p style="color:red;font-size: 25px;margin-left:10px">&#9760;</p>
 * <b><span style="color:#4d2e00;background:#ffcc99" >Deprecated as of version <code>4.2.0</code> and will be
 * removed in future versions</span>
 * </b><br>
 * <code>Use {@link CleverTapAPI#getCleverTapID(OnInitCleverTapIDListener)} instead</code>
 * <p>
 * Kept in Java on purpose (SDK-6395) so the 8.x bytecode shape stays the same. The parameters are
 * unannotated on purpose, so a Kotlin override compiles whether it declares them as {@code T} or
 * {@code T?}, as 8.x code could. Each {@code @param} states whether the SDK can pass {@code null}.
 * Do not convert this file to Kotlin.
 *
 * @deprecated Deprecated as of version 4.2.0 and will be removed in future versions. Use
 * {@link CleverTapAPI#getCleverTapID(OnInitCleverTapIDListener)} instead
 */
@Deprecated
public interface SyncListener {

    /**
     * Intended to report profile changes. The SDK no longer calls this method; it is kept only so
     * existing implementations still compile.
     *
     * @param updates the changed profile properties
     */
    void profileDataUpdated(JSONObject updates);

    /**
     * Notifies Listener when deviceID is generated successfully: at start-up on the main thread,
     * and when the user switches (for example through {@code onUserLogin}) on a CleverTap
     * background thread. Avoid lengthy operations in this callback.
     *
     * @param CleverTapID Identifier, can be Custom CleverTapID, Google AD ID or SDK generated CleverTapID;
     *                    never null
     */
    void profileDidInitialize(String CleverTapID);
}
