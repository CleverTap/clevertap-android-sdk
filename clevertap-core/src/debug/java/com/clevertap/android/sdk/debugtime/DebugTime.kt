package com.clevertap.android.sdk.debugtime

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Holds the debug clock for the process, tells listeners when it moves, and keeps it in SharedPreferences so a setting
 * made by a test survives an app restart. Use `reset` to go back to real time.
 */
internal object DebugTime {

    const val TAG = "CleverTapDebugTime"

    private const val PREFS_NAME = "clevertap_debug_time"
    private const val KEY_OFFSET_MS = "offset_ms"
    private const val KEY_FROZEN_AT_MS = "frozen_at_ms"

    val state = DebugTimeState()

    @Volatile private var prefs: SharedPreferences? = null

    // Weak, so a listener's lifetime stays owned by the SDK object that registered it.
    private val listeners = CopyOnWriteArrayList<WeakReference<SdkClockChangeListener>>()

    /** Loads the saved state once per process. Called by [CleverTapDebugTimeInitProvider] at startup. */
    fun init(context: Context) {
        if (prefs != null) {
            return
        }
        synchronized(this) {
            if (prefs != null) {
                return
            }
            val loaded = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            state.restore(read(loaded))
            prefs = loaded
        }
        if (state.isActive) {
            Log.w(TAG, "Debug time control is ON (saved from an earlier run): ${state.describe()}")
        }
    }

    fun addClockChangeListener(listener: SdkClockChangeListener) {
        listeners.removeAll { it.get() == null }
        listeners.add(WeakReference(listener))
    }

    /** Runs one command and returns a line describing the outcome. Never throws. */
    fun handle(context: Context, name: String?, param: (String) -> String?): String {
        init(context)
        return try {
            val command = DebugTimeCommand.parse(name = name, param = param)
            command.applyTo(state)
            if (command.movesClock) {
                save()
                notifyClockChanged()
            }
            "CleverTap time: ${state.describe()}".also { Log.i(TAG, "$command -> ${state.describe()}") }
        } catch (e: IllegalArgumentException) {
            "CleverTap time error: ${e.message}".also { Log.w(TAG, it) }
        }
    }

    private fun notifyClockChanged() {
        listeners.forEach { ref -> ref.get()?.onSdkClockChanged() }
    }

    private fun save() {
        val snapshot = state.snapshot()
        prefs?.edit()?.apply {
            putLong(KEY_OFFSET_MS, snapshot.offsetMs)
            if (snapshot.frozenAtMs == null) {
                remove(KEY_FROZEN_AT_MS)
            } else {
                putLong(KEY_FROZEN_AT_MS, snapshot.frozenAtMs)
            }
            apply()
        }
    }

    private fun read(prefs: SharedPreferences): DebugTimeState.Snapshot =
        DebugTimeState.Snapshot(
            offsetMs = prefs.getLong(KEY_OFFSET_MS, 0L),
            frozenAtMs = if (prefs.contains(KEY_FROZEN_AT_MS)) prefs.getLong(KEY_FROZEN_AT_MS, 0L) else null,
        )
}
