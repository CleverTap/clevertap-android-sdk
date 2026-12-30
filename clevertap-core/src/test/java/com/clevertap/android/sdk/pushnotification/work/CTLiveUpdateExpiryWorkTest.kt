package com.clevertap.android.sdk.pushnotification.work

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.CleverTapInstanceStore
import com.clevertap.android.sdk.StorageHelper
import com.clevertap.android.sdk.pushnotification.LiveUpdateTopicEntry
import com.clevertap.android.sdk.pushnotification.LiveUpdateTopicStore
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CTLiveUpdateExpiryWorkTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store =
        LiveUpdateTopicStore(StorageHelper.getPreferences(context, LiveUpdateTopicStore.PREFS_NAMESPACE))

    @Before
    fun setUp() {
        CleverTapInstanceStore.replaceAll(null)
        mockkObject(CleverTapAPI.Companion)
    }

    @After
    fun tearDown() {
        unmockkObject(CleverTapAPI.Companion)
    }

    private fun worker(topic: String, accountId: String): CTLiveUpdateExpiryWork {
        val params =
            mockk<WorkerParameters>(relaxed = true) {
                every { inputData } returns
                    Data.Builder().putString("topic", topic).putString("accountId", accountId).build()
            }
        return CTLiveUpdateExpiryWork(context, params)
    }

    @Test
    fun `with no CleverTap instance - closes the run without creating one`() {
        store.put(
            LiveUpdateTopicEntry(
                topic = TOPIC,
                activityId = "run_1",
                accountId = ACCOUNT,
                subscribedAtSeconds = 1,
                expiresAtSeconds = 2,
            ),
        )

        val result = worker(TOPIC, ACCOUNT).doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        assertNull(store.get(TOPIC))
        assertTrue(store.closedAt(TOPIC) != null)
        assertTrue(CleverTapInstanceStore.isEmpty())
        verify(exactly = 0) { CleverTapAPI.getDefaultInstance(any()) }
        verify(exactly = 0) { CleverTapAPI.getAvailableInstances(any()) }
    }

    private companion object {
        const val TOPIC = "ct_la_topic_1"
        const val ACCOUNT = "acc"
    }
}
