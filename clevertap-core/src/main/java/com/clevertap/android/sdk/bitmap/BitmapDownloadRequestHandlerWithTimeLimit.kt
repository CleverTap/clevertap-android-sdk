package com.clevertap.android.sdk.bitmap

import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.Utils
import com.clevertap.android.sdk.network.DownloadedBitmap
import com.clevertap.android.sdk.network.DownloadedBitmap.Status.DOWNLOAD_FAILED
import com.clevertap.android.sdk.network.DownloadedBitmapFactory
import com.clevertap.android.sdk.task.CTExecutorFactory
import com.clevertap.android.sdk.task.Task

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
public class BitmapDownloadRequestHandlerWithTimeLimit(
    private val iBitmapDownloadRequestHandler: IBitmapDownloadRequestHandler,
) : IBitmapDownloadRequestHandler {

    override fun handleRequest(bitmapDownloadRequest: BitmapDownloadRequest): DownloadedBitmap {

        Logger.v("handling bitmap download request in BitmapDownloadRequestHandlerWithTimeLimit....")

        val fallbackToAppIcon = bitmapDownloadRequest.fallbackToAppIcon
        val context = bitmapDownloadRequest.context
        val instanceConfig = bitmapDownloadRequest.instanceConfig
        val downloadTimeLimitInMillis = bitmapDownloadRequest.downloadTimeLimitInMillis

        if (instanceConfig == null || downloadTimeLimitInMillis == -1L) {
            Logger.v("either config is null or downloadTimeLimitInMillis is negative.")
            Logger.v("will download bitmap without time limit")
            return iBitmapDownloadRequestHandler.handleRequest(bitmapDownloadRequest)
        }

        val bitmapDownloadTask: Task<DownloadedBitmap> = CTExecutorFactory.executors(instanceConfig).ioTask()

        var downloadedBitmap: DownloadedBitmap? =
            bitmapDownloadTask.submitAndGetResult(
                "getNotificationBitmap",
                { iBitmapDownloadRequestHandler.handleRequest(bitmapDownloadRequest) },
                downloadTimeLimitInMillis,
            )

        if (downloadedBitmap == null) { // in case some exception in executor framework we get null result from future.
            val reason = "Task timeout or executor framework error"
            Logger.d(reason)
            downloadedBitmap = DownloadedBitmapFactory.nullBitmapWithStatus(DOWNLOAD_FAILED, reason)
        }

        return Utils.getDownloadedBitmapPostFallbackIconCheck(fallbackToAppIcon, context, downloadedBitmap)
    }
}
