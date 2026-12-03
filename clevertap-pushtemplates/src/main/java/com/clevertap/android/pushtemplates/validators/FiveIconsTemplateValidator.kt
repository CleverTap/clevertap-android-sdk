package com.clevertap.android.pushtemplates.validators

import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.checkers.Checker

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class FiveIconsTemplateValidator(keys: Map<String, Checker<out Any>>) : Validator(keys) {

    override fun loadKeys(): List<Checker<out Any>> {
        return listOf(keys[PT_FIVE_DEEPLINK_LIST]!!, keys[PT_FIVE_IMAGE_LIST]!!)
    }
}
