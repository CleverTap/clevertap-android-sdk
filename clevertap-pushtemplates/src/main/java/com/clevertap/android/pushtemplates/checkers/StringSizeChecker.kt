package com.clevertap.android.pushtemplates.checkers

import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.PTLog

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class StringSizeChecker(var entity: String?, var size: Int, var errorMsg: String) : Checker<String> {

    override fun check(): Boolean {
        val b = entity?.trim()?.length ?: -1 <= size
        if (b) {
            PTLog.verbose("$errorMsg. Not showing notification")
        }

        return !b
    }
}
