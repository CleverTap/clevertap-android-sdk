package com.clevertap.android.sdk.network.api

import android.net.Uri
import androidx.annotation.RestrictTo
import androidx.core.net.toUri
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.isNotNullAndBlank
import com.clevertap.android.sdk.network.http.CtHttpClient
import com.clevertap.android.sdk.network.http.Request
import com.clevertap.android.sdk.network.http.Response

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class CtApi(
    private val httpClient: CtHttpClient,
    val defaultDomain: String,
    var cachedDomain: String?,
    var cachedSpikyDomain: String?,
    var region: String?,
    var proxyDomain: String?,
    var spikyProxyDomain: String?,
    var customHandshakeDomain: String?,
    accountId: String,
    accountToken: String,
    sdkVersion: String,
    private val logger: Logger,
    private val logTag: String,
) {

    companion object {

        const val DEFAULT_CONTENT_TYPE = "application/json; charset=utf-8"
        const val DEFAULT_QUERY_PARAM_OS = "Android"

        // Request Headers
        const val HEADER_CUSTOM_HANDSHAKE = "X-CleverTap-Handshake-Domain"
        const val HEADER_CONTENT_TYPE = "Content-Type"
        const val HEADER_ACCOUNT_ID = "X-CleverTap-Account-ID"
        const val HEADER_ACCOUNT_TOKEN = "X-CleverTap-Token"
        const val HEADER_ENCRYPTION_ENABLED = "X-CleverTap-Encryption-Enabled"

        // Response Headers
        const val HEADER_MUTE: String = "X-WZRK-MUTE"
        const val HEADER_MUTE_DURATION: String = "X-WZRK-MUTE-DURATION"
        const val HEADER_DOMAIN_NAME: String = "X-WZRK-RD"
        const val SPIKY_HEADER_DOMAIN_NAME: String = "X-WZRK-SPIKY-RD"

        // Query Parameter Keys
        const val QUERY_PARAM_OS_KEY = "os"
        const val QUERY_PARAM_T_KEY = "t"
        const val QUERY_PARAM_Z_KEY = "z"
    }

    private val defaultHeaders: Map<String, String> =
        mapOf(
            HEADER_CONTENT_TYPE to DEFAULT_CONTENT_TYPE,
            HEADER_ACCOUNT_ID to accountId,
            HEADER_ACCOUNT_TOKEN to accountToken,
        )
    private val defaultQueryParams: Map<String, String> =
        mapOf(
            QUERY_PARAM_OS_KEY to DEFAULT_QUERY_PARAM_OS,
            QUERY_PARAM_T_KEY to sdkVersion,
            QUERY_PARAM_Z_KEY to accountId,
        )
    private val encryptionHeader = HEADER_ENCRYPTION_ENABLED to "true"

    private val spikyRegionSuffix = "-spiky"
    var currentRequestTimestampSeconds = 0
        private set

    fun sendQueue(
        body: String,
        isEncrypted: Boolean = false,
    ): Response =
        httpClient.execute(
            createRequest(
                baseUrl = getActualDomain(isViewedEvent = false) ?: defaultDomain,
                relativeUrl = "a1",
                body = body,
                headers =
                    if (isEncrypted) {
                        defaultHeaders.plus(encryptionHeader)
                    } else {
                        defaultHeaders
                    },
            ),
        )

    fun sendImpressions(body: String): Response =
        httpClient.execute(
            createRequest(
                baseUrl = getActualDomain(isViewedEvent = true) ?: defaultDomain,
                relativeUrl = "a1",
                body = body,
                headers = defaultHeaders,
            ),
        )

    /**
     * Sends content fetch request to the /content endpoint
     *
     * @param body The JSON payload to send
     * @return Response from the server
     */
    fun sendContentFetch(body: ContentFetchRequestBody): Response =
        httpClient.execute(
            createRequest(
                baseUrl = getActualDomain(isViewedEvent = false) ?: defaultDomain,
                relativeUrl = "content",
                body = body.toString(),
            ),
        )

    fun sendInboxFetch(body: String): Response =
        httpClient.execute(
            createRequest(
                baseUrl = getActualDomain(isViewedEvent = false) ?: defaultDomain,
                relativeUrl = "inbox/v2/getMessages",
                body = body,
                headers = defaultHeaders,
            ),
        )

    fun sendInboxDelete(body: String): Response =
        httpClient.execute(
            createRequest(
                baseUrl = getActualDomain(isViewedEvent = false) ?: defaultDomain,
                relativeUrl = "inbox/v2/deleteMessages",
                body = body,
                headers = defaultHeaders,
            ),
        )

    /**
     * Fetches content from an arbitrary URL (e.g., S3 URLs for in-app preview payloads). This is a simple GET request
     * without CleverTap-specific headers or query parameters.
     *
     * @param url The complete URL to fetch from
     * @return Response from the server
     */
    fun fetchFromUrl(url: String): Response {
        val uri = url.toUri()
        val request =
            Request(
                url = uri,
                headers = emptyMap(),
                body = null,
            )

        logger.verbose(logTag, "Fetching content from URL")
        return httpClient.execute(request)
    }

    fun performHandshakeForDomain(isViewedEvent: Boolean): Response {
        val baseUrl = getHandshakeDomain(isViewedEvent)

        // append extra info in header in-case we are using custom handshake domain
        val headers =
            if (customHandshakeDomain.isNotNullAndBlank() && baseUrl == customHandshakeDomain) {
                defaultHeaders.plus(HEADER_CUSTOM_HANDSHAKE to customHandshakeDomain!!)
            } else {
                defaultHeaders
            }
        val request =
            createRequest(
                baseUrl = baseUrl,
                relativeUrl = "hello",
                body = null,
                includeTs = false,
                headers = headers,
            )

        logger.verbose(logTag, "Performing handshake with ${request.url}")

        return httpClient.execute(request)
    }

    fun defineVars(body: SendQueueRequestBody): Response =
        httpClient.execute(
            createRequest(
                baseUrl = getActualDomain(isViewedEvent = false) ?: defaultDomain,
                relativeUrl = "defineVars",
                body = body.toString(),
            ),
        )

    fun defineTemplates(body: DefineTemplatesRequestBody): Response =
        httpClient.execute(
            createRequest(
                baseUrl = getActualDomain(isViewedEvent = false) ?: defaultDomain,
                relativeUrl = "defineTemplates",
                body = body.toString(),
            ),
        )

    fun getActualDomain(isViewedEvent: Boolean): String? {
        if (region.isNotNullAndBlank()) {
            return buildString {
                append(region)
                append(
                    if (isViewedEvent) {
                        spikyRegionSuffix
                    } else {
                        ""
                    },
                )
                append(".")
                append(defaultDomain)
            }
        }

        val toCheckProxy =
            if (isViewedEvent) {
                spikyProxyDomain
            } else {
                proxyDomain
            }
        if (toCheckProxy.isNotNullAndBlank()) {
            return toCheckProxy
        }

        val toCheckCached =
            if (isViewedEvent) {
                cachedSpikyDomain
            } else {
                cachedDomain
            }
        return toCheckCached
    }

    fun getHandshakeDomain(isViewedEvent: Boolean): String {
        if (region.isNotNullAndBlank()) {
            return buildString {
                append(region)
                append(
                    if (isViewedEvent) {
                        spikyRegionSuffix
                    } else {
                        ""
                    },
                )
                append(".")
                append(defaultDomain)
            }
        }

        val toCheckProxy =
            if (isViewedEvent) {
                spikyProxyDomain
            } else {
                proxyDomain
            }
        if (toCheckProxy.isNotNullAndBlank()) {
            return toCheckProxy
        }

        if (customHandshakeDomain.isNotNullAndBlank()) {
            return customHandshakeDomain!!
        }

        val toCheckCached =
            if (isViewedEvent) {
                cachedSpikyDomain
            } else {
                cachedDomain
            }
        return if (toCheckCached.isNotNullAndBlank()) {
            toCheckCached
        } else {
            defaultDomain
        }
    }

    fun needsHandshake(isViewedEvent: Boolean): Boolean {

        if (region.isNotNullAndBlank()) {
            return false
        }

        val toCheckProxy =
            if (isViewedEvent) {
                spikyProxyDomain
            } else {
                proxyDomain
            }
        if (toCheckProxy.isNotNullAndBlank()) {
            return false
        }

        val toCheckCached =
            if (isViewedEvent) {
                cachedSpikyDomain
            } else {
                cachedDomain
            }
        return toCheckCached.isNullOrBlank()
    }

    private fun createRequest(
        baseUrl: String,
        relativeUrl: String,
        body: String?,
        includeTs: Boolean = true,
        headers: Map<String, String> = defaultHeaders,
    ) =
        Request(
            url =
                getUriForPath(
                    baseUrl = baseUrl,
                    relativeUrl = relativeUrl,
                    includeTs = includeTs,
                ),
            headers = headers,
            body = body,
        )

    private fun getUriForPath(
        baseUrl: String,
        relativeUrl: String,
        includeTs: Boolean,
    ): Uri {
        val builder = Uri.Builder().scheme("https").authority(baseUrl)
        relativeUrl.split("/").filter { it.isNotEmpty() }.forEach { builder.appendPath(it) }
        builder.appendDefaultQueryParams()
        if (includeTs) {
            builder.appendTsQueryParam()
        }
        return builder.build()
    }

    private fun Uri.Builder.appendDefaultQueryParams(): Uri.Builder {
        for (queryParam in defaultQueryParams) {
            appendQueryParameter(queryParam.key, queryParam.value)
        }
        return this
    }

    private fun Uri.Builder.appendTsQueryParam(): Uri.Builder {
        currentRequestTimestampSeconds = (System.currentTimeMillis() / 1000).toInt()
        return appendQueryParameter("ts", currentRequestTimestampSeconds.toString())
    }
}
