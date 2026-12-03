package com.clevertap.android.sdk.customviews

import android.content.Context
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import android.widget.AbsListView
import androidx.annotation.RestrictTo
import androidx.annotation.VisibleForTesting
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.util.UnstableApi
import androidx.recyclerview.widget.RecyclerView
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.inbox.CTInboxBaseMessageViewHolder
import com.clevertap.android.sdk.video.InboxVideoPlayerHandle
import com.clevertap.android.sdk.video.inbox.Media3Handle

/** Inbox list that plays the most visible video row with one shared player. */
@UnstableApi
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class MediaPlayerRecyclerView : RecyclerView {

    /** The message and media the player was started for. The row may show another one later. */
    private class PlayingVideo(val messageId: String?, val mediaUrl: String?)

    private val handle: InboxVideoPlayerHandle
    private val rect = Rect()
    private val states: InboxVideoStates
    private val onScrollListener: OnScrollListener =
        object : OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                super.onScrollStateChanged(recyclerView, newState)
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    // The user took over the scroll, so the waiting start of the chosen row must not run mid-gesture
                    removeCallbacks(playChosenRow)
                } else if (newState == AbsListView.OnScrollListener.SCROLL_STATE_IDLE) {
                    dropPickedVideoIfAway()
                    playVideo()
                    removeCallbacks(playChosenRow)
                }
            }
        }
    private val onChildAttachStateChangeListener: OnChildAttachStateChangeListener =
        object : OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) {
                /* No-op: only a detached row affects playback. */
            }

            override fun onChildViewDetachedFromWindow(view: View) {
                if (playingHolder?.itemView == view) {
                    // The row can return from the view cache without a rebind, so clear its container
                    stopVideo()
                }
            }
        }

    private var playingHolder: CTInboxBaseMessageViewHolder? = null
    private var playingVideo: PlayingVideo? = null

    /** True from [releasePlayer] until [onRestartPlayer] or until the list is attached to a window again. */
    private var released = false

    /** {@inheritDoc} */
    constructor(context: Context) : super(context) {
        states = InboxVideoStates()
        handle = createHandle()
        registerListeners()
    }

    /** {@inheritDoc} */
    constructor(
        context: Context,
        attrs: AttributeSet,
    ) : super(context, attrs) {
        states = InboxVideoStates()
        handle = createHandle()
        registerListeners()
    }

    /** {@inheritDoc} */
    constructor(
        context: Context,
        attrs: AttributeSet,
        defStyleAttr: Int,
    ) : super(context, attrs, defStyleAttr) {
        states = InboxVideoStates()
        handle = createHandle()
        registerListeners()
    }

    /** Lets tests supply the player handle; neither video library is on the unit test classpath. */
    @VisibleForTesting
    internal constructor(
        context: Context,
        handle: InboxVideoPlayerHandle,
        states: InboxVideoStates = InboxVideoStates(),
    ) : super(context) {
        this.handle = handle
        this.states = states
        registerListeners()
    }

    /** The lists of one inbox screen share [states], so a video keeps its place across its tabs. */
    internal constructor(
        context: Context,
        states: InboxVideoStates,
    ) : super(context) {
        this.states = states
        handle = createHandle()
        registerListeners()
    }

    /** The chosen video lives in the states, so the lists of all tabs and a rebuilt screen see the same choice. */
    private var pickedVideo: InboxVideoStates.PickedVideo?
        get() = states.picked
        set(value) {
            states.picked = value
        }

    /**
     * The choice that this list has shown a row for. A choice that is not in this list, as one made in another tab, is
     * not dropped here.
     */
    private var pickedSeenHere: InboxVideoStates.PickedVideo? = null

    /**
     * Plays the row whose play button the user pressed. When its media is cut off, the list first scrolls just enough
     * to show all of it, and the video starts when the scroll stops. The choice stays while the middle of the row's
     * media is on screen, also across [releasePlayer] and [onRestartPlayer], and is dropped when the list stops
     * scrolling with the row away.
     */
    fun playRow(holder: CTInboxBaseMessageViewHolder) {
        val playable =
            holder.needsMediaPlayer() && holder.shouldAutoPlay() && holder.bindingAdapterPosition != NO_POSITION
        if (released || !playable) {
            return
        }
        val messageId = holder.messageId ?: return
        val scrollNeeded = scrollNeededToShow(holder)
        pickedVideo = InboxVideoStates.PickedVideo(messageId, holder.mediaUrl).also { pickedSeenHere = it }
        removeCallbacks(playChosenRow)
        if (scrollNeeded != 0 && canScrollVertically(Integer.signum(scrollNeeded))) {
            // The video starts when the scroll stops; the timeout covers a scroll that never happens
            scrollBy.invoke(scrollNeeded)
            postDelayed(playChosenRow, SCROLL_TIMEOUT_MS)
            return
        }
        playChosenRow.run()
    }

    /** Starts the chosen row now, unless it plays already or the list was released. */
    private val playChosenRow = Runnable {
        val picked = pickedVideo
        if (released || picked == null || playingVideo?.messageId == picked.messageId) {
            return@Runnable
        }
        playVideo(justPicked = true)
    }

    /**
     * How the list scrolls to show a chosen row; tests replace it, because a list that is not on screen does not
     * animate.
     */
    @VisibleForTesting internal var scrollBy: (Int) -> Unit = { distance -> smoothScrollBy(0, distance) }

    /** How far to scroll to bring the media of [holder] fully into view; 0 when it is all in view. */
    private fun scrollNeededToShow(holder: CTInboxBaseMessageViewHolder): Int {
        val media = holder.mediaView ?: return 0
        if (holder.itemView.parent !== this || media.height == 0) {
            return 0
        }
        val bounds = Rect()
        media.getDrawingRect(bounds)
        offsetDescendantRectToMyCoords(media, bounds)
        return scrollNeededToShow(
            mediaTop = bounds.top,
            mediaBottom = bounds.bottom,
            areaTop = paddingTop,
            areaBottom = height - paddingBottom,
        )
    }

    fun onRestartPlayer() {
        released = false
        playVideo()
    }

    /** Plays the chosen row if the middle of its media is on screen, else the most visible video row. */
    fun playVideo() = playVideo(justPicked = false)

    /**
     * [justPicked] is true when the user has just pressed the play button of the chosen row: it then plays even if the
     * middle of its media is not on screen yet.
     */
    private fun playVideo(justPicked: Boolean) {
        val target = findTargetHolder(justPicked)

        // Case 1 : No viewholder has video item in it
        if (target == null) {
            stopVideo()
            return
        }
        val wasStartPending = isStartPending
        isStartPending = false
        playInRow(target)
        if (wasStartPending) {
            showPlayButtons()
        }
    }

    /** Tells the rows on screen to show their play button, now that the list knows which row plays. */
    private fun showPlayButtons() {
        for (i in 0 until childCount) {
            val holder = getChildViewHolder(getChildAt(i)) as? CTInboxBaseMessageViewHolder ?: continue
            holder.setPlayButtonVisible(!isPlaying(holder))
        }
    }

    private fun playInRow(target: Target) {
        val targetHolder = target.holder

        val messageId = targetHolder.messageId
        val mediaUrl = targetHolder.mediaUrl

        // Case 2 : Found viewholder is same with surface and player attached
        val alreadyPlaying =
            updatePlayWhenReadyIfAlreadyPlaying(
                targetHolder = targetHolder,
                messageId = messageId,
                mediaUrl = mediaUrl,
                isChosen = target.isChosen,
            )
        if (alreadyPlaying) {
            return
        }

        // Case 3: Video has to be played in a different view holder, so move the player there
        stopVideo()
        if (released) {
            // A late playVideo() after onStop must not start a player
            return
        }
        attachPlayerTo(targetHolder = targetHolder, messageId = messageId, mediaUrl = mediaUrl)
    }

    /**
     * If [targetHolder] already shows the playing video, plays or pauses it by how much of the row is visible and
     * returns true; otherwise does nothing and returns false. The row that the user chose ([isChosen]) plays however
     * much of it is visible.
     */
    private fun updatePlayWhenReadyIfAlreadyPlaying(
        targetHolder: CTInboxBaseMessageViewHolder,
        messageId: String?,
        mediaUrl: String?,
        isChosen: Boolean,
    ): Boolean {
        val ph = playingHolder ?: return false
        // The row can be rebound to another message, so also compare the message and media
        val samePlayingVideo = playingVideo?.messageId == messageId && playingVideo?.mediaUrl == mediaUrl
        if (ph.itemView != targetHolder.itemView || !samePlayingVideo) {
            return false
        }
        val play = isChosen || visibleHeightOf(ph.itemView) >= MIN_VISIBLE_HEIGHT_TO_PLAY
        if (play && ph.shouldAutoPlay()) {
            handle.setPlayWhenReady(true)
        } else {
            handle.setPlayWhenReady(false)
        }
        return true
    }

    /** Creates the player if needed and moves it into [targetHolder], restoring the saved volume and position. */
    private fun attachPlayerTo(targetHolder: CTInboxBaseMessageViewHolder, messageId: String?, mediaUrl: String?) {
        initPlayer()
        val savedState = states.stateOf(messageId, mediaUrl)
        val volume = savedState?.volume ?: MUTED_VOLUME
        handle.setPlayerVolume(volume)
        // Set before addMediaPlayer(), because the player callbacks read playingHolder
        playingHolder = targetHolder
        playingVideo = PlayingVideo(messageId, mediaUrl)
        val addedVideo =
            targetHolder.addMediaPlayer(
                currentVolume = volume,
                muteClick = ::toggleMute,
                playMedia = { uri: String, isMediaAudio: Boolean, isMediaVideo: Boolean ->
                    handle.startPlaying(
                        ctx = context,
                        uriString = uri,
                        isMediaAudio = isMediaAudio,
                        isMediaVideo = isMediaVideo,
                        startPositionMs = savedState?.positionMs ?: InboxVideoPlayerHandle.DEFAULT_START_POSITION,
                    )
                    null
                },
                videoSurfaceView = handle.videoSurface(),
            )
        if (!addedVideo) {
            playingHolder = null
            playingVideo = null
        }
    }

    /**
     * True from the creation of the list, and again from [prepareForListRebind], until [playVideo] finds a video row to
     * play. The rows show no play button meanwhile: the row that is about to play would show it for a moment, as the
     * first video starts a little after the rows are shown.
     */
    var isStartPending = true
        private set

    /** True while the player is in [holder], for the message the holder shows now. */
    fun isPlaying(holder: CTInboxBaseMessageViewHolder): Boolean =
        holder === playingHolder && playingVideo?.messageId == holder.messageId

    /** Call before changing the adapter data, so the player view is not left in a rebound row. */
    fun prepareForListRebind() {
        isStartPending = true // before the player leaves its row, so that the row shows no play button
        Logger.v(
            if (playingHolder != null) {
                "prepareForListRebind: detaching video surface from playing holder"
            } else {
                "prepareForListRebind: no active video — nothing to detach"
            },
        )
        stopVideo()
    }

    /** Stops the video and releases the player; the next [playVideo] after a restart creates a new one. */
    fun releasePlayer() {
        removeCallbacks(playChosenRow)
        released = true
        stopVideo()
        handle.release()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // The list can be moved to another parent without a lifecycle change, which released the player
        released = false
    }

    override fun onDetachedFromWindow() {
        // Backs up the fragment: a page removed from the pager never reaches onDestroy().
        releasePlayer()
        super.onDetachedFromWindow()
    }

    private fun createHandle(): InboxVideoPlayerHandle = Media3Handle()

    /** The row to play, and whether it is the row that the user chose. */
    private class Target(val holder: CTInboxBaseMessageViewHolder, val isChosen: Boolean)

    /**
     * Finds the row to play in one pass over the rows on screen: the row that the user chose, while the middle of its
     * media is on screen or [justPicked] says that the user has just pressed it, else the most visible video row. The
     * chosen row is found again by its message and media, because the row that was pressed can show another message or
     * be recycled by the time the video starts.
     */
    private fun findTargetHolder(justPicked: Boolean): Target? {
        val picked = pickedVideo
        var bestHolder: CTInboxBaseMessageViewHolder? = null
        var bestHeight = 0
        for (i in 0 until childCount) {
            val holder = mediaHolderAt(i) ?: continue
            chosenTargetOrNull(holder = holder, picked = picked, justPicked = justPicked)?.let {
                return it
            }
            val height = visibleHeightOf(holder.itemView)
            if (height > bestHeight) {
                bestHeight = height
                bestHolder = holder
            }
        }
        return bestHolder?.let { Target(it, isChosen = false) }
    }

    /**
     * The target for [holder] if it shows the [picked] video and may play it now: while the middle of its media is on
     * screen, or at once after the press ([justPicked]). Seeing the row also marks the choice as one of this list.
     */
    private fun chosenTargetOrNull(
        holder: CTInboxBaseMessageViewHolder,
        picked: InboxVideoStates.PickedVideo?,
        justPicked: Boolean,
    ): Target? {
        if (picked == null || holder.messageId != picked.messageId || holder.mediaUrl != picked.mediaUrl) {
            return null
        }
        pickedSeenHere = picked
        return if (justPicked || holder.isMediaVisible()) {
            Target(holder = holder, isChosen = true)
        } else {
            null
        }
    }

    /**
     * Called when the list stops scrolling. Only a scroll tells that the row has really left: a list that is not laid
     * out yet, as after a return to its tab, must keep the choice, and so must a released list.
     */
    private fun dropPickedVideoIfAway() {
        val picked = pickedVideo ?: return
        if (released) {
            return
        }
        val chosenIsOnScreen = findTargetHolder(justPicked = false)?.isChosen == true
        // A choice that this list never found a row for belongs to another tab, so it is kept
        if (!chosenIsOnScreen && pickedSeenHere === picked) {
            pickedVideo = null
        }
    }

    /** The view holder of child [index] if it is a bound row that needs the media player, else null. */
    private fun mediaHolderAt(index: Int): CTInboxBaseMessageViewHolder? {
        val holder = getChildViewHolder(getChildAt(index)) as? CTInboxBaseMessageViewHolder ?: return null
        // A row that is animating out of the list has no adapter position any more
        if (holder.bindingAdapterPosition == NO_POSITION || !holder.needsMediaPlayer()) {
            return null
        }
        return holder
    }

    /** Height of the on-screen part of [itemView], 0 if none of it is visible. */
    private fun visibleHeightOf(itemView: View): Int {
        val measured = itemView.getGlobalVisibleRect(rect)
        return if (measured) {
            rect.height()
        } else {
            0
        }
    }

    /** Creates the player and its view if they do not exist; a no-op while they are alive. */
    private fun initPlayer() {
        handle.initExoplayer(
            context = context,
            buffering = ::bufferingStarted,
            playerReady = ::playerReady,
        )
        handle.initPlayerView(
            context = context,
            artworkAsset = ::artworkAsset,
        )
    }

    /** Switches between muted and full volume and returns the new volume. */
    private fun toggleMute(): Float {
        handle.setPlayerVolume(
            if (handle.playerVolume() > MUTED_VOLUME) {
                MUTED_VOLUME
            } else {
                FULL_VOLUME
            },
        )
        return handle.playerVolume()
    }

    private fun bufferingStarted() {
        playingHolder?.playerBuffering()
    }

    private fun playerReady() {
        playingHolder?.playerReady()
    }

    private fun artworkAsset(): Drawable {
        return ResourcesCompat.getDrawable(resources, R.drawable.ct_audio, null)!!
    }

    private fun registerListeners() {
        addOnScrollListener(onScrollListener)
        addOnChildAttachStateChangeListener(onChildAttachStateChangeListener)
        // Backs up the detach callback, which RecyclerView does not guarantee for every recycle.
        addRecyclerListener { holder ->
            if (holder === playingHolder) {
                stopVideo()
            }
        }
    }

    /** Saves the place, clears the row's container and stops the player, which stays alive. */
    private fun stopVideo() {
        val holder = playingHolder ?: return
        rememberPlayingVideo()
        holder.playerRemoved() // removes all the views from video container
        handle.stop()
        playingHolder = null
        playingVideo = null
    }

    /** Saves the place of the video that is playing now, under the message the player was started for. */
    fun rememberPlayingVideo() {
        val video = playingVideo ?: return
        val messageId = video.messageId ?: return
        val mediaUrl = video.mediaUrl ?: return
        states.remember(
            messageId,
            InboxVideoStates.VideoState(mediaUrl, handle.currentPositionMs(), handle.playerVolume()),
        )
    }

    private companion object {

        /** Visible height (px) a video row needs before it auto-plays. */
        const val MIN_VISIBLE_HEIGHT_TO_PLAY = 400

        /** A video that was never played starts muted. */
        const val MUTED_VOLUME = 0f
        const val FULL_VOLUME = 1f

        /** A chosen video starts at the latest this long after the press, also when the list does not scroll. */
        const val SCROLL_TIMEOUT_MS = 1000L
    }
}

/**
 * How far to scroll so that the media from [mediaTop] to [mediaBottom] is fully inside the visible area from [areaTop]
 * to [areaBottom], by moving it as little as possible: positive moves the content up, negative moves it down. 0 when
 * the media is all in view already. Media that is taller than the area cannot be fully shown, so its top is shown.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun scrollNeededToShow(mediaTop: Int, mediaBottom: Int, areaTop: Int, areaBottom: Int): Int {
    val area = areaBottom - areaTop
    val media = mediaBottom - mediaTop
    if (area <= 0 || media <= 0) {
        return 0
    }
    if (mediaTop >= areaTop && mediaBottom <= areaBottom) {
        return 0
    }
    return when {
        media >= area || mediaTop < areaTop -> mediaTop - areaTop
        else -> mediaBottom - areaBottom
    }
}
