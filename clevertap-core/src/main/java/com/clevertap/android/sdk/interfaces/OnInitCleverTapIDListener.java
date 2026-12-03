package com.clevertap.android.sdk.interfaces;

/**
 * Notifies about CleverTapID generation through callback
 * <p>
 * Kept in Java on purpose (SDK-6395) so the 8.x bytecode shape stays the same. The parameter is
 * unannotated on purpose, so a Kotlin override compiles whether it declares it as {@code T} or
 * {@code T?}, as 8.x code could. The {@code @param} states whether the SDK can pass {@code null}.
 * Do not convert this file to Kotlin.
 */
public interface OnInitCleverTapIDListener {

    /**
     * Callback to hand over generated cleverTapID to listener
     *
     * @param cleverTapID Identifier, can be Custom CleverTapID, Google AD ID or SDK generated CleverTapID;
     *                    never null
     *                    <p><br><span style="color:red;background:#ffcc99" >&#9888; Callback will be received on main
     *                    thread, so avoid doing any lengthy operations from this callback </span></p>
     */
    void onInitCleverTapID(String cleverTapID);
}
