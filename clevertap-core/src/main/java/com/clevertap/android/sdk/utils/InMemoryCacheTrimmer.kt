package com.clevertap.android.sdk.utils

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import androidx.annotation.RestrictTo
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Frees the SDK's in-memory image and file caches when the system asks apps to release memory: when the app's UI is no
 * longer visible, and when the device is low on memory.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class InMemoryCacheTrimmer(private val free: () -> Unit = CTCaches.Companion::freeInMemory) :
    ComponentCallbacks2 {

    override fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            freeSafely()
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onLowMemory() {
        freeSafely()
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    private fun freeSafely() {
        try {
            free()
        } catch (_: Throwable) {
            // freeing a cache must never take the host app down
        }
    }

    companion object {
        private val registered = AtomicBoolean(false)

        /** Registers one trimmer for the whole process, however many CleverTap instances there are. */
        fun register(context: Context) {
            if (registered.compareAndSet(false, true)) {
                context.applicationContext.registerComponentCallbacks(InMemoryCacheTrimmer())
            }
        }
    }
}
