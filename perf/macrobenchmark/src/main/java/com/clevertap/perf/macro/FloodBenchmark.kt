package com.clevertap.perf.macro

import android.content.Intent
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.MemoryUsageMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.TraceSectionMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Event flood: 10,000 pushEvent calls in a row, then 10 seconds for the SDK to work through them.
 *
 * Why: in a dry run, a tight-loop microbenchmark of pushEvent made the 8.6.0 SDK run out of
 * memory. pushEvent returns quickly and stores the event later on a background thread, and that
 * backlog has no size limit. A normal app never sends 10,000 events at once, but an app bug can.
 * This test measures, for previous vs candidate:
 * - memoryHeapSizeMaxKb / memoryRssAnonMaxKb: peak memory while the backlog drains;
 * - CT#pushEventCount: must be 10,000, otherwise the app crashed or the run is broken;
 * - CT#pushEventSumMs: total main-thread time for the 10,000 calls.
 *
 * It is reported for information, not as a release gate, until we agree on a limit.
 */
@OptIn(ExperimentalMetricApi::class)
@RunWith(Parameterized::class)
class FloodBenchmark(@Suppress("unused") private val round: String, private val pkg: String) {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun pushEventFlood() = rule.measureRepeated(
        packageName = pkg,
        metrics = listOf(
            TraceSectionMetric("CT#pushEvent", TraceSectionMetric.Mode.Sum),
            MemoryUsageMetric(MemoryUsageMetric.Mode.Max),
            ProcessCpuTimeMetric(),
        ),
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.COLD,
        iterations = Args.iterations,
        setupBlock = { pressHome() },
    ) {
        val intent = Intent()
            .setClassName(pkg, "com.clevertap.perf.host.ApiScenarioActivity")
            .putExtra("scenario", "pushEvent_x10000")
        startActivityAndWait(intent)
        check(device.wait(Until.hasObject(By.text("scenario-done")), 60_000)) {
            "Flood scenario did not finish within 60 s in $pkg"
        }
        // Give the SDK time to work through the backlog, so peak memory is captured.
        Thread.sleep(10_000)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0},{1}")
        fun params(): List<Array<Any>> = Args.rotated(Args.sdkPackages).map { (r, p) -> arrayOf<Any>(r, p) }
    }
}
