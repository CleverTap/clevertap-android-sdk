package com.clevertap.android.pushtemplates;

import android.content.Context;
import android.content.Intent;

import com.clevertap.android.sdk.pushnotification.CTPushNotificationReceiver;

/**
 * Handles a click on a Push Templates notification: drops a missing deep link from the intent, lets
 * {@link CTPushNotificationReceiver} handle the click, then deletes the template's downloaded images and its silent
 * notification channel in the background.
 * <p>
 * Kept in Java on purpose (SDK-6434): Kotlin app subclasses written against 8.x override {@code onReceive} with
 * either {@code Context}/{@code Intent} or {@code Context?}/{@code Intent?}; only a Java class accepts both. Do not
 * convert this file to Kotlin.
 */
@SuppressWarnings("deprecation") // CTPushNotificationReceiver is deprecated; this receiver still extends it.
public class PTPushNotificationReceiver extends CTPushNotificationReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        PTPushNotificationReceiverImpl.removeMissingDeepLink(intent);

        super.onReceive(context, intent);

        PTPushNotificationReceiverImpl.cleanUpFiles(context, intent);
    }
}
