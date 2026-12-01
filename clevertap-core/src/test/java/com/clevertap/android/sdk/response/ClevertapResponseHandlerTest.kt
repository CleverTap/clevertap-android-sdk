package com.clevertap.android.sdk.response

import android.content.Context
import io.mockk.*
import org.json.JSONObject
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ClevertapResponseHandlerTest {

    private lateinit var mockContext: Context
    private lateinit var mockInAppResponse: InAppResponse
    private lateinit var mockInboxResponse: InboxResponse
    private lateinit var mockDisplayUnitResponse: DisplayUnitResponse
    private lateinit var mockFetchVariablesResponse: FetchVariablesResponse
    private lateinit var mockGenericResponse: CleverTapResponse

    private lateinit var responseHandler: ClevertapResponseHandler
    private lateinit var mockBodyJson: JSONObject
    private val bodyString = "{\"test\": \"data\"}"

    @Before
    fun setUp() {
        mockContext = mockk()
        mockInAppResponse = mockk(relaxed = true)
        mockInboxResponse = mockk(relaxed = true)
        mockDisplayUnitResponse = mockk(relaxed = true)
        mockFetchVariablesResponse = mockk(relaxed = true)
        mockGenericResponse = mockk(relaxed = true)
        mockBodyJson = mockk()

        // Declare each processor's user-switch policy (the handler now filters on this, not on type).
        every { mockInAppResponse.runsDuringUserSwitch() } returns true
        every { mockGenericResponse.runsDuringUserSwitch() } returns true
        every { mockInboxResponse.runsDuringUserSwitch() } returns false
        every { mockDisplayUnitResponse.runsDuringUserSwitch() } returns true // ingests ND meta on a switch
        every { mockFetchVariablesResponse.runsDuringUserSwitch() } returns false
    }

    @Test
    fun `handleResponse with isUserSwitching false processes all responses`() {
        // Given
        val responses =
            listOf(
                mockInAppResponse,
                mockInboxResponse,
                mockDisplayUnitResponse,
                mockFetchVariablesResponse,
                mockGenericResponse,
            )
        responseHandler = ClevertapResponseHandler(mockContext, responses)

        // When
        responseHandler.handleResponse(
            isFullResponse = true,
            bodyJson = mockBodyJson,
            bodyString = bodyString,
            isUserSwitching = false,
        )

        // Then
        val ctx = ResponseContext(isFullResponse = true, isUserSwitching = false, source = CTResponseSource.A1)
        responses.forEach { response ->
            verify { response.processResponse(mockBodyJson, bodyString, mockContext, ctx) }
        }
    }

    @Test
    fun `handleResponse with isUserSwitching true excludes InboxResponse and FetchVariablesResponse but runs DisplayUnitResponse`() {
        // Given
        val responses =
            listOf(
                mockInAppResponse,
                mockInboxResponse,
                mockDisplayUnitResponse,
                mockFetchVariablesResponse,
                mockGenericResponse,
            )
        responseHandler = ClevertapResponseHandler(mockContext, responses)

        // When
        responseHandler.handleResponse(
            isFullResponse = false,
            bodyJson = mockBodyJson,
            bodyString = bodyString,
            isUserSwitching = true,
        )

        // Then
        val ctx = ResponseContext(isFullResponse = false, isUserSwitching = true, source = CTResponseSource.A1)
        // Verify excluded responses are not processed
        verify(exactly = 0) { mockInboxResponse.processResponse(any(), any(), any(), any()) }
        // DisplayUnitResponse runs on a user switch too — it ingests per-account ND meta while skipping
        // per-user content internally (runsDuringUserSwitch = true).
        verify { mockDisplayUnitResponse.processResponse(mockBodyJson, bodyString, mockContext, ctx) }
        verify(exactly = 0) { mockFetchVariablesResponse.processResponse(any(), any(), any(), any()) }

        // Verify included responses are processed
        verify { mockInAppResponse.processResponse(mockBodyJson, bodyString, mockContext, ctx) }
        verify { mockGenericResponse.processResponse(mockBodyJson, bodyString, mockContext, ctx) }
    }

    @Test
    fun `handleResponse with isUserSwitching true and InAppResponse calls processResponse with isUserSwitching true`() {
        // Given
        val responses = listOf(mockInAppResponse)
        responseHandler = ClevertapResponseHandler(mockContext, responses)

        // When
        responseHandler.handleResponse(
            isFullResponse = true,
            bodyJson = mockBodyJson,
            bodyString = bodyString,
            isUserSwitching = true,
        )

        // Then
        verify {
            mockInAppResponse.processResponse(
                mockBodyJson,
                bodyString,
                mockContext,
                ResponseContext(isFullResponse = true, isUserSwitching = true, source = CTResponseSource.A1),
            )
        }
    }

    @Test
    fun `handleResponse with isUserSwitching true and non-InAppResponse calls processResponse without isUserSwitching true`() {
        // Given
        val responses = listOf(mockGenericResponse)
        responseHandler = ClevertapResponseHandler(mockContext, responses)

        // When
        responseHandler.handleResponse(
            isFullResponse = true,
            bodyJson = mockBodyJson,
            bodyString = bodyString,
            isUserSwitching = true,
        )

        // Then
        verify {
            mockGenericResponse.processResponse(
                mockBodyJson,
                bodyString,
                mockContext,
                ResponseContext(isFullResponse = true, isUserSwitching = true, source = CTResponseSource.A1),
            )
        }
    }

    @Test
    fun `handleResponse with mixed response types and isUserSwitching true processes correctly`() {
        // Given
        val mockOtherResponse1 = mockk<CleverTapResponse>(relaxed = true)
        val mockOtherResponse2 = mockk<CleverTapResponse>(relaxed = true)
        every { mockOtherResponse1.runsDuringUserSwitch() } returns true
        every { mockOtherResponse2.runsDuringUserSwitch() } returns true
        val responses =
            listOf(
                mockInAppResponse,
                mockInboxResponse, // Should be excluded
                mockOtherResponse1,
                mockDisplayUnitResponse, // Runs on user switch (4-arg), like InAppResponse
                mockOtherResponse2,
                mockFetchVariablesResponse, // Should be excluded
            )
        responseHandler = ClevertapResponseHandler(mockContext, responses)

        // When
        responseHandler.handleResponse(
            isFullResponse = false,
            bodyJson = mockBodyJson,
            bodyString = bodyString,
            isUserSwitching = true,
        )

        // Then
        val ctx = ResponseContext(isFullResponse = false, isUserSwitching = true, source = CTResponseSource.A1)
        // Verify excluded responses
        verify(exactly = 0) { mockInboxResponse.processResponse(any(), any(), any(), any()) }
        // DisplayUnitResponse runs on a user switch too — it ingests per-account ND meta while skipping
        // per-user content internally (runsDuringUserSwitch = true).
        verify { mockDisplayUnitResponse.processResponse(mockBodyJson, bodyString, mockContext, ctx) }
        verify(exactly = 0) { mockFetchVariablesResponse.processResponse(any(), any(), any(), any()) }

        // Verify included responses
        verify { mockInAppResponse.processResponse(mockBodyJson, bodyString, mockContext, ctx) }
        verify { mockOtherResponse1.processResponse(mockBodyJson, bodyString, mockContext, ctx) }
        verify { mockOtherResponse2.processResponse(mockBodyJson, bodyString, mockContext, ctx) }
    }

    @Test
    fun `handleResponse with isUserSwitching true skips Inbox and FetchVariables but still runs DisplayUnitResponse`() {
        // Given
        val responses =
            listOf(
                mockInboxResponse,
                mockDisplayUnitResponse,
                mockFetchVariablesResponse,
            )
        responseHandler = ClevertapResponseHandler(mockContext, responses)

        // When
        responseHandler.handleResponse(
            isFullResponse = true,
            bodyJson = mockBodyJson,
            bodyString = bodyString,
            isUserSwitching = true,
        )

        // Then
        val ctx = ResponseContext(isFullResponse = true, isUserSwitching = true, source = CTResponseSource.A1)
        verify(exactly = 0) { mockInboxResponse.processResponse(any(), any(), any(), any()) }
        // DisplayUnitResponse runs on a user switch too — it ingests per-account ND meta while skipping
        // per-user content internally (runsDuringUserSwitch = true).
        verify { mockDisplayUnitResponse.processResponse(mockBodyJson, bodyString, mockContext, ctx) }
        verify(exactly = 0) { mockFetchVariablesResponse.processResponse(any(), any(), any(), any()) }
    }
}
