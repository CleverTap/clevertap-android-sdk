package com.clevertap.android.sdk.customviews

import android.os.Bundle
import androidx.annotation.RestrictTo

/** Where each video of an inbox screen was left. The lists of all its tabs share one instance. */
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class InboxVideoStates {

    /** Where a video was left, for the media it was playing. */
    internal class VideoState(val mediaUrl: String, val positionMs: Long, val volume: Float)

    /** The video the user chose with its play button: the message and the media it showed. */
    internal class PickedVideo(val messageId: String, val mediaUrl: String?)

    private val states = mutableMapOf<String, VideoState>()

    /** The video the user chose, shared by the lists of all tabs; null when the user has chosen none. */
    internal var picked: PickedVideo? = null

    internal fun remember(messageId: String, state: VideoState) {
        states[messageId] = state
    }

    /** The saved state of the message, only if its media is still the same. */
    internal fun stateOf(messageId: String?, mediaUrl: String?): VideoState? {
        if (messageId == null) {
            return null
        }
        return states[messageId]?.takeIf { it.mediaUrl == mediaUrl }
    }

    /** Everything that was remembered, to give to a new screen through [restore]. */
    fun save(): Bundle {
        val saved = Bundle()
        for ((messageId, state) in states) {
            saved.putBundle(
                messageId,
                Bundle().apply {
                    putString(KEY_MEDIA_URL, state.mediaUrl)
                    putLong(KEY_POSITION_MS, state.positionMs)
                    putFloat(KEY_VOLUME, state.volume)
                },
            )
        }
        picked?.let {
            saved.putBundle(
                KEY_PICKED,
                Bundle().apply {
                    putString(KEY_MESSAGE_ID, it.messageId)
                    putString(KEY_MEDIA_URL, it.mediaUrl)
                },
            )
        }
        return saved
    }

    /** Takes back what [save] returned. A null or empty bundle changes nothing. */
    fun restore(saved: Bundle?) {
        if (saved == null) {
            return
        }
        saved.getBundle(KEY_PICKED)?.let { pickedBundle ->
            val messageId = pickedBundle.getString(KEY_MESSAGE_ID) ?: return@let
            picked = PickedVideo(messageId = messageId, mediaUrl = pickedBundle.getString(KEY_MEDIA_URL))
        }
        for (messageId in saved.keySet() - KEY_PICKED) {
            val state = saved.getBundle(messageId)?.let(::videoStateOf) ?: continue
            states[messageId] = state
        }
    }

    /** The [VideoState] saved in [state], or null if it has no media url. */
    private fun videoStateOf(state: Bundle): VideoState? {
        val mediaUrl = state.getString(KEY_MEDIA_URL) ?: return null
        return VideoState(
            mediaUrl = mediaUrl,
            positionMs = state.getLong(KEY_POSITION_MS),
            volume = state.getFloat(KEY_VOLUME),
        )
    }

    private companion object {

        const val KEY_PICKED = "pickedVideo"
        const val KEY_MESSAGE_ID = "messageId"
        const val KEY_MEDIA_URL = "mediaUrl"
        const val KEY_POSITION_MS = "positionMs"
        const val KEY_VOLUME = "volume"
    }
}
