package com.clevertap.android.sdk.pushnotification

import android.content.Context
import android.content.Intent
import com.clevertap.android.sdk.pushnotification.fcm.CTFirebaseMessagingReceiver
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * SDK-6434: Kotlin app subclasses written against 8.x override `onReceive` with either non-null or nullable parameters.
 * This file only has to compile; the test instantiates each subclass.
 */
@Suppress("DEPRECATION")
@RunWith(RobolectricTestRunner::class)
class ReceiverOverrideStylesCompileTest {

    private class PushReceiverNonNull : CTPushNotificationReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            super.onReceive(context, intent)
        }
    }

    private class PushReceiverNullable : CTPushNotificationReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            super.onReceive(context, intent)
        }
    }

    private class FirebaseReceiverNonNull : CTFirebaseMessagingReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            super.onReceive(context, intent)
        }

        override fun onNotificationRendered(isRendered: Boolean) {
            super.onNotificationRendered(isRendered)
        }
    }

    private class FirebaseReceiverNullable : CTFirebaseMessagingReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            super.onReceive(context, intent)
        }
    }

    @Test
    fun bothOverrideStylesCompile() {
        listOf(PushReceiverNonNull(), PushReceiverNullable(), FirebaseReceiverNonNull(), FirebaseReceiverNullable())
            .forEach { assertNotNull(it) }
    }
}
