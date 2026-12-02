package com.clevertap.android.sdk.pushnotification.fcm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.RestrictTo;

import com.clevertap.android.sdk.interfaces.NotificationRenderedListener;

/**
 * Receiver to receive firebase messaging broadcast directly from OS. This guarantees OS delivered broadcast reaches to
 * Receiver directly instead of FirebaseMessagingService.
 * <p>
 * Kept in Java on purpose (SDK-6434): Kotlin app subclasses written against 8.x override {@code onReceive} with
 * either {@code Context}/{@code Intent} or {@code Context?}/{@code Intent?}; only a Java class accepts both. Do not
 * convert this file to Kotlin.
 */
public class CTFirebaseMessagingReceiver extends BroadcastReceiver implements NotificationRenderedListener {

    private final CTFirebaseMessagingReceiverImpl impl = new CTFirebaseMessagingReceiverImpl();

    /**
     * Callback when notification is rendered by core sdk.
     *
     * @param isRendered true if rendered successfully
     */
    @Override
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    public void onNotificationRendered(boolean isRendered) {
        impl.onNotificationRendered();
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        impl.onReceive(this, context, intent);
    }
}
