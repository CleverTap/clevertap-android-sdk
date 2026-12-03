package com.clevertap.android.sdk.network.http

import android.net.Uri
import androidx.annotation.RestrictTo

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class Request(
    val url: Uri,
    val headers: Map<String, String>,
    val body: String?,
)
