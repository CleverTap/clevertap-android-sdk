package com.clevertap.android.geofence

import android.content.Context
import android.content.Intent
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * SDK-6434: Kotlin app subclasses written against 8.x override `onReceive` with either non-null or nullable parameters.
 * This file only has to compile; the test instantiates each subclass.
 */
class ReceiverOverrideStylesCompileTest : BaseTestCase() {

    private class BootReceiverNonNull : CTGeofenceBootReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            super.onReceive(context, intent)
        }
    }

    private class BootReceiverNullable : CTGeofenceBootReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            super.onReceive(context, intent)
        }
    }

    private class GeofenceReceiverNonNull : CTGeofenceReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            super.onReceive(context, intent)
        }
    }

    private class GeofenceReceiverNullable : CTGeofenceReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            super.onReceive(context, intent)
        }
    }

    private class LocationReceiverNonNull : CTLocationUpdateReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            super.onReceive(context, intent)
        }
    }

    private class LocationReceiverNullable : CTLocationUpdateReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            super.onReceive(context, intent)
        }
    }

    @Test
    fun bothOverrideStylesCompile() {
        listOf(
                BootReceiverNonNull(),
                BootReceiverNullable(),
                GeofenceReceiverNonNull(),
                GeofenceReceiverNullable(),
                LocationReceiverNonNull(),
                LocationReceiverNullable(),
            )
            .forEach { assertNotNull(it) }
    }
}
