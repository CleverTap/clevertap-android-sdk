package com.clevertap.perf.micro

import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.benchmark.junit4.BenchmarkRule
import androidx.benchmark.junit4.measureRepeated
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.clevertap.android.sdk.CleverTapAPI
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * Time per call for the SDK's READ APIs, as seen by the code that calls them.
 *
 * Example output line: `b01_getInboxMessageCount  timeNs: min 41,203  median 44,940  max 52,110`
 * means one call returns after about 45 microseconds (0.045 ms).
 *
 * Why only read APIs: a microbenchmark calls the API tens of thousands of times a second in a
 * tight loop. Write APIs such as pushEvent return quickly but hand their real work (build the
 * event, store it) to an SDK background thread. In a tight loop that work piles up in memory
 * faster than it is stored; in our dry run the 8.6.0 SDK ran out of memory (OutOfMemoryError
 * at 192 MB) and crashed. That measures an overloaded SDK, not real use. Write APIs are measured
 * by the Macrobenchmark API suite instead (1 and 100 calls in a realistic app), and the flood
 * case has its own suite (FloodBenchmark).
 *
 * Tests run in name order. a00 runs first and compiles this APK; see [a00_aotCompile].
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SdkCallMicrobenchmark {

    @get:Rule
    val benchmarkRule = BenchmarkRule()

    /**
     * Microbenchmark refuses to time code that is not fully compiled ahead of time
     * ("NOT-AOT-COMPILED"), because half-compiled code gives noisy timings. Locally, the runner
     * script compiles the APK with adb after installing it. A device farm gives us no adb, so the
     * test compiles its own APK here, measuring nothing.
     *
     * A running process keeps the code it already loaded, so this only helps the tests that
     * start AFTER it in a NEW process. BrowserStack does exactly that by default: every test case
     * gets its own instrumentation process (singleRunnerInvocation = false).
     */
    @Test
    fun a00_aotCompile() {
        val pkg = InstrumentationRegistry.getInstrumentation().context.packageName
        val out = shell("cmd package compile -m speed -f $pkg")
        report("aot.compile.$pkg", out)
        assertTrue("Compiling $pkg failed: $out", out.contains("Success"))
    }

    @Test
    fun b01_getInboxMessageCount() {
        benchmarkRule.measureRepeated { ct.inboxMessageCount }
    }

    @Test
    fun b02_getProperty() {
        benchmarkRule.measureRepeated { ct.getProperty("Name") }
    }

    companion object {
        private lateinit var ct: CleverTapAPI

        @JvmStatic
        @BeforeClass
        fun setUp() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            ct = checkNotNull(CleverTapAPI.getDefaultInstance(context)) {
                "CleverTap did not start: check the account meta-data in the test manifest"
            }
            ct.initializeInbox()
            ct.pushProfile(mapOf("Name" to "Perf User", "City" to "Mumbai"))
            // Let start-up work settle so it does not leak into the first measured calls.
            Thread.sleep(3_000)
        }

        private fun shell(command: String): String {
            val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
            return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }.trim()
        }

        /** Also written to the instrumentation log, so a device farm run shows it. */
        private fun report(key: String, value: String) {
            Log.i("CTPERF", "$key | $value")
            InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply { putString("ctperf", "$key | $value") })
        }
    }
}
