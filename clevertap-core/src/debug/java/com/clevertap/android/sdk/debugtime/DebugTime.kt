package com.clevertap.android.sdk.debugtime

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.util.Log
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Holds the debug clock for the process, tells listeners when it moves, and keeps it in SharedPreferences so a setting
 * made by a test survives an app restart. Use `reset` to go back to real time.
 *
 * Kill switch: everything here is inert unless the host app is debuggable. If a debug build of the SDK ever ends up in
 * a store build (never debuggable), the saved clock is not loaded, every command is refused, and errors are logged.
 */
internal object DebugTime {

    const val TAG = "CleverTapDebugTime"

    private const val PREFS_NAME = "clevertap_debug_time"
    private const val KEY_OFFSET_MS = "offset_ms"
    private const val KEY_FROZEN_AT_MS = "frozen_at_ms"

    private const val BANNER =
        "!!! CleverTap SDK DEBUG BUILD: test clock controls (clevertap-debug://time) are compiled in. " +
            "This SDK build is for tests only and must NEVER ship to users !!!"

    val state = DebugTimeState()

    @Volatile private var prefs: SharedPreferences? = null

    @Volatile private var disabledWarned = false

    // Weak, so a listener's lifetime stays owned by the SDK object that registered it.
    private val listeners = CopyOnWriteArrayList<WeakReference<SdkClockChangeListener>>()

    /**
     * Loads the saved state once per process. Called by [CleverTapDebugTimeInitProvider] at startup.
     *
     * @return true when the controls are enabled (the host app is debuggable)
     */
    fun init(context: Context): Boolean {
        if (!isDebuggable(context)) {
            warnDisabled()
            return false
        }
        if (prefs != null) {
            return true
        }
        synchronized(this) {
            if (prefs != null) {
                return true
            }
            val loaded = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            state.restore(read(loaded))
            prefs = loaded
        }
        Log.w(TAG, BANNER)
        if (state.isActive) {
            Log.e(TAG, "SDK CLOCK IS NOT REAL TIME (saved from an earlier run): ${state.describe()}")
        }
        return true
    }

    fun addClockChangeListener(listener: SdkClockChangeListener) {
        listeners.removeAll { it.get() == null }
        listeners.add(WeakReference(listener))
    }

    /** Runs one command and returns a line describing the outcome. Never throws. */
    fun handle(context: Context, name: String?, param: (String) -> String?): String {
        if (!init(context)) {
            return "CleverTap time error: controls are disabled because this app is not debuggable"
        }
        return try {
            val command = DebugTimeCommand.parse(name = name, param = param)
            command.applyTo(state)
            if (command.movesClock) {
                save()
                notifyClockChanged()
            }
            if (state.isActive) {
                Log.e(TAG, "SDK CLOCK IS NOT REAL TIME after $command: ${state.describe()}")
            } else {
                Log.i(TAG, "$command -> SDK clock is back to real time")
            }
            "CleverTap time: ${state.describe()}"
        } catch (e: IllegalArgumentException) {
            "CleverTap time error: ${e.message}".also { Log.w(TAG, it) }
        }
    }

    private fun isDebuggable(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private fun warnDisabled() {
        if (disabledWarned) {
            return
        }
        disabledWarned = true
        Log.e(TAG, BANNER)
        Log.e(TAG, "This app is NOT debuggable, so the test clock controls are DISABLED. Ship the release SDK instead.")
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
