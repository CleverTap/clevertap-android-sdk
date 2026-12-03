package com.clevertap.android.pushtemplates;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Handles the clicks on interactive push templates (rating, product display, input box, manual carousel, five icons,
 * vertical image) and the dismissal of template notifications.
 * <p>
 * Kept in Java on purpose (SDK-6434): Kotlin app subclasses written against 8.x override {@code onReceive} with
 * either {@code Context}/{@code Intent} or {@code Context?}/{@code Intent?}; only a Java class accepts both. Do not
 * convert this file to Kotlin.
 */
public class PushTemplateReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        PushTemplateReceiverImpl.onReceive(context, intent);
    }
}
