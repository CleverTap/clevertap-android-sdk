package com.clevertap.android.sdk.pushnotification;

import java.util.HashMap;

/**
 * Interface definition for a callback to be invoked whenever push notification payload is received.
 * <p>
 * Kept in Java on purpose (SDK-6395) so the 8.x bytecode shape stays the same. The parameter is
 * unannotated on purpose, so a Kotlin override compiles whether it declares it as {@code T} or
 * {@code T?}, as 8.x code could. The {@code @param} states whether the SDK can pass {@code null}.
 * Do not convert this file to Kotlin.
 */
public interface CTPushNotificationListener {

    /**
     * Receives a callback whenever push notification payload is received.
     *
     * @param payload the push payload; never null, though some values can be null
     */
    void onNotificationClickedPayloadReceived(HashMap<String, Object> payload);
}
