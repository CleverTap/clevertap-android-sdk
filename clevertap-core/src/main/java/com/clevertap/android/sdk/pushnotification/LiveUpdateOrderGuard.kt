package com.clevertap.android.sdk.pushnotification

import android.content.SharedPreferences
import android.os.Bundle
import androidx.annotation.RestrictTo
import androidx.annotation.WorkerThread
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.utils.Clock

/**
 * Drops stale Live Updates, since FCM doesn't keep delivery order. Per `wzrk_activityId` it keeps the newest
 * `wzrk_la_seq` and `timestamp` (compared only like with like) and whether it ended: an older update is dropped, and so
 * is anything after an `end`. An `end` is never dropped, and a push with no order value is never guarded.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class LiveUpdateOrderGuard(
    private val prefs: SharedPreferences,
    private val clock: Clock,
) {

    /** Device time entries were last pruned; they live for 48 h, so pruning on every write is wasted work. */
    private var lastPruneAtSeconds = 0L

    /** Returns whether the Live Update push should be rendered. */
    @WorkerThread
    fun accept(extras: Bundle): Boolean =
        synchronized(LOCK) {
            val activityId = extras.getString(Constants.WZRK_LIVE_UPDATE_ID)?.takeIf { it.isNotEmpty() } ?: return true
            val seq = extras.getString(Constants.WZRK_LIVE_UPDATE_SEQ)?.toLongOrNull()
            val timestamp = extras.getString(Constants.LIVE_UPDATE_TIMESTAMP)?.toLongOrNull()
            if (seq == null && timestamp == null) {
                return true
            }
            val isEnd =
                Constants.WZRK_LIVE_UPDATE_EVENT_END.equals(
                    extras.getString(Constants.WZRK_LIVE_UPDATE_EVENT),
                    ignoreCase = true,
                )
            val cutoff = clock.currentTimeSeconds() - RETENTION_SECONDS
            val last = read(activityId)?.takeIf { it.savedAtSeconds >= cutoff }
            if (!isEnd && last?.isNewerThan(seq = seq, timestamp = timestamp) == true) {
                return false
            }
            write(
                activityId = activityId,
                entry =
                    Entry(
                        seq = newest(seq, last?.seq),
                        timestamp = newest(timestamp, last?.timestamp),
                        ended = isEnd || last?.ended == true,
                        savedAtSeconds = clock.currentTimeSeconds(),
                    ),
            )
            return true
        }

    private fun newest(candidate: Long?, saved: Long?): Long? = listOfNotNull(candidate, saved).maxOrNull()

    private fun read(activityId: String): Entry? = prefs.getString(activityId, null)?.let { parse(it) }

    private fun write(activityId: String, entry: Entry) {
        val editor = prefs.edit()
        if (entry.savedAtSeconds - lastPruneAtSeconds >= PRUNE_INTERVAL_SECONDS) {
            lastPruneAtSeconds = entry.savedAtSeconds
            val cutoff = entry.savedAtSeconds - RETENTION_SECONDS
            prefs.all
                .filter { (_, value) ->
                    ((value as? String)?.let { parse(it) }?.savedAtSeconds ?: Long.MIN_VALUE) < cutoff
                }
                .keys
                .forEach { editor.remove(it) }
        }
        editor.putString(
            activityId,
            "${entry.seq ?: ""}|${entry.timestamp ?: ""}|${entry.ended}|${entry.savedAtSeconds}",
        )
        editor.apply()
    }

    private fun parse(raw: String): Entry? {
        val fields = raw.split('|').takeIf { it.size == ENTRY_FIELDS } ?: return null
        val savedAtSeconds = fields[FIELD_SAVED_AT].toLongOrNull() ?: return null
        return Entry(
            seq = fields[FIELD_SEQ].toLongOrNull(),
            timestamp = fields[FIELD_TIMESTAMP].toLongOrNull(),
            ended = fields[FIELD_ENDED].toBoolean(),
            savedAtSeconds = savedAtSeconds,
        )
    }

    private data class Entry(val seq: Long?, val timestamp: Long?, val ended: Boolean, val savedAtSeconds: Long) {
        /**
         * An ended activity, or a newer value already shown, makes the candidate stale. Values are compared only like
         * with like; with nothing comparable the candidate is accepted.
         */
        fun isNewerThan(seq: Long?, timestamp: Long?): Boolean =
            when {
                ended -> true
                seq != null && this.seq != null -> seq < this.seq
                timestamp != null && this.timestamp != null -> timestamp < this.timestamp
                else -> false
            }
    }

    companion object {
        const val PREFS_NAMESPACE = "live_update_order"
        const val RETENTION_SECONDS = 48L * 60 * 60

        /** Expired entries are pruned at most this often; a read already ignores them. */
        const val PRUNE_INTERVAL_SECONDS = 60L * 60

        /** Stored as "seq|timestamp|ended|savedAtSeconds"; seq or timestamp may be empty. */
        private const val ENTRY_FIELDS = 4
        private const val FIELD_SEQ = 0
        private const val FIELD_TIMESTAMP = 1
        private const val FIELD_ENDED = 2
        private const val FIELD_SAVED_AT = 3

        /** One prefs file is shared by every CleverTap instance in the process. */
        private val LOCK = Any()
    }
}
