package com.clevertap.android.pushtemplates

import android.content.Context
import android.content.Intent
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * SDK-6434: Kotlin app subclasses written against 8.x override `onReceive` with either non-null or nullable parameters.
 * This file only has to compile; the test instantiates each subclass.
 */
@RunWith(RobolectricTestRunner::class)
class ReceiverOverrideStylesCompileTest {

    private class PTReceiverNonNull : PTPushNotificationReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            super.onReceive(context, intent)
        }
    }

    private class PTReceiverNullable : PTPushNotificationReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            super.onReceive(context, intent)
        }
    }

    private class TemplateReceiverNonNull : PushTemplateReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            super.onReceive(context, intent)
        }
    }

    private class TemplateReceiverNullable : PushTemplateReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            super.onReceive(context, intent)
        }
    }

    @Test
    fun bothOverrideStylesCompile() {
        listOf(PTReceiverNonNull(), PTReceiverNullable(), TemplateReceiverNonNull(), TemplateReceiverNullable())
            .forEach { assertNotNull(it) }
    }
}
