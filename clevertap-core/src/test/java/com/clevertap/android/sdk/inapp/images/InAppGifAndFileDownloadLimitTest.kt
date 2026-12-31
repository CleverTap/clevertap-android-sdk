package com.clevertap.android.sdk.inapp.images

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clevertap.android.sdk.inapp.images.memory.MemoryCreator
import com.clevertap.android.sdk.utils.CTCaches
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Downloads a GIF and a file from a local server, through the real [FileFetchApi], to check what happens when the
 * download is bigger than the disk cache accepts (5 MB).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [28])
class InAppGifAndFileDownloadLimitTest {

    @get:Rule val temp = TemporaryFolder()

    private var server: ServerSocket? = null

    @Before
    fun setUp() {
        CTCaches.clear()
    }

    @After
    fun tearDown() {
        server?.close()
        CTCaches.clear()
    }

    private fun serve(kb: Int, chunked: Boolean): String {
        val body = ByteArray(kb * 1024) { 1 }
        val ss = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        server = ss
        thread(isDaemon = true) {
            while (!ss.isClosed) {
                try {
                    val client = ss.accept()
                    thread(isDaemon = true) {
                        try {
                            client.getInputStream().read(ByteArray(4096))
                            val out = client.getOutputStream()
                            if (chunked) {
                                out.write(
                                    ("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\n" +
                                            "Transfer-Encoding: chunked\r\nConnection: close\r\n\r\n")
                                        .toByteArray(),
                                )
                                var offset = 0
                                while (offset < body.size) {
                                    val n = minOf(16384, body.size - offset)
                                    out.write("${Integer.toHexString(n)}\r\n".toByteArray())
                                    out.write(body, offset, n)
                                    out.write("\r\n".toByteArray())
                                    offset += n
                                }
                                out.write("0\r\n\r\n".toByteArray())
                            } else {
                                out.write(
                                    ("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\n" +
                                            "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n")
                                        .toByteArray(),
                                )
                                out.write(body)
                            }
                            out.flush()
                            client.close()
                        } catch (_: Exception) {
                            // the SDK may close the connection early, that is expected
                        }
                    }
                } catch (_: Exception) {
                    // server closed
                }
            }
        }
        return "http://127.0.0.1:${ss.localPort}/f"
    }

    private fun provider(): FileResourceProvider {
        val caches =
            CTCaches.instance(
                inAppImageMemoryV1 = MemoryCreator.createInAppImageMemoryV1(temp.newFolder(), null),
                inAppGifMemoryV1 = MemoryCreator.createInAppGifMemoryV1(temp.newFolder(), null),
                fileMemory = MemoryCreator.createFileMemoryV2(temp.newFolder(), null),
            )
        return FileResourceProvider(
            images = temp.newFolder(),
            gifs = temp.newFolder(),
            allFileTypesDir = temp.newFolder(),
            inAppRemoteSource = FileFetchApi(),
            ctCaches = caches,
        )
    }

    @Test
    fun `gif under the limit is downloaded and saved`() {
        val bytes = provider().fetchInAppGifV1(serve(4870, chunked = false))

        assertEquals(4870 * 1024, assertNotNull(bytes).size)
    }

    @Test
    fun `gif over the limit gives null and no exception`() {
        assertNull(provider().fetchInAppGifV1(serve(5608, chunked = false)))
    }

    @Test
    fun `gif over the limit gives null when the server sends no length`() {
        assertNull(provider().fetchInAppGifV1(serve(5608, chunked = true)))
    }

    @Test
    fun `file under the limit is downloaded and saved`() {
        val bytes = provider().fetchFile(serve(4870, chunked = false))

        assertEquals(4870 * 1024, assertNotNull(bytes).size)
    }

    @Test
    fun `file over the limit gives null and no exception`() {
        assertNull(provider().fetchFile(serve(5608, chunked = false)))
    }

    @Test
    fun `file over the limit gives null when the server sends no length`() {
        assertNull(provider().fetchFile(serve(5608, chunked = true)))
    }
}
