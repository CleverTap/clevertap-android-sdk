package com.clevertap.android.sdk.utils

import android.content.ComponentCallbacks2
import kotlin.test.assertEquals
import org.junit.Test

class InMemoryCacheTrimmerTest {

    private var freed = 0
    private val trimmer = InMemoryCacheTrimmer(free = { freed++ })

    @Test
    fun `frees when the UI is hidden`() {
        trimmer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertEquals(1, freed)
    }

    @Test
    fun `frees on the stronger background and complete levels`() {
        trimmer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        trimmer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_MODERATE)
        trimmer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
        assertEquals(3, freed)
    }

    @Test
    fun `does not free on the running levels while the app is visible`() {
        trimmer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE)
        trimmer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        assertEquals(0, freed)
    }

    @Test
    fun `frees on low memory`() {
        trimmer.onLowMemory()
        assertEquals(1, freed)
    }

    @Test
    fun `a failing free does not throw`() {
        InMemoryCacheTrimmer(free = { error("boom") }).onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
    }
}
