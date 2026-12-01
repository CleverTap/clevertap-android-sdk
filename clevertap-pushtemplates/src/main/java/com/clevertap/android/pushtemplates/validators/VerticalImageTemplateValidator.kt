package com.clevertap.android.pushtemplates.validators

import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.checkers.Checker

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class VerticalImageTemplateValidator(private var validator: Validator) : TemplateValidator(validator.keys) {

    override fun validate(): Boolean {
        return validator.validate() && super.validateKeys()
    }

    override fun loadKeys(): List<Checker<out Any>> {
        return listOf(keys[PT_BIG_IMG]!!)
    }
}
