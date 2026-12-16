package com.clevertap.perf.macro.farm

import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.InputStream

/**
 * Runs shell commands as the "shell" user through UiAutomation, from inside the test.
 *
 * On a device farm we have no adb access, so this is the only way to install apps, start them,
 * compile them or record a Perfetto trace. Macrobenchmark uses the same mechanism internally.
 */
object Shell {
    private val uiAutomation get() = InstrumentationRegistry.getInstrumentation().uiAutomation

    fun run(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }.trim()

    /**
     * Runs a multi-line shell script. UiAutomation runs ONE command split on spaces, with no
     * shell features (`&`, `|`, `wait`, quotes). So the script is written to this test app's
     * media folder, which the shell user can read, and run with `sh`.
     */
    fun script(body: String): String {
        @Suppress("DEPRECATION")
        val dir = InstrumentationRegistry.getInstrumentation().context.externalMediaDirs.first()
        val file = java.io.File(dir, "ctperf_probe.sh").apply { writeText(body) }
        return run("sh ${file.absolutePath}")
    }

    /**
     * Runs a command and feeds [input] to its standard input, e.g. `cmd package install -S`.
     * Needs Android 12 (API 31), where UiAutomation.executeShellCommandRw was added.
     */
    fun runWithInput(command: String, input: InputStream): String {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "Installing apps from inside the test needs Android 12 (API 31)+, this phone is API ${Build.VERSION.SDK_INT}"
        }
        val (stdout, stdin) = uiAutomation.executeShellCommandRw(command)
        ParcelFileDescriptor.AutoCloseOutputStream(stdin).use { out -> input.use { it.copyTo(out) } }
        return ParcelFileDescriptor.AutoCloseInputStream(stdout).bufferedReader().use { it.readText() }.trim()
    }
}

/**
 * Reports one pilot finding in two places, so it survives even if result files never come back:
 * - the instrumentation log (BrowserStack's `instrumentation_log`), as `INSTRUMENTATION_STATUS: ctperf=...`
 * - logcat (BrowserStack's device logs), tag CTPERF.
 */
object Report {
    fun line(key: String, value: String) {
        val text = "$key | ${value.replace('\n', ' ').take(900)}"
        Log.i("CTPERF", text)
        InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply { putString("ctperf", text) })
    }
}
