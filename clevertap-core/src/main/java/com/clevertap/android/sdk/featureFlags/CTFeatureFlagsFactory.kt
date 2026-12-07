package com.clevertap.android.sdk.featureFlags

import android.content.Context
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.BaseAnalyticsManager
import com.clevertap.android.sdk.BaseCallbackManager
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.utils.FileUtils

/** Factory class to get [CTFeatureFlagsController] instance for a particular configuration */
@Suppress("DEPRECATION")
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object CTFeatureFlagsFactory {

    /**
     * The nullable parameters mirror the (still nullable) SDK call sites; every caller passes real instances, which the
     * controller requires.
     */
    @JvmStatic
    fun getInstance(
        context: Context?,
        guid: String?,
        config: CleverTapInstanceConfig,
        callbackManager: BaseCallbackManager?,
        analyticsManager: BaseAnalyticsManager?,
    ): CTFeatureFlagsController =
        CTFeatureFlagsController(
            guidValue = guid,
            config = config,
            callbackManager = requireNotNull(callbackManager) { "callbackManager is required" },
            analyticsManager = requireNotNull(analyticsManager) { "analyticsManager is required" },
            fileUtils = FileUtils(requireNotNull(context) { "context is required" }, config),
        )
}
