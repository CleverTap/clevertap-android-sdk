package com.clevertap.android.sdk.pushnotification;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.RestrictTo;

/**
 * Android 12 prevents components that start other activities inside services or broadcast receivers when notification
 * is opened. If this requirement is not met, the system will prevent the activity from starting.
 * <p>
 * As a part of these Android OS changes, CleverTap will be deprecating the CTPushNotificationReceiver class from v4.3.0
 * <p>
 * CTPushNotificationReceiver was used to handle Push notifications with deep links pointing inside the app or
 * third-party applications/URLs. The receiver would first raise the Notification Clicked event and then open the
 * Activity as mentioned in the deep link.
 * <p>
 * Android 12 restricts usage of notification trampolines, meaning that notification must start the activity directly on
 * the notification tap. Tracking of Notification Clicked events now happens in the
 * {@link com.clevertap.android.sdk.CleverTapAPI} instance registered by
 * {@link com.clevertap.android.sdk.ActivityLifecycleCallback}. The push payload is attached as an extra to the
 * notification intent and processed when the notification is tapped. If the deep link is to a third-party application
 * or a URL, then the Notification Clicked event will NO LONGER be tracked.
 * <p>
 * Kept in Java on purpose (SDK-6434): Kotlin app subclasses written against 8.x override {@code onReceive} with
 * either {@code Context}/{@code Intent} or {@code Context?}/{@code Intent?}; only a Java class accepts both. Do not
 * convert this file to Kotlin.
 *
 * @deprecated Deprecated since 4.3.0: Android 12 notification trampoline restrictions.
 */
@Deprecated
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
public class CTPushNotificationReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        CTPushNotificationReceiverImpl.onReceive(context, intent);
    }
}
