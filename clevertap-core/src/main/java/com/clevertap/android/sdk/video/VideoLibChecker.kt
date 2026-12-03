package com.clevertap.android.sdk.video

import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Logger

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object VideoLibChecker {

    private val hasMedia3 = checkForMedia3()

    @JvmField val haveVideoPlayerSupport = checkForVideoPlayerSupport()

    @JvmField
    val mediaLibType =
        if (hasMedia3) {
            VideoLibraryIntegrated.MEDIA3
        } else {
            VideoLibraryIntegrated.NONE
        }

    /**
     * Method to check whether app has Media3 dependencies
     *
     * @return boolean - true/false depending on app's availability of Media3 dependencies
     */
    private fun checkForVideoPlayerSupport(): Boolean {
        if (!hasMedia3) {
            if (hasLegacyExoPlayer()) {
                Logger.i(
                    "ExoPlayer (com.google.android.exoplayer2) is no longer supported by CleverTap. Please add Media3 (androidx.media3) dependencies to render InApp or Inbox messages playing video or audio.",
                )
            } else {
                Logger.d(
                    "Please add Media3 dependencies to render InApp or Inbox messages playing video. For more information checkout CleverTap documentation.",
                )
            }
        }
        return hasMedia3
    }

    /** Only to tell the developer why video is not shown: the SDK does not use ExoPlayer v2 any more. */
    private fun hasLegacyExoPlayer(): Boolean =
        try {
            Class.forName("com.google.android.exoplayer2.ExoPlayer")
            true
        } catch (t: Throwable) {
            false
        }

    /**
     * Method to check whether app has Media3 dependencies
     *
     * @return boolean - true/false depending on app's availability of Media3 dependencies
     */
    private fun checkForMedia3(): Boolean {
        val requiredMedia3ClassNames =
            listOf(
                "androidx.media3.exoplayer.ExoPlayer",
                "androidx.media3.exoplayer.hls.HlsMediaSource",
                "androidx.media3.ui.PlayerView",
            )

        for (className in requiredMedia3ClassNames) {
            try {
                Class.forName(className)
            } catch (t: Throwable) {
                Logger.d("$className is missing!!!")
                Logger.d("One or more Media3 library files are missing!!!")
                return false
            }
        }

        Logger.d("Media3 is present")
        return true
    }
}

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal enum class VideoLibraryIntegrated {
    MEDIA3,
    NONE,
}
