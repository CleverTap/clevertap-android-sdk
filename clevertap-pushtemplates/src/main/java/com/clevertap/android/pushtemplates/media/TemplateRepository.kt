package com.clevertap.android.pushtemplates.media

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.PTHttpBitmapLoader
import com.clevertap.android.pushtemplates.PTLog
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.bitmap.BitmapDownloadRequest
import com.clevertap.android.sdk.bitmap.HttpBitmapLoader
import com.clevertap.android.sdk.network.DownloadedBitmap
import com.clevertap.android.sdk.network.DownloadedBitmapFactory

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class TemplateRepository(val context: Context, val config: CleverTapInstanceConfig?) {

    companion object {
        private const val BYTES_DOWNLOAD_TIMEOUT_MS = 5000L
    }

    // The host app declares ACCESS_NETWORK_STATE; a missing permission is handled by the catch below
    @SuppressLint("MissingPermission")
    private fun isNetworkAvailable(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: SecurityException) {
            PTLog.verbose("Missing ACCESS_NETWORK_STATE permission. Add it to AndroidManifest.xml")
            false
        }
    }

    internal fun getBytes(url: String): DownloadedBitmap {
        if (url.isBlank()) {
            PTLog.verbose("Cannot download GIF: URL is empty")
            return DownloadedBitmapFactory.nullBitmapWithStatus(DownloadedBitmap.Status.NO_IMAGE)
        }

        if (!isNetworkAvailable()) {
            PTLog.verbose("Cannot download GIF: network unavailable")
            return DownloadedBitmapFactory.nullBitmapWithStatus(DownloadedBitmap.Status.NO_NETWORK)
        }

        val request =
            BitmapDownloadRequest(
                bitmapPath = url,
                fallbackToAppIcon = false,
                context = context,
                instanceConfig = config,
                downloadTimeLimitInMillis = BYTES_DOWNLOAD_TIMEOUT_MS,
            )

        return PTHttpBitmapLoader.getHttpBitmap(
            PTHttpBitmapLoader.PTHttpBitmapOperation.DOWNLOAD_GIF_BYTES_WITH_TIME_LIMIT,
            request,
        )
    }

    internal fun getBitmap(url: String): DownloadedBitmap {
        if (url.isBlank()) {
            PTLog.verbose("Cannot download Bitmap: URL is empty")
            return DownloadedBitmapFactory.nullBitmapWithStatus(DownloadedBitmap.Status.NO_IMAGE)
        }

        if (!isNetworkAvailable()) {
            PTLog.verbose("Cannot download Bitmap: network unavailable")
            return DownloadedBitmapFactory.nullBitmapWithStatus(DownloadedBitmap.Status.NO_NETWORK)
        }

        val request =
            BitmapDownloadRequest(
                bitmapPath = url,
                fallbackToAppIcon = false,
                context = context,
                instanceConfig = null,
            )

        return HttpBitmapLoader.getHttpBitmap(
            HttpBitmapLoader.HttpBitmapOperation.DOWNLOAD_ANY_BITMAP,
            request,
        )
    }
}
