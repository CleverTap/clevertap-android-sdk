package com.clevertap.android.sdk.video.inbox

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.view.View
import androidx.annotation.RestrictTo
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.trackselection.TrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.clevertap.android.sdk.video.InboxVideoPlayerHandle

@UnstableApi
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class Media3Handle : InboxVideoPlayerHandle {

    private var videoSurfaceView: PlayerView? = null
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
                .setLoadControl(createLoadControl())
                .setTrackSelector(trackSelector)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .build()
                .apply {
                    volume = 0f // start off muted
                    addListener(
                        object : Media3PlayerListener() {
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
            PlayerView(context).apply {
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
                player = this@Media3Handle.player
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
            spv.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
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

    /**
     * Starts after 1 s of data (2 s after a stall) and buffers 50 s: the defaults of Media3 1.6.0 and newer, faster
     * than older Media3.
     */
    private fun createLoadControl() =
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                MIN_BUFFER_MS,
                MAX_BUFFER_MS,
                BUFFER_FOR_PLAYBACK_MS,
                BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
            )
            .build()

    private companion object {
        const val MIN_BUFFER_MS = 50_000
        const val MAX_BUFFER_MS = 50_000
        const val BUFFER_FOR_PLAYBACK_MS = 1_000
        const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 2_000
    }
}
