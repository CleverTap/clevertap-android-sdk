package com.clevertap.android.sdk.inapp.images.memory

import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.assertTrue
import org.junit.Test

/** Frees the in-memory cache while other threads read it. A reader must always get a cache back, never an exception. */
class InMemoryCacheFreeConcurrencyTest {

    private val config =
        MemoryConfig(
            minInMemorySizeKB = 512,
            optimistic = 1024,
            maxDiskSizeKB = 2048,
            diskDirectory = File("unused"),
        )

    private fun freeWhileReading(createInMemory: () -> Any?, freeInMemory: () -> Unit) {
        val errors = ConcurrentLinkedQueue<Throwable>()
        val done = AtomicBoolean(false)

        val readers =
            List(4) {
                thread {
                    try {
                        while (!done.get()) {
                            createInMemory()
                        }
                    } catch (t: Throwable) {
                        errors.add(t)
                        done.set(true)
                    }
                }
            }
        val freer = thread {
            try {
                repeat(ITERATIONS) { freeInMemory() }
            } catch (t: Throwable) {
                errors.add(t)
            } finally {
                done.set(true)
            }
        }

        freer.join()
        readers.forEach { it.join() }
        assertTrue(errors.isEmpty(), "reader or free failed: ${errors.firstOrNull()}")
    }

    @Test
    fun `image memory can be freed while it is read`() {
        val memory = InAppImageMemoryV1(config)
        freeWhileReading({ memory.createInMemory() }, { memory.freeInMemory() })
    }

    @Test
    fun `gif memory can be freed while it is read`() {
        val memory = InAppGifMemoryV1(config)
        freeWhileReading({ memory.createInMemory() }, { memory.freeInMemory() })
    }

    @Test
    fun `file memory can be freed while it is read`() {
        val memory = FileMemoryV2(config)
        freeWhileReading({ memory.createInMemory() }, { memory.freeInMemory() })
    }

    private companion object {
        const val ITERATIONS = 300_000
    }
}
