package com.clevertap.android.hms

import com.clevertap.android.shared.test.BaseTestCase
import com.huawei.hms.push.RemoteMessage
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * SDK-6434: Kotlin app subclasses written against 8.x override `onMessageReceived` and `onNewToken` with either
 * non-null or nullable parameters. This file only has to compile; the test instantiates each subclass.
 */
class ServiceOverrideStylesCompileTest : BaseTestCase() {

    private class ServiceNonNull : CTHmsMessageService() {
        override fun onMessageReceived(remoteMessage: RemoteMessage) {
            super.onMessageReceived(remoteMessage)
        }

        override fun onNewToken(token: String) {
            super.onNewToken(token)
        }
    }

    private class ServiceNullable : CTHmsMessageService() {
        override fun onMessageReceived(remoteMessage: RemoteMessage?) {
            super.onMessageReceived(remoteMessage)
        }

        override fun onNewToken(token: String?) {
            super.onNewToken(token)
        }
    }

    @Test
    fun bothOverrideStylesCompile() {
        listOf(ServiceNonNull(), ServiceNullable()).forEach { assertNotNull(it) }
    }
}
