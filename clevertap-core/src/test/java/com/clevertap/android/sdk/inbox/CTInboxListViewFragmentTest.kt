package com.clevertap.android.sdk.inbox

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.clevertap.android.sdk.CTInboxStyleConfig
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.FetchInboxCallback
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.customviews.InboxVideoStates
import com.clevertap.android.sdk.customviews.MediaPlayerRecyclerView
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.spyk
import io.mockk.unmockkObject
import io.mockk.verify
import io.mockk.verifyOrder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.json.JSONObject
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CTInboxListViewFragmentTest : BaseTestCase() {

    private lateinit var buttonJsonObjUrlType: JSONObject
    private lateinit var buttonJsonObjKVType: JSONObject
    private lateinit var jsonObj: JSONObject
    private lateinit var ctInboxListViewFragment: CTInboxListViewFragment
    private lateinit var ctInboxListViewFragmentSpy: CTInboxListViewFragment

    @Before
    @Throws(Exception::class)
    override fun setUp() {
        super.setUp()
        jsonObj =
            JSONObject(
                """
                |{"id":"1674122920_1674457409","msg":{"bg":"#ECEDF2","orientation":"l","content":[{"key":5385896764,
                |"message":{"replacements":"SampleMessage","text":"SampleMessage","color":"#434761"},
                |"title":{"replacements":"SampleTitle","text":"SampleTitle","color":"#434761"},"action":{"hasUrl":true,
                |"hasLinks":true,"url":{"android":{"text":"ctdemo:\/\/com.clevertap.demo\/WebViewActivity",
                |"replacements":"ctdemo:\/\/com.clevertap.demo\/WebViewActivity","og":""},
                |"ios":{"text":"","replacements":"","og":""}},"links":[{"type":"url","text":"ClickHere",
                |"color":"#000000","bg":"#ffffff","copyText":{"text":"","replacements":"","og":""},
                |"url":{"android":{"text":"ctdemo:\/\/com.clevertap.demo\/WebViewActivity",
                |"replacements":"ctdemo:\/\/com.clevertap.demo\/WebViewActivity","og":""},
                |"ios":{"text":"","replacements":"","og":""}},"kv":{}}]},"media":{},"icon":{}}],
                |"type":"simple","tags":[],"enableTags":false},"isRead":true,"date":1674457409,"wzrk_ttl":1675062209,
                |"tags":[""],"wzrk_id":"1674122920_20230123","wzrkParams":{"wzrk_ttl":1675062209,
                |"wzrk_id":"1674122920_20230123","wzrk_pivot":"wzrk_default"}}
                """
                    .trimMargin(),
            )
        buttonJsonObjUrlType =
            JSONObject(
                """
                |{"type":"url","text":"ClickHere","color":"#000000","bg":"#ffffff","copyText":{"text":"",
                |"replacements":"","og":""},"url":{"android":{"text":"ctdemo:\/\/com.clevertap.demo\/WebViewActivity",
                |"replacements":"ctdemo:\/\/com.clevertap.demo\/WebViewActivity","og":""},
                |"ios":{"text":"","replacements":"","og":""}},"kv":{}}
                """
                    .trimMargin(),
            )
        buttonJsonObjKVType =
            JSONObject(
                "{\"type\":\"kv\",\"text\":\"Link\",\"color\":\"#007bff\",\"bg\":\"#ffffff\",\"copyText\":{\"text\":\"\",\"replacements\":\"\",\"og\":\"\"},\"url\":{\"android\":{\"text\":\"\",\"replacements\":\"\",\"og\":\"\"},\"ios\":{\"text\":\"\",\"replacements\":\"\",\"og\":\"\"}},\"kv\":{\"Test\":\"TestValue\"}}"
                    .trimMargin(),
            )
        ctInboxListViewFragment = CTInboxListViewFragment()
        ctInboxListViewFragmentSpy = spyk(ctInboxListViewFragment)
    }

    @Test
    fun test_handleClick_when_buttonText_is_empty_fires_url_through_intent() {

        val itemPosition = 0
        val viewPagerPosition = 0
        val buttonTxt = ""
        val buttonIndex = Constants.APP_INBOX_CTA1_INDEX

        val keyValuePayload = HashMap<String, String>()
        ctInboxListViewFragmentSpy.inboxMessages.add(CTInboxMessage(jsonObj))

        // Act
        ctInboxListViewFragmentSpy.handleClick(
            itemPosition,
            viewPagerPosition,
            buttonTxt,
            buttonJsonObjUrlType,
            keyValuePayload,
            buttonIndex,
        )

        // Assert
        verify(atLeast = 1) {
            ctInboxListViewFragmentSpy.fireUrlThroughIntent("ctdemo://com.clevertap.demo/WebViewActivity")
        }
    }

    @Test
    fun test_handleClick_when_buttonText_is_null_fires_url_through_intent() {

        val itemPosition = 0
        val viewPagerPosition = 0
        val buttonTxt = null
        val buttonIndex = Constants.APP_INBOX_CTA1_INDEX

        val keyValuePayload = HashMap<String, String>()
        ctInboxListViewFragmentSpy.inboxMessages.add(CTInboxMessage(jsonObj))

        // Act
        ctInboxListViewFragmentSpy.handleClick(
            itemPosition,
            viewPagerPosition,
            buttonTxt,
            buttonJsonObjUrlType,
            keyValuePayload,
            buttonIndex,
        )

        // Assert
        verify(atLeast = 1) {
            ctInboxListViewFragmentSpy.fireUrlThroughIntent("ctdemo://com.clevertap.demo/WebViewActivity")
        }
    }

    @Test
    fun test_handleClick_when_buttonText_is_present_fires_url_through_intent() {

        val itemPosition = 0
        val viewPagerPosition = 0
        val buttonTxt = "ClickHere"
        val buttonIndex = Constants.APP_INBOX_CTA1_INDEX

        val keyValuePayload = HashMap<String, String>()
        ctInboxListViewFragmentSpy.inboxMessages.add(CTInboxMessage(jsonObj))

        // Act
        ctInboxListViewFragmentSpy.handleClick(
            itemPosition,
            viewPagerPosition,
            buttonTxt,
            buttonJsonObjUrlType,
            keyValuePayload,
            buttonIndex,
        )

        // Assert
        verify(atLeast = 1) {
            ctInboxListViewFragmentSpy.fireUrlThroughIntent("ctdemo://com.clevertap.demo/WebViewActivity")
        }
    }

    @Test
    fun test_handleClick_when_buttonJsonObj_is_null_fires_url_through_intent() {

        val itemPosition = 0
        val viewPagerPosition = 0
        val buttonTxt = "ClickHere"
        val buttonIndex = Constants.APP_INBOX_CTA1_INDEX

        val buttonJsonObj = null

        val keyValuePayload = HashMap<String, String>()
        ctInboxListViewFragmentSpy.inboxMessages.add(CTInboxMessage(jsonObj))

        // Act
        ctInboxListViewFragmentSpy.handleClick(
            itemPosition,
            viewPagerPosition,
            buttonTxt,
            buttonJsonObj,
            keyValuePayload,
            buttonIndex,
        )

        // Assert
        verify(atLeast = 1) {
            ctInboxListViewFragmentSpy.fireUrlThroughIntent("ctdemo://com.clevertap.demo/WebViewActivity")
        }
    }

    @Test
    fun test_handleClick_when_buttonJsonObj_is_present_fires_url_through_intent() {

        val itemPosition = 0
        val viewPagerPosition = 0
        val buttonTxt = "ClickHere"
        val buttonIndex = Constants.APP_INBOX_CTA1_INDEX

        val keyValuePayload = HashMap<String, String>()
        ctInboxListViewFragmentSpy.inboxMessages.add(CTInboxMessage(jsonObj))

        // Act
        ctInboxListViewFragmentSpy.handleClick(
            itemPosition,
            viewPagerPosition,
            buttonTxt,
            buttonJsonObjUrlType,
            keyValuePayload,
            buttonIndex,
        )

        // Assert
        verify(atLeast = 1) {
            ctInboxListViewFragmentSpy.fireUrlThroughIntent("ctdemo://com.clevertap.demo/WebViewActivity")
        }
    }

    @Test
    fun test_handleClick_when_keyValuePayload_is_empty_fires_url_through_intent() {

        val itemPosition = 0
        val viewPagerPosition = 0
        val buttonTxt = "ClickHere"
        val buttonIndex = Constants.APP_INBOX_CTA1_INDEX

        val keyValuePayload = HashMap<String, String>()
        ctInboxListViewFragmentSpy.inboxMessages.add(CTInboxMessage(jsonObj))

        // Act
        ctInboxListViewFragmentSpy.handleClick(
            itemPosition,
            viewPagerPosition,
            buttonTxt,
            buttonJsonObjUrlType,
            keyValuePayload,
            buttonIndex,
        )

        // Assert
        verify(atLeast = 1) {
            ctInboxListViewFragmentSpy.fireUrlThroughIntent("ctdemo://com.clevertap.demo/WebViewActivity")
        }
    }

    @Test
    fun test_handleClick_when_keyValuePayload_is_null_fires_url_through_intent() {

        val itemPosition = 0
        val viewPagerPosition = 0
        val buttonTxt = "ClickHere"
        val buttonIndex = Constants.APP_INBOX_CTA1_INDEX

        val keyValuePayload = null
        ctInboxListViewFragmentSpy.inboxMessages.add(CTInboxMessage(jsonObj))

        // Act
        ctInboxListViewFragmentSpy.handleClick(
            itemPosition,
            viewPagerPosition,
            buttonTxt,
            buttonJsonObjUrlType,
            keyValuePayload,
            buttonIndex,
        )

        // Assert
        verify(atLeast = 1) {
            ctInboxListViewFragmentSpy.fireUrlThroughIntent("ctdemo://com.clevertap.demo/WebViewActivity")
        }
    }

    @Test
    fun test_didClick_with_out_of_range_position_is_a_silent_noop() {
        val listener = mockk<CTInboxListViewFragment.InboxListener>(relaxed = true)
        ctInboxListViewFragmentSpy.listener = listener
        ctInboxListViewFragmentSpy.inboxMessages.add(CTInboxMessage(jsonObj))

        // Positions that a stale click could deliver after a list refresh
        ctInboxListViewFragmentSpy.didClick(null, 5, 0, null, Constants.APP_INBOX_ITEM_INDEX)
        ctInboxListViewFragmentSpy.didClick(null, -1, 0, null, Constants.APP_INBOX_ITEM_INDEX)

        verify(exactly = 0) { listener.messageDidClick(any(), any(), any(), any(), any()) }
    }

    @Test
    fun test_didClick_with_empty_list_does_not_throw() {
        val listener = mockk<CTInboxListViewFragment.InboxListener>(relaxed = true)
        ctInboxListViewFragmentSpy.listener = listener

        ctInboxListViewFragmentSpy.didClick(null, 0, 0, null, Constants.APP_INBOX_ITEM_INDEX)

        verify(exactly = 0) { listener.messageDidClick(any(), any(), any(), any(), any()) }
    }

    @Test
    fun test_didShow_forwards_the_exact_message_to_the_listener() {
        val listener = mockk<CTInboxListViewFragment.InboxListener>(relaxed = true)
        ctInboxListViewFragmentSpy.listener = listener
        val message = CTInboxMessage(jsonObj)

        ctInboxListViewFragmentSpy.didShow(null, message)

        verify(exactly = 1) { listener.messageDidShow(message, null) }
    }

    // ---------------------------------------------------------------------
    // refreshList() and helpers
    // ---------------------------------------------------------------------

    private fun message(id: String, text: String = "SampleMessage", read: Boolean = false): CTInboxMessage {
        val json = JSONObject(jsonObj.toString())
        json.put("id", id).put("isRead", read)
        json.getJSONObject("msg").getJSONArray("content").getJSONObject(0).getJSONObject("message").put("text", text)
        return CTInboxMessage(json)
    }

    /**
     * Fragment spy whose view hierarchy exists (non-video path) and whose data query is stubbed, mirroring an attached
     * fragment without a FragmentManager.
     */
    private fun viewReadyFragment(initial: List<CTInboxMessage> = emptyList()): CTInboxListViewFragment {
        val fragment = spyk(CTInboxListViewFragment())
        val fragmentActivity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        every { fragment.activity } returns fragmentActivity
        fragment.styleConfig = CTInboxStyleConfig()
        fragment.haveVideoPlayerSupport = false
        fragment.linearLayout =
            LinearLayout(fragmentActivity).apply {
                addView(
                    RecyclerView(fragmentActivity).apply {
                        id = R.id.list_view_recycler_view
                        visibility = View.GONE
                    },
                )
            }
        fragment.noMessageView = TextView(fragmentActivity)
        every { fragment.view } returns fragment.linearLayout
        fragment.inboxMessages.addAll(initial)
        return fragment
    }

    @Test
    fun test_mergeReadStateForward_upgrades_unread_to_read_but_never_downgrades() {
        val oldRead = message("A", read = true)
        val freshUnreadA = message("A", read = false)
        val freshReadB = message("B", read = true)

        val upgraded = CTInboxListViewFragment.mergeReadStateForward(listOf(oldRead), listOf(freshUnreadA, freshReadB))

        assertEquals(1, upgraded)
        assertTrue(freshUnreadA.isRead)
        assertTrue(freshReadB.isRead)
    }

    @Test
    fun test_isContentIdentical_matrix() {
        val a = message("A")
        assertTrue(CTInboxListViewFragment.isContentIdentical(listOf(a), listOf(message("A"))))
        assertFalse(CTInboxListViewFragment.isContentIdentical(listOf(a), listOf(message("B"))))
        assertFalse(CTInboxListViewFragment.isContentIdentical(listOf(a), listOf(message("A", read = true))))
        assertFalse(CTInboxListViewFragment.isContentIdentical(listOf(a), listOf(message("A", text = "Edited"))))
        assertFalse(CTInboxListViewFragment.isContentIdentical(listOf(a), listOf(a, message("B"))))
    }

    @Test
    fun test_refreshList_builds_list_lazily_and_never_reassigns_the_shared_list() {
        val fragment = viewReadyFragment()
        val originalListInstance = fragment.inboxMessages
        every { fragment.fetchFreshMessages() } returns arrayListOf(message("A"), message("B"))

        fragment.refreshList()

        assertSame(originalListInstance, fragment.inboxMessages)
        assertEquals(2, fragment.inboxMessages.size)
        val recycler = fragment.linearLayout!!.findViewById<RecyclerView>(R.id.list_view_recycler_view)
        assertEquals(View.VISIBLE, recycler.visibility)
        assertEquals(2, recycler.adapter?.itemCount)
        assertEquals(View.GONE, fragment.noMessageView!!.visibility)
    }

    @Test
    fun test_refreshList_with_identical_content_touches_nothing() {
        val fragment = viewReadyFragment()
        every { fragment.fetchFreshMessages() } returns arrayListOf(message("A"))
        fragment.refreshList()
        val boundMessage = fragment.inboxMessages[0]

        // Identical copy (fresh object, same id/read/content) => no-op, original object kept
        every { fragment.fetchFreshMessages() } returns arrayListOf(message("A"))
        fragment.refreshList()

        assertSame(boundMessage, fragment.inboxMessages[0])
    }

    @Test
    fun test_refreshList_treats_read_state_only_difference_as_noop() {
        val fragment = viewReadyFragment()
        every { fragment.fetchFreshMessages() } returns arrayListOf(message("A"))
        fragment.refreshList()
        val boundMessage = fragment.inboxMessages[0]
        boundMessage.setRead(true) // what the view holder does after 2s on screen

        // Store still says unread (async write hasn't landed) — must not repaint or downgrade
        every { fragment.fetchFreshMessages() } returns arrayListOf(message("A", read = false))
        fragment.refreshList()

        assertSame(boundMessage, fragment.inboxMessages[0])
        assertTrue(fragment.inboxMessages[0].isRead)
    }

    @Test
    fun test_refreshList_from_non_empty_to_empty_shows_no_message_view() {
        val fragment = viewReadyFragment()
        every { fragment.fetchFreshMessages() } returns arrayListOf(message("A"))
        fragment.refreshList()

        every { fragment.fetchFreshMessages() } returns arrayListOf()
        fragment.refreshList()

        assertTrue(fragment.inboxMessages.isEmpty())
        val recycler = fragment.linearLayout!!.findViewById<RecyclerView>(R.id.list_view_recycler_view)
        assertEquals(View.GONE, recycler.visibility)
        assertEquals(0, recycler.adapter?.itemCount)
        assertEquals(View.VISIBLE, fragment.noMessageView!!.visibility)
    }

    @Test
    fun test_refreshList_without_view_refreshes_data_only() {
        val fragment = spyk(CTInboxListViewFragment())
        every { fragment.activity } returns mockk<FragmentActivity>(relaxed = true)
        val originalListInstance = fragment.inboxMessages
        every { fragment.fetchFreshMessages() } returns arrayListOf(message("A"))

        fragment.refreshList() // getView() == null -> data-only branch

        assertSame(originalListInstance, fragment.inboxMessages)
        assertEquals(1, fragment.inboxMessages.size)
    }

    @Test
    fun test_swipe_refresh_success_triggers_refreshList_and_stops_spinner() {
        mockkObject(CleverTapAPI.Companion)
        try {
            val api = mockk<CleverTapAPI>(relaxed = true)
            every { CleverTapAPI.instanceWithConfig(any(), any()) } returns api
            every { api.isInboxFetchDisabledForSession() } returns false
            val callbackSlot = slot<FetchInboxCallback>()
            justRun { api.fetchInbox(capture(callbackSlot)) }

            val fragment = viewReadyFragment()
            // CTInboxListViewFragment only asks CleverTapAPI for an instance when it has a config
            fragment.config = mockk(relaxed = true)
            every { fragment.requireContext() } returns appCtx
            every { fragment.isAdded } returns true
            justRun { fragment.refreshList() }

            val swipeRefreshLayout = SwipeRefreshLayout(appCtx)
            fragment.wireSwipeToRefresh(swipeRefreshLayout)
            swipeRefreshLayout.isRefreshing = true
            onRefreshListenerOf(swipeRefreshLayout).onRefresh()

            callbackSlot.captured.onInboxFetched(true)

            assertFalse(swipeRefreshLayout.isRefreshing)
            verify(exactly = 1) { fragment.refreshList() }
        } finally {
            unmockkObject(CleverTapAPI.Companion)
        }
    }

    @Test
    fun test_swipe_refresh_failure_stops_spinner_without_refreshing() {
        mockkObject(CleverTapAPI.Companion)
        try {
            val api = mockk<CleverTapAPI>(relaxed = true)
            every { CleverTapAPI.instanceWithConfig(any(), any()) } returns api
            every { api.isInboxFetchDisabledForSession() } returns false
            val callbackSlot = slot<FetchInboxCallback>()
            justRun { api.fetchInbox(capture(callbackSlot)) }

            val fragment = viewReadyFragment()
            // CTInboxListViewFragment only asks CleverTapAPI for an instance when it has a config
            fragment.config = mockk(relaxed = true)
            every { fragment.requireContext() } returns appCtx
            every { fragment.isAdded } returns true
            justRun { fragment.refreshList() }

            val swipeRefreshLayout = SwipeRefreshLayout(appCtx)
            fragment.wireSwipeToRefresh(swipeRefreshLayout)
            swipeRefreshLayout.isRefreshing = true
            onRefreshListenerOf(swipeRefreshLayout).onRefresh()

            callbackSlot.captured.onInboxFetched(false)

            assertFalse(swipeRefreshLayout.isRefreshing)
            assertTrue(swipeRefreshLayout.isEnabled)
            verify(exactly = 0) { fragment.refreshList() }
        } finally {
            unmockkObject(CleverTapAPI.Companion)
        }
    }

    private fun onRefreshListenerOf(layout: SwipeRefreshLayout): SwipeRefreshLayout.OnRefreshListener {
        val field = SwipeRefreshLayout::class.java.getDeclaredField("mListener")
        field.isAccessible = true
        return field.get(layout) as SwipeRefreshLayout.OnRefreshListener
    }

    @Test
    fun test_handleClick_when_keyValuePayload_is_present_do_nothing() {

        val itemPosition = 0
        val viewPagerPosition = 0
        val buttonTxt = "ClickHere"
        val buttonIndex = Constants.APP_INBOX_CTA1_INDEX

        val keyValuePayload = HashMap<String, String>()
        keyValuePayload["id"] = "123456"
        ctInboxListViewFragmentSpy.inboxMessages.add(CTInboxMessage(jsonObj))

        // Act
        ctInboxListViewFragmentSpy.handleClick(
            itemPosition,
            viewPagerPosition,
            buttonTxt,
            buttonJsonObjKVType,
            keyValuePayload,
            buttonIndex,
        )

        // Assert
        verify(exactly = 0) {
            ctInboxListViewFragmentSpy.fireUrlThroughIntent("ctdemo://com.clevertap.demo/WebViewActivity")
        }
    }

    @Test
    fun test_onPageSettled_starts_playback_on_the_media_recycler() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media

        fragment.onPageSettled()

        // playVideo(), not onRestartPlayer(): the player is already initialised by this point.
        verify(exactly = 1) { media.playVideo() }
        verify(exactly = 0) { media.onRestartPlayer() }
    }

    private fun inboxActivity(): CTInboxActivity = Robolectric.buildActivity(CTInboxActivity::class.java).setup().get()

    private fun states(url: String, positionMs: Long) = InboxVideoStates.VideoState(url, positionMs, 1f)

    @Test
    fun test_videoStates_outside_the_inbox_screen_are_kept_by_the_fragment_for_all_its_views() {
        val fragment = viewReadyFragment()

        val first = fragment.videoStates()
        val second = fragment.videoStates() // what a rebuilt view asks for

        assertSame(first, second)
    }

    @Test
    fun test_videoStates_inside_the_inbox_screen_are_the_ones_of_the_activity() {
        val fragment = viewReadyFragment()
        val activity = inboxActivity()
        every { fragment.activity } returns activity

        assertSame(activity.videoStates, fragment.videoStates())
    }

    @Test
    fun test_videoStates_the_tabs_of_one_inbox_screen_share_the_same_states() {
        val activity = inboxActivity()
        val first = viewReadyFragment().also { every { it.activity } returns activity }
        val second = viewReadyFragment().also { every { it.activity } returns activity }

        assertSame(first.videoStates(), second.videoStates())
    }

    @Test
    fun test_videoStates_two_inbox_screens_do_not_share_states() {
        val first = viewReadyFragment().also { every { it.activity } returns inboxActivity() }
        val second = viewReadyFragment().also { every { it.activity } returns inboxActivity() }

        assertTrue(first.videoStates() !== second.videoStates())
    }

    @Test
    fun test_onSaveInstanceState_puts_the_playing_video_into_the_shared_states() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media
        every { fragment.activity } returns inboxActivity()
        fragment.videoStates()

        fragment.onSaveInstanceState(Bundle())

        verify(exactly = 1) { media.rememberPlayingVideo() }
    }

    @Test
    fun test_onSaveInstanceState_inside_the_inbox_screen_leaves_the_states_to_the_activity() {
        val fragment = viewReadyFragment()
        every { fragment.activity } returns inboxActivity()
        fragment.mediaRecyclerView = mockk(relaxed = true)
        fragment.videoStates().remember("m1", states("url1", 5_000L))
        val outState = Bundle()

        fragment.onSaveInstanceState(outState)

        assertEquals(null, outState.getBundle("videoStates"))
    }

    @Test
    fun test_onSaveInstanceState_outside_the_inbox_screen_keeps_the_states_of_the_fragment() {
        val fragment = viewReadyFragment()
        fragment.mediaRecyclerView = mockk(relaxed = true)
        fragment.videoStates().remember("m1", states("url1", 5_000L))
        val outState = Bundle()

        fragment.onSaveInstanceState(outState)

        assertEquals(5_000L, outState.getBundle("videoStates")!!.getBundle("m1")!!.getLong("positionMs"))
    }

    @Test
    fun test_onViewStateRestored_outside_the_inbox_screen_gives_the_states_back_to_the_fragment() {
        val fragment = viewReadyFragment()
        val earlier = InboxVideoStates().apply { remember("m1", states("url1", 5_000L)) }
        val saved = Bundle().apply { putBundle("videoStates", earlier.save()) }

        fragment.onViewStateRestored(saved)

        assertEquals(5_000L, fragment.videoStates().stateOf("m1", "url1")!!.positionMs)
    }

    @Test
    fun test_onViewStateRestored_outside_the_inbox_screen_works_before_the_list_is_built() {
        val fragment = viewReadyFragment()
        fragment.mediaRecyclerView = null
        val earlier = InboxVideoStates().apply { remember("m1", states("url1", 7_000L)) }
        val saved = Bundle().apply { putBundle("videoStates", earlier.save()) }

        fragment.onViewStateRestored(saved)

        assertEquals(7_000L, fragment.videoStates().stateOf("m1", "url1")!!.positionMs)
    }

    @Test
    fun test_onViewStateRestored_inside_the_inbox_screen_leaves_the_states_to_the_activity() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media
        val activity = inboxActivity()
        every { fragment.activity } returns activity
        val earlier = InboxVideoStates().apply { remember("m1", states("url1", 5_000L)) }
        val saved = Bundle().apply { putBundle("videoStates", earlier.save()) }

        fragment.onViewStateRestored(saved)

        assertEquals(null, activity.videoStates.stateOf("m1", "url1"))
    }

    @Test
    fun test_onPause_keeps_the_player_of_the_media_recycler() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media

        fragment.onPause()

        verify(exactly = 0) { media.releasePlayer() }
    }

    @Test
    fun test_onPause_without_a_media_recycler_does_nothing() {
        val fragment = viewReadyFragment()
        fragment.mediaRecyclerView = null

        fragment.onPause()

        assertNull(fragment.mediaRecyclerView)
    }

    @Test
    fun test_onResume_after_onPause_restarts_the_player_without_releasing_it() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media

        fragment.onPause()
        fragment.onResume()

        verify(exactly = 0) { media.releasePlayer() }
        verify(exactly = 1) { media.onRestartPlayer() }
    }

    @Test
    fun test_onPageHidden_releases_the_player_of_the_media_recycler() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media

        fragment.onPageHidden()

        verify(exactly = 1) { media.releasePlayer() }
    }

    @Test
    fun test_onPageHidden_without_a_media_recycler_does_nothing() {
        val fragment = viewReadyFragment()
        fragment.mediaRecyclerView = null

        fragment.onPageHidden()

        assertNull(fragment.mediaRecyclerView)
    }

    @Test
    fun test_onPageHidden_then_onResume_brings_the_player_back() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media

        fragment.onPageHidden() // another tab came to rest
        fragment.onResume() // the user comes back to this tab

        // Hidden first, then brought back: the other way round would leave the tab without a player
        verifyOrder {
            media.releasePlayer()
            media.onRestartPlayer()
        }
        verify(exactly = 1) { media.releasePlayer() }
        verify(exactly = 1) { media.onRestartPlayer() }
    }

    @Test
    fun test_onPlayButtonClicked_plays_the_row_in_the_media_recycler() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media
        val row = mockk<CTInboxBaseMessageViewHolder>(relaxed = true)

        fragment.onPlayButtonClicked(row)

        verify(exactly = 1) { media.playRow(row) }
    }

    @Test
    fun test_isVideoPlayingIn_asks_the_media_recycler() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        val row = mockk<CTInboxBaseMessageViewHolder>(relaxed = true)
        every { media.isPlaying(row) } returns true
        fragment.mediaRecyclerView = media

        assertTrue(fragment.isVideoPlayingIn(row))
    }

    @Test
    fun test_isVideoStartPending_asks_the_media_recycler() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        every { media.isStartPending } returns true
        fragment.mediaRecyclerView = media

        assertTrue(fragment.isVideoStartPending())

        every { media.isStartPending } returns false
        assertFalse(fragment.isVideoStartPending())
    }

    @Test
    fun test_isVideoStartPending_is_false_without_a_media_recycler() {
        val fragment = viewReadyFragment()
        fragment.mediaRecyclerView = null

        assertFalse(fragment.isVideoStartPending())
    }

    @Test
    fun test_isVideoPlayingIn_is_false_without_a_media_recycler() {
        val fragment = viewReadyFragment()
        fragment.mediaRecyclerView = null

        assertFalse(fragment.isVideoPlayingIn(mockk(relaxed = true)))
    }

    @Test
    fun test_onPlayButtonClicked_without_a_media_recycler_does_nothing() {
        val fragment = viewReadyFragment()
        fragment.mediaRecyclerView = null

        fragment.onPlayButtonClicked(mockk(relaxed = true))

        assertNull(fragment.mediaRecyclerView)
    }

    @Test
    fun test_onStop_releases_the_player_of_the_media_recycler() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media

        fragment.onStop()

        verify(exactly = 1) { media.releasePlayer() }
    }

    @Test
    fun test_onDestroy_releases_the_player_of_the_media_recycler() {
        val fragment = viewReadyFragment()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media

        fragment.onDestroy()

        verify(exactly = 1) { media.releasePlayer() }
    }

    @Test
    fun test_refreshList_with_changed_content_detaches_the_video_first_and_plays_again_after() {
        val fragment = viewReadyFragment()
        every { fragment.fetchFreshMessages() } returns arrayListOf(message("A"))
        fragment.refreshList()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media

        every { fragment.fetchFreshMessages() } returns arrayListOf(message("A"), message("B"))
        fragment.refreshList()

        verify(exactly = 1) { media.prepareForListRebind() }
        verify(exactly = 1) { media.post(any<Runnable>()) } // playVideo() once the rows are laid out again
    }

    @Test
    fun test_refreshList_with_identical_content_leaves_the_video_alone() {
        val fragment = viewReadyFragment()
        every { fragment.fetchFreshMessages() } returns arrayListOf(message("A"))
        fragment.refreshList()
        val media = mockk<MediaPlayerRecyclerView>(relaxed = true)
        fragment.mediaRecyclerView = media

        every { fragment.fetchFreshMessages() } returns arrayListOf(message("A"))
        fragment.refreshList()

        verify(exactly = 0) { media.prepareForListRebind() }
        verify(exactly = 0) { media.post(any<Runnable>()) }
    }

    @Test
    fun test_onPageSettled_is_a_no_op_without_video_support() {
        // haveVideoPlayerSupport = false leaves mediaRecyclerView null.
        val fragment = viewReadyFragment()
        assertNull(fragment.mediaRecyclerView, "precondition: this tab has no media recycler")

        fragment.onPageSettled()

        assertNull(fragment.mediaRecyclerView)
    }
}
