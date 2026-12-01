package com.clevertap.android.sdk.video.inapps

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageButton
import androidx.annotation.RestrictTo
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.trackselection.TrackSelector
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.PlayerView
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.video.InAppVideoPlayerHandle

@UnstableApi
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class Media3Handle : InAppVideoPlayerHandle {
    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null

    private var playerViewLayoutParamsNormal: ViewGroup.LayoutParams? = null
    private val playerViewLayoutParamsFullScreen =
        FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )

    private var isMuted = true
    private var mediaPosition = 0L

    override fun initExoplayer(
        context: Context,
        url: String,
    ) {
        if (player != null) {
            return
        }
        val bandwidthMeter: BandwidthMeter = DefaultBandwidthMeter.Builder(context).build()
        val videoTrackSelectionFactory: ExoTrackSelection.Factory = AdaptiveTrackSelection.Factory()
        val trackSelector: TrackSelector =
            DefaultTrackSelector(
                context,
                videoTrackSelectionFactory,
            )

        val userAgent = Util.getUserAgent(context, context.packageName)
        val listener = bandwidthMeter.transferListener
        val dsf = DefaultHttpDataSource.Factory().setUserAgent(userAgent).setTransferListener(listener)
        val dataSourceFactory: DataSource.Factory = DefaultDataSource.Factory(context, dsf)
        val mediaItem = MediaItem.fromUri(url)

        player =
            ExoPlayer.Builder(context)
                .setTrackSelector(trackSelector)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .build()
                .apply {
                    setMediaItem(mediaItem)
                    prepare()
                    repeatMode = Player.REPEAT_MODE_ONE
                    volume = InAppVideoPlayerHandle.VOLUME_MUTED
                    seekTo(mediaPosition)
                }
    }

    override fun initPlayerView(
        context: Context,
        isTablet: Boolean,
    ) {
        if (playerView != null) {
            return
        }

        playerView =
            (LayoutInflater.from(context).inflate(R.layout.ct_media3_inapp_player_view, null) as PlayerView).apply {
                playerViewLayoutParamsNormal = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                setLayoutParams(playerViewLayoutParamsNormal)
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                useArtwork = true
                controllerAutoShow = false
                defaultArtwork =
                    ResourcesCompat.getDrawable(
                        context.resources,
                        R.drawable.ct_audio,
                        null,
                    )
            }
    }

    override fun play() {
        playerView?.let { pv ->
            pv.requestFocus()
            pv.visibility = View.VISIBLE
            pv.player = player
        }
        player?.let { it.playWhenReady = true }
    }

    override fun softPause() {
        player?.pause()
    }

    override fun detachSurface() {
        val p = player ?: return
        mediaPosition = p.currentPosition
        playerView?.player = null
        playerView = null // null so initPlayerView() creates a fresh view post-rotation
        p.playWhenReady = false
    }

    override fun pause() {
        player?.let { ep ->
            ep.stop()
            ep.release()
            player = null
        }
    }

    override fun setFullscreenClickListener(onClick: (isFullScreen: Boolean) -> Unit) {
        playerView?.setFullscreenButtonClickListener(onClick)
        setFullscreenIcon(isFullScreen = false)
    }

    override fun setMuteClickListener() {
        val muteButton = playerView?.findViewById<ImageButton>(R.id.exo_mute) ?: return
        val minimalMuteButton = playerView?.findViewById<ImageButton>(R.id.exo_minimal_mute)
        val clickListener = View.OnClickListener {
            isMuted = !isMuted
            player?.volume =
                if (isMuted) {
                    InAppVideoPlayerHandle.VOLUME_MUTED
                } else {
                    InAppVideoPlayerHandle.VOLUME_UNMUTED
                }
            val iconRes =
                if (isMuted) {
                    R.drawable.ct_ic_volume_off
                } else {
                    R.drawable.ct_ic_volume_on
                }
            val descRes =
                if (isMuted) {
                    R.string.ct_unmute_button_content_description
                } else {
                    R.string.ct_mute_button_content_description
                }
            muteButton.setImageResource(iconRes)
            muteButton.contentDescription = muteButton.context.getString(descRes)
            minimalMuteButton?.setImageResource(iconRes)
            minimalMuteButton?.contentDescription = muteButton.contentDescription
        }
        muteButton.setOnClickListener(clickListener)
        minimalMuteButton?.setOnClickListener(clickListener)
        // Sync icon with current mute state — important after rotation where a fresh
        // PlayerView is created but isMuted may already be false from a prior user toggle.
        val iconRes =
            if (isMuted) {
                R.drawable.ct_ic_volume_off
            } else {
                R.drawable.ct_ic_volume_on
            }
        val descRes =
            if (isMuted) {
                R.string.ct_unmute_button_content_description
            } else {
                R.string.ct_mute_button_content_description
            }
        muteButton.setImageResource(iconRes)
        muteButton.contentDescription = muteButton.context.getString(descRes)
        minimalMuteButton?.setImageResource(iconRes)
        minimalMuteButton?.contentDescription = muteButton.contentDescription
    }

    override fun setActionClickListener(onClick: () -> Unit) {
        val actionButton = playerView?.findViewById<ImageButton>(R.id.ct_action_button) ?: return
        actionButton.visibility = View.VISIBLE
        actionButton.setOnClickListener { onClick() }
    }

    override fun switchToFullScreen(isFullScreen: Boolean) {
        if (isFullScreen) {
            playerViewLayoutParamsNormal = playerView!!.layoutParams
            playerView!!.layoutParams = playerViewLayoutParamsFullScreen
        } else {
            playerView!!.layoutParams = playerViewLayoutParamsNormal
        }
        setFullscreenIcon(isFullScreen)
    }

    private fun setFullscreenIcon(isFullScreen: Boolean) {
        val iconRes =
            if (isFullScreen) {
                androidx.media3.ui.R.drawable.exo_icon_fullscreen_exit
            } else {
                androidx.media3.ui.R.drawable.exo_icon_fullscreen_enter
            }
        playerView?.findViewById<ImageButton>(R.id.exo_fullscreen)?.setImageResource(iconRes)
        playerView?.findViewById<ImageButton>(R.id.exo_minimal_fullscreen)?.setImageResource(iconRes)
    }

    override fun videoSurface(): View {
        return playerView!!
    }
}
