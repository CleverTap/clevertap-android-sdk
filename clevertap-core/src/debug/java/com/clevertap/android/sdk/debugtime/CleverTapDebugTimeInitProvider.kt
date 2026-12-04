package com.clevertap.android.sdk.debugtime

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.widget.Toast

/**
 * Debug-only. Restores the saved debug time state before Application.onCreate, so the SDK reads the controlled clock
 * from its very first call. Serves no data.
 */
internal class CleverTapDebugTimeInitProvider : ContentProvider() {

    override fun onCreate(): Boolean {
        val context = context ?: return true
        if (DebugTime.init(context) && DebugTime.state.isActive) {
            // A clock shift saved by an earlier test is still in force: say so on screen, not just in logcat.
            Toast.makeText(
                    context,
                    "CleverTap SDK clock is NOT real time (debug build). Reset: clevertap-debug://time/reset",
                    Toast.LENGTH_LONG,
                )
                .show()
        }
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
