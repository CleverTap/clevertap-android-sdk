package com.clevertap.android.sdk.network.fetch

import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.CoreMetaData
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.inbox.CTInboxMessage
import com.clevertap.android.sdk.network.QueueHeaderBuilder
import com.clevertap.android.sdk.network.api.CtApi
import com.clevertap.android.sdk.utils.Clock
import java.io.IOException
import java.net.HttpURLConnection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Batch V2 inbox-delete sync — N ids in one HTTP call to `inbox/v2/deleteMessages`.
 *
 * Maps HTTP outcomes the same way [InboxFetchCall] does:
 * - HTTP 200 → [CallResult.Success] (Unit; no payload)
 * - any non-200 HTTP status → [CallResult.Disabled]
 * - any exception during build/send → [CallResult.NetworkFailure]
 */
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class InboxDeleteCall(
    private val ctApi: CtApi,
    private val queueHeaderBuilder: QueueHeaderBuilder,
    private val messages: List<CTInboxMessage>,
    private val coreMetaData: CoreMetaData,
    private val packageName: String,
    private val logger: ILogger,
    private val clock: Clock = Clock.REAL, // stamps `ep` on requests to the backend, so device time
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : EndpointCall<Unit> {

    override suspend fun execute(): CallResult<Unit> =
        withContext(dispatcher) {
            if (messages.isEmpty()) {
                return@withContext CallResult.Success(Unit)
            }

            val body =
                try {
                    val header =
                        queueHeaderBuilder.buildHeader(null)
                            ?: return@withContext CallResult.NetworkFailure(IOException("header build failed"))
                    EventRequestBody(header, buildDeletePayload(messages)).toJsonString()
                } catch (e: Exception) {
                    return@withContext CallResult.NetworkFailure(e)
                }

            logger.debug("InboxV2", "Send delete (n=${messages.size}): $body")

            try {
                ctApi.sendInboxDelete(body).use { response ->
                    when (response.code) {
                        HttpURLConnection.HTTP_OK -> {
                            logger.verbose("InboxV2", "delete sent successfully (n=${messages.size})")
                            CallResult.Success(Unit)
                        }
                        else -> {
                            logger.info("InboxV2", "delete HTTP ${response.code} — V2 inbox disabled for session")
                            CallResult.Disabled
                        }
                    }
                }
            } catch (e: Exception) {
                logger.verbose("InboxV2", "delete failed: $e")
                CallResult.NetworkFailure(e)
            }
        }

    private fun buildDeletePayload(messages: List<CTInboxMessage>): JSONObject {
        val arr = JSONArray()
        for (m in messages) {
            val obj = JSONObject().put(Constants.WZRK_MID, m.messageId)
            val params = m.wzrkParams
            params.keys().forEach { key -> obj.put(key, params.get(key)) }
            arr.put(obj)
        }
        val payload = JSONObject().put("type", TYPE_DELETE_MESSAGES).put(KEY_MESSAGES, arr)
        stampEventMetadata(target = payload, coreMetaData = coreMetaData, clock = clock, packageName = packageName)
        return payload
    }

    private companion object {
        const val TYPE_DELETE_MESSAGES = "deleteMessages"
        const val KEY_MESSAGES = "messages"
    }
}
