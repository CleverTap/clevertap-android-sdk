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

    // Application context only, so holding it in this singleton can't leak an Activity.
    @Volatile private var appContext: Context? = null

    // The application [prefs] belong to. One per process in an app; a new one per test in Robolectric.
    @Volatile private var boundApp: Context? = null

    // Weak, so a listener's lifetime stays owned by the SDK object that registered it.
    private val listeners = CopyOnWriteArrayList<WeakReference<SdkClockChangeListener>>()

    /**
     * Loads the saved state once per process. Called by [CleverTapDebugTimeInitProvider] at startup.
     *
     * @return true when the controls are enabled (the host app is debuggable)
     */
    fun init(context: Context): Boolean {
        val app = context.applicationContext
        appContext = app
        if (!isDebuggable(context)) {
            warnDisabled()
            return false
        }
        if (prefs != null && boundApp === app) {
            return true
        }
        synchronized(this) {
            if (prefs != null && boundApp === app) {
                return true
            }
            val loaded = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            state.restore(read(loaded))
            prefs = loaded
            boundApp = app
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

    /** Runs one link command and returns a line describing the outcome. Never throws. */
    fun handle(context: Context, name: String?, param: (String) -> String?): String {
        if (!init(context)) {
            return "CleverTap time error: $DISABLED_REASON"
        }
        return try {
            run(command = DebugTimeCommand.parse(name = name, param = param))
            "CleverTap time: ${state.describe()}"
        } catch (e: IllegalArgumentException) {
            "CleverTap time error: ${e.message}".also { Log.w(TAG, it) }
        }
    }

    /**
     * Runs one command from code ([CleverTapDebugTime]): the same path as a link, so saving, the running-timer re-check
     * and the logging are identical.
     *
     * @throws IllegalStateException when the controls are off (app not debuggable, or the SDK's startup provider never
     *   ran). Loud on purpose: a test must not carry on believing it moved the clock.
     */
    fun runFromCode(command: DebugTimeCommand) {
        val context = appContext
        check(context != null && init(context)) { "CleverTap debug time controls are unavailable: $DISABLED_REASON" }
        run(command = command)
    }

    private const val DISABLED_REASON =
        "controls are disabled because this app is not debuggable (or the SDK's startup provider was removed)"

    // One writer at a time: the state change and its saved copy must match, or a slower caller could save an older
    // state over a newer one.
    private val commandLock = Any()

    private fun run(command: DebugTimeCommand) {
        synchronized(commandLock) {
            command.applyTo(state)
            if (command.movesClock) {
                save()
            }
        }
        // Outside the lock: listeners only schedule work, and must not hold up the next command.
        if (command.movesClock) {
            notifyClockChanged()
        }
        if (state.isActive) {
            Log.e(TAG, "SDK CLOCK IS NOT REAL TIME after $command: ${state.describe()}")
        } else {
            Log.i(TAG, "$command -> SDK clock is real time")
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
