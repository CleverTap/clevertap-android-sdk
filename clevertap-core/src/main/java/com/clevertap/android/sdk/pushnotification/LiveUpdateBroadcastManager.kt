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
    /** Whether this install shows the card of a `wzrk_activityId`. */
    private val isShowing: (activityId: String) -> Boolean = { false },
    /** Called after a run closes, with the reason. */
    private val onClosed: (topic: String, reason: String) -> Unit = { _, _ -> },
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
     * Closes every run of this account on a user switch: topic pushes can't be filtered per user. Returns the runs it
     * closed, including expired ones whose card may still show.
     */
    @WorkerThread
    fun closeAll(reason: String): List<LiveUpdateTopicEntry> =
        store.all().filter { it.accountId == null || it.accountId == accountId }.onEach { close(it.topic, reason) }

    /**
     * The timeout deadline for the dismiss intent of a post of the push's run. A post with no timeout gets the run's
     * last one, since Android may still remove the card at an earlier post's timeout.
     */
    @WorkerThread
    fun timeoutAtMillis(extras: Bundle, postTimeoutAtMillis: Long?): Long? {
        val topic = LiveUpdateBroadcast.topic(extras)
        return when {
            topic == null -> postTimeoutAtMillis
            postTimeoutAtMillis != null ->
                postTimeoutAtMillis.also { deadline -> store.update(topic) { it.copy(timeoutAtMillis = deadline) } }
            // A deadline already past no longer applies: a timeout still pending then would have removed the card.
            else -> store.get(topic)?.timeoutAtMillis?.takeIf { it > clock.currentTimeMillis() }
        }
    }

    /** Called once the run's `end` push is shown, so ending the run later doesn't record Ended again. */
    @WorkerThread
    fun markEnded(topic: String) {
        store.update(topic) { it.copy(ended = true) }
    }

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

    /**
     * A push with no action: dropped when its run is closed or past `dismissal_date`, else rendered. An `end` for a
     * card this install still shows is rendered anyway, so the card never stays on its last mid-run state.
     */
    private fun onTopicPush(topic: String, extras: Bundle): Boolean {
        val dropReason =
            if (isClosed(topic)) {
                "already closed"
            } else {
                adoptIfUnknown(topic, extras)
                "past dismissal_date".takeIf { isExpired(topic) }?.also { close(topic, "expired") }
            }
        val isEnd =
            Constants.WZRK_LIVE_UPDATE_EVENT_END.equals(
                extras.getString(Constants.WZRK_LIVE_UPDATE_EVENT),
                ignoreCase = true,
            )
        return when {
            dropReason == null -> true
            isEnd && extras.getString(Constants.WZRK_LIVE_UPDATE_ID)?.let(isShowing) == true -> {
                logger.debug(accountId, "Broadcast topic $topic is $dropReason; still showing its end.")
                true
            }
            else -> {
                logger.debug(accountId, "Broadcast topic $topic is $dropReason; dropping push.")
                false
            }
        }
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

    /**
     * Called when a notification that carries `wzrk_topic` is removed. Android fires the same intent when the card's
     * timeout removes it. That is not a swipe, so it unsubscribes only once the run is past `dismissal_date`.
     */
    @WorkerThread
    fun onDismissed(extras: Bundle) {
        val topic = LiveUpdateBroadcast.topic(extras) ?: return
        val entry = store.get(topic) ?: return
        val timedOut = isTimeout(extras)
        when {
            !timedOut && entry.unsubscribeOnDismiss -> close(topic, "dismiss")
            timedOut &&
                entry.expiresAtSeconds * MILLIS_PER_SECOND <= clock.currentTimeMillis() + TIMEOUT_SLACK_MILLIS ->
                close(topic, "expired")
        }
    }

    private fun isTimeout(extras: Bundle): Boolean {
        val key = CTLiveUpdateDismissReceiver.EXTRA_TIMEOUT_AT_MILLIS
        return extras.containsKey(key) && clock.currentTimeMillis() >= extras.getLong(key) - TIMEOUT_SLACK_MILLIS
    }

    /** Closes expired runs, then the oldest live ones over [softCap], from one read of the store. */
    private fun openRun(entry: LiveUpdateTopicEntry) {
        val now = clock.currentTimeSeconds()
        val (expired, live) = store.all().partition { it.expiresAtSeconds <= now }
        expired.forEach { close(it.topic, "expired") }
        if (live.size >= softCap) {
            live.sortedBy { it.subscribedAtSeconds }.take(live.size - softCap + 1).forEach { close(it.topic, "cap") }
        }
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
        onClosed(topic, reason)
    }

    companion object {
        /**
         * Far more concurrent runs than a device needs, and well under FCM's 2,000 topics per install. It also keeps
         * the store, which SharedPreferences rewrites whole on each change, small.
         */
        const val DEFAULT_SOFT_CAP = 50

        /** How long a closed run's late pushes are dropped; a newer `subscribe` for the topic clears it sooner. */
        const val CLOSED_MARKER_SECONDS = 7L * 24 * 60 * 60

        /** A removal this close to the card's timeout is taken as the timeout. */
        private const val TIMEOUT_SLACK_MILLIS = 1_000L

        private const val MILLIS_PER_SECOND = 1_000L

        /** FCM's topic name rule. */
        private val VALID_TOPIC = Regex("[a-zA-Z0-9-_.~%]{1,900}")
    }
}
