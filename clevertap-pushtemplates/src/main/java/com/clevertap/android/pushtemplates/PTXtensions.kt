package com.clevertap.android.pushtemplates

import androidx.annotation.RestrictTo
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract

@OptIn(ExperimentalContracts::class)
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun String?.isNotNullAndEmpty(): Boolean {
    contract { returns(true) implies (this@isNotNullAndEmpty != null) }
    return isNullOrEmpty().not()
}
