package com.clevertap.android.sdk.pushnotification

import android.os.Bundle
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Constants

/**
 * Pure payload reads for broadcast topic subscription control. Deliberately independent of the Live Activity lifecycle
 * keys (`wzrk_la`, `wzrk_la_event`): subscription is driven only by `wzrk_topic_action` + `wzrk_topic`, so the two
 * concerns can share a push or travel separately.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object LiveUpdateBroadcast {

    @JvmStatic
    fun topic(extras: Bundle?): String? =
        extras?.getString(Constants.WZRK_LIVE_UPDATE_TOPIC)?.takeIf { it.isNotBlank() }

    @JvmStatic
    fun isSubscribe(extras: Bundle?): Boolean =
        Constants.TOPIC_ACTION_SUBSCRIBE.equals(extras?.getString(Constants.WZRK_TOPIC_ACTION), ignoreCase = true)

    @JvmStatic
    fun isUnsubscribe(extras: Bundle?): Boolean =
        Constants.TOPIC_ACTION_UNSUBSCRIBE.equals(extras?.getString(Constants.WZRK_TOPIC_ACTION), ignoreCase = true)

    /** True unless the push sends `wzrk_topic_unsub_on_dismiss=false`. */
    @JvmStatic
    fun unsubscribeOnDismiss(extras: Bundle?): Boolean =
        !"false".equals(extras?.getString(Constants.WZRK_TOPIC_UNSUB_ON_DISMISS), ignoreCase = true)

    /**
     * `dismissal_date` when valid, else the push's `timestamp` (or [nowSeconds]) + 12h. Either way the run ends at most
     * as long as closed runs are remembered ([LiveUpdateBroadcastManager.CLOSED_MARKER_SECONDS]) from now, so a value
     * sent in milliseconds can't hold the topic for ever.
     */
    @JvmStatic
    fun expiresAtSeconds(extras: Bundle?, nowSeconds: Long): Long {
        val dismissal = extras?.getString(Constants.WZRK_LIVE_UPDATE_DISMISSAL_DATE)?.toLongOrNull()?.takeIf { it > 0 }
        val start = extras?.getString(Constants.LIVE_UPDATE_TIMESTAMP)?.toLongOrNull() ?: nowSeconds
        val expiresAt = dismissal ?: (start + Constants.LIVE_UPDATE_DEFAULT_LIFETIME_SECONDS)
        return expiresAt.coerceAtMost(nowSeconds + LiveUpdateBroadcastManager.CLOSED_MARKER_SECONDS)
    }
}
