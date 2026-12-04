package com.clevertap.android.sdk.network.fetch

import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.CoreMetaData
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.network.QueueHeaderBuilder
import com.clevertap.android.sdk.network.api.CtApi
import com.clevertap.android.sdk.utils.Clock
import java.io.IOException
import java.net.HttpURLConnection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * HTTP + parse for `POST /inbox/v2/getMessages`.
 *
 * Builds a fresh request body on every call (so post-login GUID is picked up), invokes [CtApi.sendInboxFetch], and maps
 * the outcome to a [CallResult]:
 * - HTTP 200 with parseable body → [CallResult.Success] carrying the JSON
 * - HTTP 200 with empty body → [CallResult.NetworkFailure]
 * - any non-200 HTTP status → [CallResult.Disabled]
 * - any exception during build/send/parse → [CallResult.NetworkFailure]
 *
 * Runs on the injected [dispatcher] (default [Dispatchers.IO]) so a caller on the main thread still moves network work
 * off the UI thread.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class InboxFetchCall(
    // Supplier so CtApi is created on the network dispatcher, not at
    // factory-construction time — `CtApiWrapper.ctApi` is @get:WorkerThread
    // (same pattern as `InboxDeleteCoordinator.dbAdapterProvider`).
    private val ctApiProvider: () -> CtApi,
    private val queueHeaderBuilder: QueueHeaderBuilder,
    private val coreMetaData: CoreMetaData,
    private val packageName: String,
    private val logger: ILogger,
    private val clock: Clock = Clock.REAL, // stamps `ep` on requests to the backend, so device time
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : EndpointCall<JSONObject> {

    override suspend fun execute(): CallResult<JSONObject> =
        withContext(dispatcher) {
            val body =
                try {
                    val header =
                        queueHeaderBuilder.buildHeader(null)
                            ?: return@withContext CallResult.NetworkFailure(IOException("header build failed"))
                    val event =
                        buildInboxV2Event(
                            evtName = Constants.WZRK_FETCH,
                            evtData = JSONObject().put("t", Constants.FETCH_TYPE_INBOX_V2),
                            coreMetaData = coreMetaData,
                            clock = clock,
                            packageName = packageName,
                        )
                    EventRequestBody(header, event).toJsonString()
                } catch (e: Exception) {
                    return@withContext CallResult.NetworkFailure(e)
                }

            logger.debug("InboxV2", "Send fetch (t=${Constants.FETCH_TYPE_INBOX_V2}): $body")

            try {
                ctApiProvider().sendInboxFetch(body).use { response ->
                    when (response.code) {
                        HttpURLConnection.HTTP_OK -> {
                            val raw =
                                response.readBody() ?: return@use CallResult.NetworkFailure(IOException("empty body"))
                            logger.verbose("InboxV2", "fetch sent successfully (HTTP 200, ${raw.length} bytes)")
                            CallResult.Success(JSONObject(raw))
                        }
                        else -> {
                            logger.info("InboxV2", "HTTP ${response.code} — V2 inbox disabled for session")
                            CallResult.Disabled
                        }
                    }
                }
            } catch (e: Exception) {
                logger.verbose("InboxV2", "fetch failed: $e")
                CallResult.NetworkFailure(e)
            }
        }
}
