package com.clevertap.android.sdk.pushnotification

import android.content.SharedPreferences
import androidx.annotation.RestrictTo
import org.json.JSONObject

/** One open broadcast run: the topic this install is subscribed to and when it expires. */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal data class LiveUpdateTopicEntry(
    val topic: String,
    val activityId: String?,
    val accountId: String?,
    val subscribedAtSeconds: Long,
    val expiresAtSeconds: Long,
    /** A user swipe-away of the run's notification also unsubscribes (`wzrk_topic_unsub_on_dismiss`). */
    val unsubscribeOnDismiss: Boolean = true,
    /** Backend `timestamp` of the push that opened the run, compared only with other push timestamps. */
    val sentAtSeconds: Long? = null,
    /** The `wzrk_*` keys of the push that opened the run, for events the SDK raises without a push. */
    val wzrk: Map<String, String> = emptyMap(),
    /** The run's `end` push was shown, so the SDK must not record Ended for it again. */
    val ended: Boolean = false,
    /** When the auto-dismiss timeout of the run's latest post that had one removes the card (device time, ms). */
    val timeoutAtMillis: Long? = null,
)

/**
 * Persists the broadcast topics this install is subscribed to. FCM topics are per install (not per CleverTap account),
 * so this is one prefs file per process, keyed by topic. It is the source of truth for "is this run still open" — an
 * entry is removed exactly once, by unsub, expiry or dismissal.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class LiveUpdateTopicStore(private val prefs: SharedPreferences) {

    /** Device time closed markers were last pruned; they live for days, so pruning on every close is wasted work. */
    private var lastPruneAtSeconds = 0L

    fun put(entry: LiveUpdateTopicEntry) {
        synchronized(LOCK) { write(entry) }
    }

    /** Replaces [topic]'s entry with [transform] of it, atomically; a no-op when there is none. */
    fun update(topic: String, transform: (LiveUpdateTopicEntry) -> LiveUpdateTopicEntry) {
        synchronized(LOCK) {
            val entry = get(topic) ?: return
            transform(entry).takeIf { it != entry }?.let { write(it) }
        }
    }

    private fun write(entry: LiveUpdateTopicEntry) {
        val json =
            JSONObject()
                .put(KEY_ACTIVITY_ID, entry.activityId)
                .put(KEY_ACCOUNT_ID, entry.accountId)
                .put(KEY_SUBSCRIBED_AT, entry.subscribedAtSeconds)
                .put(KEY_EXPIRES_AT, entry.expiresAtSeconds)
                .put(KEY_UNSUB_ON_DISMISS, entry.unsubscribeOnDismiss)
                .put(KEY_SENT_AT, entry.sentAtSeconds)
                .put(KEY_WZRK, JSONObject(entry.wzrk))
                .put(KEY_ENDED, entry.ended)
                .put(KEY_TIMEOUT_AT, entry.timeoutAtMillis)
        prefs.edit().putString(entry.topic, json.toString()).apply()
    }

    /** Removes and returns the entry, or null if it was already removed. */
    fun remove(topic: String): LiveUpdateTopicEntry? =
        synchronized(LOCK) { get(topic)?.also { prefs.edit().remove(topic).apply() } }

    fun get(topic: String): LiveUpdateTopicEntry? =
        synchronized(LOCK) { prefs.getString(topic, null)?.let { parse(topic, it) } }

    fun all(): List<LiveUpdateTopicEntry> =
        synchronized(LOCK) { prefs.all.mapNotNull { (topic, value) -> (value as? String)?.let { parse(topic, it) } } }

    /**
     * Remembers that [topic]'s run closed, so its late pushes are dropped instead of being adopted as a new run.
     * [closedAtSeconds] is device time and only ages the marker; [sentAtSeconds] is the backend time of the close, for
     * comparing with later push timestamps. Markers are longs, which [all] skips; those closed before
     * [pruneBeforeSeconds] are removed here, at most once per [PRUNE_INTERVAL_SECONDS].
     */
    fun markClosed(topic: String, closedAtSeconds: Long, sentAtSeconds: Long?, pruneBeforeSeconds: Long) {
        synchronized(LOCK) {
            val editor = prefs.edit()
            if (closedAtSeconds - lastPruneAtSeconds >= PRUNE_INTERVAL_SECONDS) {
                lastPruneAtSeconds = closedAtSeconds
                prefs.all.forEach { (key, value) ->
                    if (key.startsWith(CLOSED_PREFIX) && (value as? Long ?: 0) < pruneBeforeSeconds) {
                        editor.remove(key).remove(CLOSED_SENT_PREFIX + key.removePrefix(CLOSED_PREFIX))
                    }
                }
            }
            editor.putLong(CLOSED_PREFIX + topic, closedAtSeconds)
            if (sentAtSeconds != null) {
                editor.putLong(CLOSED_SENT_PREFIX + topic, sentAtSeconds)
            } else {
                editor.remove(CLOSED_SENT_PREFIX + topic)
            }
            editor.apply()
        }
    }

    /** Device time [topic]'s run closed, or null if it has no marker. */
    fun closedAt(topic: String): Long? = longOrNull(CLOSED_PREFIX + topic)

    /** Backend time of [topic]'s close, or null if unknown. */
    fun closedSentAt(topic: String): Long? = longOrNull(CLOSED_SENT_PREFIX + topic)

    private fun longOrNull(key: String): Long? =
        synchronized(LOCK) { key.takeIf { prefs.contains(it) }?.let { prefs.getLong(it, 0) } }

    fun clearClosed(topic: String) {
        synchronized(LOCK) { prefs.edit().remove(CLOSED_PREFIX + topic).remove(CLOSED_SENT_PREFIX + topic).apply() }
    }

    private fun parse(topic: String, raw: String): LiveUpdateTopicEntry? =
        try {
            val json = JSONObject(raw)
            LiveUpdateTopicEntry(
                topic = topic,
                activityId = json.optString(KEY_ACTIVITY_ID).takeIf { it.isNotEmpty() },
                accountId = json.optString(KEY_ACCOUNT_ID).takeIf { it.isNotEmpty() },
                subscribedAtSeconds = json.optLong(KEY_SUBSCRIBED_AT),
                expiresAtSeconds = json.optLong(KEY_EXPIRES_AT),
                unsubscribeOnDismiss = json.optBoolean(KEY_UNSUB_ON_DISMISS, true),
                sentAtSeconds = KEY_SENT_AT.takeIf { json.has(it) }?.let { json.optLong(it) },
                wzrk =
                    json
                        .optJSONObject(KEY_WZRK)
                        ?.let { w -> w.keys().asSequence().associateWith { w.optString(it) } }
                        .orEmpty(),
                ended = json.optBoolean(KEY_ENDED),
                timeoutAtMillis = KEY_TIMEOUT_AT.takeIf { json.has(it) }?.let { json.optLong(it) },
            )
        } catch (t: Throwable) {
            null
        }

    companion object {
        const val PREFS_NAMESPACE = "live_update_topics"
        private const val KEY_ACTIVITY_ID = "a"
        private const val KEY_ACCOUNT_ID = "acc"
        private const val KEY_SUBSCRIBED_AT = "s"
        private const val KEY_EXPIRES_AT = "e"
        private const val KEY_UNSUB_ON_DISMISS = "d"
        private const val KEY_SENT_AT = "t"
        private const val KEY_WZRK = "w"
        private const val KEY_ENDED = "x"
        private const val KEY_TIMEOUT_AT = "o"

        /** Closed markers are pruned at most this often. */
        const val PRUNE_INTERVAL_SECONDS = 60L * 60

        /** One prefs file per process, shared by every store instance (each CleverTap instance, the expiry worker). */
        private val LOCK = Any()

        /** `:` is not allowed in an FCM topic name, so a marker key can never collide with a topic. */
        private const val CLOSED_PREFIX = "closed:"
        private const val CLOSED_SENT_PREFIX = "closedSent:"
    }
}
