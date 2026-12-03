package com.clevertap.android.pushtemplates.validators

import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.checkers.Checker

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal abstract class TemplateValidator(keys: Map<String, Checker<out Any>>) : Validator(keys) {

    abstract override fun validate(): Boolean
}
