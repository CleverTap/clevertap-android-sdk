package com.clevertap.android.sdk.network

import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.CoreMetaData
import com.clevertap.android.sdk.network.api.ContentFetchRequestBody
import com.clevertap.android.sdk.network.api.CtApiWrapper
import com.clevertap.android.sdk.network.http.Response
import com.clevertap.android.sdk.response.CTResponseSource
import com.clevertap.android.sdk.response.ClevertapResponseHandler
import com.clevertap.android.sdk.toJsonOrNull
import com.clevertap.android.sdk.utils.Clock
import com.clevertap.android.sdk.utils.CtDefaultDispatchers
import com.clevertap.android.sdk.utils.DispatcherProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalCoroutinesApi::class)
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class ContentFetchManager(
    config: CleverTapInstanceConfig,
    private val coreMetaData: CoreMetaData,
    private val queueHeaderBuilder: QueueHeaderBuilder,
    private val ctApiWrapper: CtApiWrapper,
    private val parallelRequests: Int = DEFAULT_PARALLEL_REQUESTS,
    private val clock: Clock = Clock.REAL, // stamps `ep` on requests to the backend, so device time
    private val dispatchers: DispatcherProvider = CtDefaultDispatchers(),
) {
    companion object {
        private const val DEFAULT_PARALLEL_REQUESTS = 5
        private const val TAG = "ContentFetch"
        private const val HTTP_TOO_MANY_REQUESTS = 429
    }

    var clevertapResponseHandler: ClevertapResponseHandler? = null

    // Fired once when a content-fetch batch settles (success/error/timeout/cancellation). Drives the
    // app-launch arbitration window close. Wired in CleverTapFactory.
    var onFetchBatchComplete: (() -> Unit)? = null

    var parentJob = SupervisorJob()

    private var scope =
        CoroutineScope(
            parentJob + dispatchers.io().limitedParallelism(parallelRequests),
        )
    private val logger = config.logger

    fun handleContentFetch(
        contentFetchItems: JSONArray,
        packageName: String,
        firesArbitrationComplete: Boolean = false,
    ) {
        scope.launch {
            try {
                val payload = getContentFetchPayload(contentFetchItems, packageName)
                if (payload.length() > 0) {
                    sendContentFetchRequest(payload)
                } else {
                    logger.verbose(TAG, "No valid content fetch items to send.")
                }
            } catch (_: CancellationException) {
                logger.verbose(TAG, "Fetch job was cancelled.")
            } catch (e: Exception) {
                logger.verbose(TAG, "Unexpected error during content fetch", e)
            } finally {
                // Settle the app-launch arbitration window ONLY for the batch that owns it — the /a1
                // whose content_fetch carries an app-launch in-app. Other batches (inbox / native
                // display / other events) run concurrently under limitedParallelism and must NOT close
                // the window: a non-owning fetch finishing first would show the /a1 winner early and
                // then let the real /content winner double-show. A throwing callback here (in a
                // finally) would crash the host app; contain it.
                if (firesArbitrationComplete) {
                    try {
                        onFetchBatchComplete?.invoke()
                    } catch (t: Throwable) {
                        logger.verbose(TAG, "Error in content fetch completion callback", t)
                    }
                }
            }
        }
    }

    private fun getContentFetchPayload(
        contentFetchItems: JSONArray,
        packageName: String,
    ): JSONArray {
        val payload = JSONArray()

        for (i in 0 until contentFetchItems.length()) {
            val item = contentFetchItems.opt(i) ?: continue
            try {
                val event = buildContentFetchEvent(packageName = packageName, item = item)
                payload.put(event)
                logger.verbose(TAG, "Added content fetch item: $item")
            } catch (e: Exception) {
                logger.verbose(TAG, "Error adding content fetch item: $item", e)
            }
        }

        return payload
    }

    private fun buildContentFetchEvent(packageName: String, item: Any): JSONObject {
        return getMetaData(packageName).apply { put(Constants.KEY_EVT_DATA, item) }
    }

    private fun getMetaData(packageName: String): JSONObject {
        return JSONObject().apply {
            put(Constants.KEY_TYPE, "event")
            put(Constants.KEY_EVT_NAME, "content_fetch")
            put("s", coreMetaData.currentSessionId)
            put("pg", CoreMetaData.getActivityCount())
            put("ep", clock.currentTimeSecondsInt())
            put("f", coreMetaData.isFirstSession)
            put("lsl", coreMetaData.lastSessionLength)
            put("pai", packageName)
            coreMetaData.screenName?.let { put("n", it) }
        }
    }

    private suspend fun sendContentFetchRequest(content: JSONArray): Boolean {
        val header = queueHeaderBuilder.buildHeader(null) ?: return false
        val body = ContentFetchRequestBody(header, content)
        logger.debug(TAG, "Fetching Content: $body")

        try {
            ctApiWrapper.ctApi.sendContentFetch(body).use { response ->
                return handleContentFetchResponse(response, !currentCoroutineContext().isActive)
            }
        } catch (e: Exception) {
            logger.debug(TAG, "An exception occurred while fetching content.", e)
            return false
        }
    }

    /** Handles the response from content fetch requests Processes through normal ResponseDecorator route */
    private fun handleContentFetchResponse(response: Response, isUserSwitching: Boolean): Boolean {
        if (response.isSuccess()) {
            val bodyString = response.readBody()
            val bodyJson = bodyString.toJsonOrNull()

            logger.info(TAG, "Content fetch response received successfully with isUserSwitching = $isUserSwitching")

            if (bodyString == null || bodyJson == null) {
                // B.E error; should never happen but consider this as success.
                return true
            }

            clevertapResponseHandler?.handleResponse(
                isFullResponse = false,
                bodyJson = bodyJson,
                bodyString = bodyString,
                isUserSwitching = isUserSwitching,
                source = CTResponseSource.CONTENT_FETCH,
            )
            return true
        } else {
            when (response.code) {
                HTTP_TOO_MANY_REQUESTS -> {
                    logger.info(
                        TAG,
                        "Content fetch request was rate limited (429). Consider reducing request frequency.",
                    )
                }

                else -> logger.info(TAG, "Content fetch request failed with response code: ${response.code}")
            }
            return false
        }
    }

    fun cancelAllResponseJobs() {
        logger.info(TAG, "Cancelling pending content fetch jobs")
        parentJob.cancel()
        runBlocking { parentJob.children.forEach { it.join() } }
        scope.cancel()
        resetScope()
    }

    private fun resetScope() {
        parentJob = SupervisorJob()
        scope =
            CoroutineScope(
                parentJob + dispatchers.io().limitedParallelism(parallelRequests),
            )
    }
}
