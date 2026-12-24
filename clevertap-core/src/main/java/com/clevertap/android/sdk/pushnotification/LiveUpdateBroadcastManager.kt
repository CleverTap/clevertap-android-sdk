package com.clevertap.android.sdk.pushnotification

import android.os.Bundle
import androidx.annotation.RestrictTo
import androidx.annotation.WorkerThread
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.utils.Clock

/**
 * Owns the FCM topic subscription of broadcast Live Updates, driven only by `wzrk_topic_action` + `wzrk_topic`, never
 * by `wzrk_la_event`. A run closes on `unsubscribe`, at `dismissal_date`, or on swipe when it opted in, and its late
 * pushes are then dropped. Subscriptions are capped at [softCap] (FCM allows 2,000 per install). Raises no events.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class LiveUpdateBroadcastManager(
    private val store: LiveUpdateTopicStore,
    private val subscriber: LiveUpdateTopicSubscriber,
    private val clock: Clock,
    private val accountId: String,
    private val logger: ILogger,
    private val softCap: Int = DEFAULT_SOFT_CAP,
) {

    /**
     * Called on receipt of any CleverTap push that carries `wzrk_topic`, before rendering. Returns whether the push
     * should still be rendered: a pure control message (a `wzrk_topic_action` without `wzrk_la`) never is.
     */
    @WorkerThread
    fun onReceived(extras: Bundle): Boolean {
        val topic = LiveUpdateBroadcast.topic(extras) ?: return true
        return when {
            LiveUpdateBroadcast.isSubscribe(extras) ->
                onSubscribe(topic, extras) && LiveUpdateRouter.isLiveUpdate(extras)
            LiveUpdateBroadcast.isUnsubscribe(extras) -> {
                // Even with no local record: the device may have been subscribed server-side.
                close(topic, "unsubscribe", force = true)
                LiveUpdateRouter.isLiveUpdate(extras)
            }
            else -> onTopicPush(topic, extras)
        }
    }

    /** Opens the run, unless the `subscribe` arrives after its `dismissal_date`. Returns whether it was opened. */
    private fun onSubscribe(topic: String, extras: Bundle): Boolean {
        val now = clock.currentTimeSeconds()
        val entry = newEntry(topic, extras)
        if (entry.expiresAtSeconds > now) {
            openRun(entry)
            return true
        }
        // Delivered late, e.g. queued while offline. A record that is still live is left as it is.
        logger.debug(accountId, "Broadcast subscribe for $topic is past dismissal_date; dropping push.")
        val existing = store.get(topic)
        when {
            // No record, but the install may still be subscribed server-side.
            existing == null -> close(topic, "expired", force = true)
            existing.expiresAtSeconds <= now -> close(topic, "expired")
        }
        return false
    }

    /** A push with no action: dropped when its run is closed or past `dismissal_date`, else rendered. */
    private fun onTopicPush(topic: String, extras: Bundle): Boolean {
        if (store.isClosed(topic, clock.currentTimeSeconds())) {
            logger.debug(accountId, "Broadcast topic $topic is already closed; dropping push.")
            return false
        }
        adoptIfUnknown(topic, extras)
        if (isExpired(topic)) {
            logger.debug(accountId, "Broadcast topic $topic is past dismissal_date; dropping push.")
            close(topic, "expired")
            return false
        }
        return true
    }

    /** Unsubscribes a run at its `dismissal_date` (optional worker). No-op if already closed. */
    @WorkerThread
    fun expire(topic: String) {
        close(topic, "expired")
    }

    private fun isExpired(topic: String): Boolean =
        store.get(topic)?.let { it.expiresAtSeconds <= clock.currentTimeSeconds() } == true

    /** Called when the user swipes away a notification that carries `wzrk_topic`. */
    @WorkerThread
    fun onDismissed(extras: Bundle) {
        val topic = LiveUpdateBroadcast.topic(extras) ?: return
        if (store.get(topic)?.unsubscribeOnDismiss == true) {
            close(topic, "dismiss")
        }
    }

    /** Unsubscribes every run whose expiry has passed. */
    @WorkerThread
    fun pruneExpired() {
        val now = clock.currentTimeSeconds()
        store.all().filter { it.expiresAtSeconds <= now }.forEach { close(it.topic, "expired") }
    }

    private fun openRun(entry: LiveUpdateTopicEntry) {
        pruneExpired()
        evictOverCap()
        store.clearClosed(entry.topic)
        store.put(entry)
        subscriber.subscribe(entry.topic)
    }

    /** Records a run subscribed server-side (or whose record was lost) so expiry and the swipe flag still apply. */
    private fun adoptIfUnknown(topic: String, extras: Bundle) {
        if (store.get(topic) == null) {
            store.put(newEntry(topic, extras))
        }
    }

    private fun newEntry(topic: String, extras: Bundle): LiveUpdateTopicEntry {
        val now = clock.currentTimeSeconds()
        return LiveUpdateTopicEntry(
            topic = topic,
            activityId = extras.getString(Constants.WZRK_LIVE_UPDATE_ID),
            accountId = extras.getString(Constants.WZRK_ACCT_ID_KEY),
            subscribedAtSeconds = now,
            expiresAtSeconds = LiveUpdateBroadcast.expiresAtSeconds(extras, now),
            unsubscribeOnDismiss = LiveUpdateBroadcast.unsubscribeOnDismiss(extras),
        )
    }

    private fun evictOverCap() {
        val entries = store.all()
        if (entries.size < softCap) {
            return
        }
        entries.sortedBy { it.subscribedAtSeconds }.take(entries.size - softCap + 1).forEach { close(it.topic, "cap") }
    }

    /** Closes a run once; [force] unsubscribes even when there is no record of it. */
    private fun close(topic: String, reason: String, force: Boolean = false) {
        if (store.remove(topic) == null && !force) {
            return
        }
        logger.verbose(accountId, "Live Update broadcast: closing $topic ($reason)")
        markClosed(topic)
        subscriber.unsubscribe(topic)
    }

    private fun markClosed(topic: String) {
        val now = clock.currentTimeSeconds()
        store.markClosed(topic, untilSeconds = now + CLOSED_MARKER_SECONDS, nowSeconds = now)
    }

    companion object {
        /** Well under FCM's 2,000 per-install limit, leaving room for the app's own topics. */
        const val DEFAULT_SOFT_CAP = 500

        /** How long a closed run's late pushes are dropped; a new `subscribe` for the topic clears it sooner. */
        const val CLOSED_MARKER_SECONDS = 7L * 24 * 60 * 60
    }
}
