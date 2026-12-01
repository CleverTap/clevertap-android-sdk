package com.clevertap.android.sdk

import androidx.annotation.RestrictTo
import androidx.core.content.FileProvider

/** CleverTap FileProvider to avoid manifest merger conflicts when apps already have their own FileProvider. */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal class CleverTapFileProvider : FileProvider()
