package com.clevertap.android.sdk.pushnotification

import android.os.Bundle
import androidx.annotation.RestrictTo
import androidx.annotation.WorkerThread
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.utils.Clock

/**
 * Owns the FCM topic subscription of broadcast Live Updates, driven only by `wzrk_topic_action` + `wzrk_topic`, never
 * by `wzrk_la_event`. A run closes on `unsubscribe`, at `dismissal_date`, or on swipe (unless it opted out), and its
 * late pushes are then dropped. Subscriptions are capped at [softCap] (FCM allows 2,000 per install). Raises no events.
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
     * should still be rendered. A topic action without `wzrk_la` is a control push, like the ping push: never rendered,
     * whatever else it carries.
     */
    @WorkerThread
    fun onReceived(extras: Bundle): Boolean {
        val topic = LiveUpdateBroadcast.topic(extras) ?: return true
        val isLiveUpdate = LiveUpdateRouter.isLiveUpdate(extras)
        return when {
            LiveUpdateBroadcast.isSubscribe(extras) ->
                onSubscribe(topic, extras) && isControlRendered(extras, isLiveUpdate)
            LiveUpdateBroadcast.isUnsubscribe(extras) -> {
                onUnsubscribe(topic, extras)
                isControlRendered(extras, isLiveUpdate)
            }
            else -> onTopicPush(topic, extras)
        }
    }

    private fun isControlRendered(extras: Bundle, isLiveUpdate: Boolean): Boolean {
        if (!isLiveUpdate && !extras.getString(Constants.NOTIF_MSG).isNullOrEmpty()) {
            logger.debug(accountId, "Broadcast control push carries a message; control pushes are never rendered.")
        }
        return isLiveUpdate
    }

    /**
     * Closes every run of this account, e.g. on a user switch or opt-out: topic pushes can't be filtered per user.
     * Returns the runs it closed.
     */
    @WorkerThread
    fun closeAll(reason: String): List<LiveUpdateTopicEntry> =
        store.all().filter { it.accountId == null || it.accountId == accountId }.onEach { close(it.topic, reason) }

    /** When the open run on [topic] expires, or null if there is none. */
    @WorkerThread fun expiresAtSeconds(topic: String): Long? = store.get(topic)?.expiresAtSeconds

    /**
     * Opens the run. Returns false (drop the push) when the `subscribe` is past its `dismissal_date`, or older than the
     * close of the topic's last run, e.g. a START delivered after its END.
     */
    private fun onSubscribe(topic: String, extras: Bundle): Boolean {
        val now = clock.currentTimeSeconds()
        val entry = newEntry(topic, extras)
        return when {
            isOlderThanClose(topic, extras, now) -> {
                logger.debug(accountId, "Broadcast subscribe for $topic is older than its close; dropping push.")
                false
            }
            !VALID_TOPIC.matches(topic) -> {
                // FCM rejects any other name, so the install would never join the topic; render it as a 1:1 push.
                logger.debug(accountId, "Broadcast topic $topic is not a valid FCM topic name; not subscribing.")
                true
            }
            entry.expiresAtSeconds > now -> {
                openRun(entry)
                true
            }
            else -> {
                closeLateSubscribe(topic, extras, now)
                false
            }
        }
    }

    /** Both sides are backend push timestamps; device time is never compared with them. */
    private fun isOlderThanClose(topic: String, extras: Bundle, now: Long): Boolean {
        store.closedAt(topic)?.takeIf { it > now - CLOSED_MARKER_SECONDS } ?: return false
        val closeSentAt = store.closedSentAt(topic) ?: return false
        val sentAt = pushTimestamp(extras) ?: return false
        return sentAt <= closeSentAt
    }

    /** An `unsubscribe` older than the open run's `subscribe` (late or redelivered) is ignored. */
    private fun onUnsubscribe(topic: String, extras: Bundle) {
        val sentAt = pushTimestamp(extras)
        val openSentAt = store.get(topic)?.sentAtSeconds
        if (sentAt != null && openSentAt != null && sentAt < openSentAt) {
            logger.debug(accountId, "Broadcast unsubscribe for $topic is older than its run; ignoring.")
            return
        }
        // Even with no local record: the device may have been subscribed server-side.
        close(topic = topic, reason = "unsubscribe", force = true, sentAtSeconds = sentAt)
    }

    /**
     * A `subscribe` past its `dismissal_date`, e.g. queued while offline. A record that is still live is left as is.
     */
    private fun closeLateSubscribe(topic: String, extras: Bundle, now: Long) {
        logger.debug(accountId, "Broadcast subscribe for $topic is past dismissal_date; dropping push.")
        val existing = store.get(topic)
        when {
            // No record, but the install may still be subscribed server-side.
            existing == null ->
                close(topic = topic, reason = "expired", force = true, sentAtSeconds = pushTimestamp(extras))
            existing.expiresAtSeconds <= now -> close(topic, "expired")
        }
    }

    /** A push with no action: dropped when its run is closed or past `dismissal_date`, else rendered. */
    private fun onTopicPush(topic: String, extras: Bundle): Boolean {
        if (isClosed(topic)) {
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

    private fun isClosed(topic: String): Boolean =
        store.closedAt(topic)?.let { it > clock.currentTimeSeconds() - CLOSED_MARKER_SECONDS } == true

    private fun pushTimestamp(extras: Bundle): Long? = extras.getString(Constants.LIVE_UPDATE_TIMESTAMP)?.toLongOrNull()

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
            sentAtSeconds = pushTimestamp(extras),
            wzrk = wzrkKeys(extras),
        )
    }

    private fun wzrkKeys(extras: Bundle): Map<String, String> =
        extras
            .keySet()
            .filter { it.startsWith(Constants.WZRK_PREFIX) && it != Constants.WZRK_TOPIC_ACTION }
            .mapNotNull { key -> extras.getString(key)?.let { key to it } }
            .toMap()

    private fun evictOverCap() {
        val entries = store.all()
        if (entries.size < softCap) {
            return
        }
        entries.sortedBy { it.subscribedAtSeconds }.take(entries.size - softCap + 1).forEach { close(it.topic, "cap") }
    }

    /**
     * Closes a run once; [force] unsubscribes even when there is no record of it. The close's backend time is
     * [sentAtSeconds] (the closing push), else the run's own `subscribe`, so only an older or repeated START is
     * dropped.
     */
    private fun close(topic: String, reason: String, force: Boolean = false, sentAtSeconds: Long? = null) {
        val removed = store.remove(topic)
        if (removed == null && !force) {
            return
        }
        logger.verbose(accountId, "Live Update broadcast: closing $topic ($reason)")
        val now = clock.currentTimeSeconds()
        store.markClosed(
            topic = topic,
            closedAtSeconds = now,
            // Keep the newer time, so a redelivered older unsubscribe can't let an older subscribe through.
            sentAtSeconds =
                listOfNotNull(store.closedSentAt(topic), sentAtSeconds ?: removed?.sentAtSeconds).maxOrNull(),
            pruneBeforeSeconds = now - CLOSED_MARKER_SECONDS,
        )
        subscriber.unsubscribe(topic)
    }

    companion object {
        /** Well under FCM's 2,000 per-install limit, leaving room for the app's own topics. */
        const val DEFAULT_SOFT_CAP = 500

        /** How long a closed run's late pushes are dropped; a newer `subscribe` for the topic clears it sooner. */
        const val CLOSED_MARKER_SECONDS = 7L * 24 * 60 * 60

        /** FCM's topic name rule. */
        private val VALID_TOPIC = Regex("[a-zA-Z0-9-_.~%]{1,900}")
    }
}
