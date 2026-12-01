package com.clevertap.android.sdk.video.inbox

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.view.View
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.video.InboxVideoPlayerHandle
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.source.DefaultMediaSourceFactory
import com.google.android.exoplayer2.trackselection.AdaptiveTrackSelection
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector
import com.google.android.exoplayer2.trackselection.ExoTrackSelection
import com.google.android.exoplayer2.trackselection.TrackSelector
import com.google.android.exoplayer2.ui.AspectRatioFrameLayout
import com.google.android.exoplayer2.ui.StyledPlayerView
import com.google.android.exoplayer2.upstream.DefaultBandwidthMeter
import com.google.android.exoplayer2.upstream.DefaultDataSource
import com.google.android.exoplayer2.upstream.DefaultHttpDataSource
import com.google.android.exoplayer2.util.Util

/**
 * Handle wrapping exoplayer library used to render video and audio for Inbox feature. All the player and surface
 * related functionality to be limited to this class to we can have multiple handles for video/audio support.
 *
 * @deprecated ExoPlayer (com.google.android.exoplayer2) support in CleverTap is deprecated and will be removed in
 *   v9.0.0. Migrate to Media3 (androidx.media3) and use [com.clevertap.android.sdk.video.inbox.Media3Handle] instead.
 */
@Deprecated(
    message =
        "ExoPlayer (com.google.android.exoplayer2) support in CleverTap is deprecated and will be removed in v9.0.0. Migrate to Media3 (androidx.media3) and use Media3Handle instead.",
    replaceWith = ReplaceWith("Media3Handle()", "com.clevertap.android.sdk.video.inbox.Media3Handle"),
)
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class ExoplayerHandle : InboxVideoPlayerHandle {

    private var videoSurfaceView: StyledPlayerView? = null
    private var player: ExoPlayer? = null

    override fun initExoplayer(
        context: Context,
        buffering: () -> Unit,
        playerReady: () -> Unit,
    ) {
        if (player != null) {
            return
        }

        val videoTrackSelectionFactory: ExoTrackSelection.Factory = AdaptiveTrackSelection.Factory()
        val trackSelector: TrackSelector = DefaultTrackSelector(context, videoTrackSelectionFactory)

        val defaultBandwidthMeter = DefaultBandwidthMeter.Builder(context).build()
        val userAgent = Util.getUserAgent(context, context.packageName)
        val dsf = DefaultHttpDataSource.Factory().setUserAgent(userAgent).setTransferListener(defaultBandwidthMeter)
        val dataSourceFactory = DefaultDataSource.Factory(context, dsf)

        player =
            ExoPlayer.Builder(context)
                .setTrackSelector(trackSelector)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .build()
                .apply {
                    volume = 0f // start off muted
                    addListener(
                        object : ExoplayerPlayerListener() {
                            override fun onPlaybackStateChanged(playbackState: Int) {
                                when (playbackState) {
                                    Player.STATE_BUFFERING -> {
                                        buffering.invoke()
                                    }

                                    Player.STATE_ENDED ->
                                        if (player != null) {
                                            seekTo(0)
                                            playWhenReady = false
                                            videoSurfaceView?.showController()
                                        }

                                    Player.STATE_READY -> {
                                        playerReady.invoke()
                                    }

                                    Player.STATE_IDLE -> {}
                                    else -> {}
                                }
                            }
                        },
                    )
                }
    }

    override fun videoSurface(): View {
        return videoSurfaceView!!
    }

    override fun setPlayWhenReady(play: Boolean) {
        player?.let { ep -> ep.playWhenReady = play }
    }

    override fun stop() {
        // Detach the view first so it does not keep showing the last frame of the old video.
        videoSurfaceView?.player = null
        player?.let { ep ->
            ep.stop()
            ep.clearMediaItems()
            ep.volume = 0f
        }
        videoSurfaceView?.hideController()
    }

    override fun release() {
        videoSurfaceView?.player = null
        player?.release()
        player = null
        videoSurfaceView = null
    }

    override fun initPlayerView(
        context: Context,
        artworkAsset: () -> Drawable?,
    ) {
        if (videoSurfaceView != null) {
            return
        }
        videoSurfaceView =
            StyledPlayerView(context).apply {
                setBackgroundColor(Color.TRANSPARENT)

                resizeMode =
                    if (context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                        AspectRatioFrameLayout.RESIZE_MODE_FILL
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                useArtwork = true
                defaultArtwork = artworkAsset.invoke()

                useController = true
                controllerAutoShow = false
                player = this@ExoplayerHandle.player
            }
    }

    override fun playerVolume(): Float = player?.volume ?: 0f

    override fun setPlayerVolume(volume: Float) {
        player?.volume = volume
    }

    override fun currentPositionMs(): Long = player?.currentPosition ?: 0L

    override fun startPlaying(
        ctx: Context,
        uriString: String,
        isMediaAudio: Boolean,
        isMediaVideo: Boolean,
        startPositionMs: Long,
    ) {
        videoSurfaceView?.let { spv ->
            spv.player = player // stop() detached the view from the player
            spv.requestFocus()
            spv.setShowBuffering(StyledPlayerView.SHOW_BUFFERING_NEVER)
        }
        // Prepare the player with the source.
        player?.let { ep ->
            val mediaItem: MediaItem = MediaItem.fromUri(uriString)
            ep.setMediaItem(mediaItem, startPositionMs)
            ep.prepare()
            if (isMediaAudio) {
                videoSurfaceView?.showController() // show controller for audio as it is not autoplay
                ep.playWhenReady = false
                ep.volume = 1f
            } else if (isMediaVideo) {
                ep.playWhenReady = true
                ep.volume = playerVolume()
            }
        }
    }
}
