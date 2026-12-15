package com.clevertap.android.sdk.utils

import android.graphics.Bitmap
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.inapp.images.memory.Memory
import java.io.File

/** We have 3 caches in CT, image cache, gif cache, general file cache with different size configs */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class CTCaches
private constructor(
    private val inAppImageMemoryV1: Memory<Bitmap>,
    private val inAppGifMemoryV1: Memory<ByteArray>,
    private val fileMemory: Memory<ByteArray>,
) {

    companion object {

        @Volatile private var cachedInstance: CTCaches? = null

        fun instance(
            inAppImageMemoryV1: Memory<Bitmap>,
            inAppGifMemoryV1: Memory<ByteArray>,
            fileMemory: Memory<ByteArray>,
        ): CTCaches {
            if (cachedInstance == null) {
                synchronized(this) {
                    if (cachedInstance == null) {
                        cachedInstance =
                            CTCaches(
                                inAppImageMemoryV1 = inAppImageMemoryV1,
                                inAppGifMemoryV1 = inAppGifMemoryV1,
                                fileMemory = fileMemory,
                            )
                    }
                }
            }
            return cachedInstance!!
        }

        fun clear() {
            synchronized(this) { cachedInstance = null }
        }

        /**
         * Frees the in-memory part of all caches, if they exist yet. The disk copies stay, so an image is read again
         * from disk the next time it is needed. Safe to call from any thread and as often as needed.
         */
        fun freeInMemory() {
            cachedInstance?.freeInMemory()
        }
    }

    /** Releases the bitmaps and byte arrays held by the three in-memory caches. */
    fun freeInMemory() {
        inAppImageMemoryV1.freeInMemory()
        inAppGifMemoryV1.freeInMemory()
        fileMemory.freeInMemory()
    }

    fun imageInMemory(): InMemoryLruCache<Pair<Bitmap, File>> {
        return inAppImageMemoryV1.createInMemory()
    }

    fun gifInMemory(): InMemoryLruCache<Pair<ByteArray, File>> {
        return inAppGifMemoryV1.createInMemory()
    }

    fun fileInMemory(): InMemoryLruCache<Pair<ByteArray, File>> {
        return fileMemory.createInMemory()
    }

    fun imageDiskMemory(): DiskMemory {
        return inAppImageMemoryV1.createDiskMemory()
    }

    fun gifDiskMemory(): DiskMemory {
        return inAppGifMemoryV1.createDiskMemory()
    }

    fun fileDiskMemory(): DiskMemory {
        return fileMemory.createDiskMemory()
    }
}
