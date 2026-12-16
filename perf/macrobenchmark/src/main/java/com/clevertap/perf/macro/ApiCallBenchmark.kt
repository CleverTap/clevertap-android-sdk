package com.clevertap.perf.macro

import android.content.Intent
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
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
 * Main-thread cost of the public API calls apps make most often.
 *
 * Each run starts the host app cold on ApiScenarioActivity, which makes the calls on the main
 * thread and then shows "scenario-done". The host app wraps every call in a `CT#<api>` trace
 * section, so the trace tells us exactly how long each call held the main thread.
 *
 * What comes out, per build and scenario:
 * - `<section>SumMs`: total main-thread time of all calls in the run. Example: pushEvent_x100
 *   with CT#pushEventSumMs = 9.0 means 100 calls blocked the UI for 9 ms in total (0.09 ms each).
 * - `<section>Count`: number of calls seen. It must equal the scenario's count (1 or 100). A
 *   different number means the run is broken, not slow, and the analysis rejects it.
 */
@OptIn(ExperimentalMetricApi::class)
@RunWith(Parameterized::class)
class ApiCallBenchmark(
    @Suppress("unused") private val round: String,
    private val pkg: String,
    private val scenario: String,
) {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun apiCall() {
        val section = sectionFor(scenario)
        rule.measureRepeated(
            packageName = pkg,
            // Mode.Sum reports both "<section>SumMs" and "<section>Count". Adding a separate
            // Mode.Count metric would produce a second "<section>Count" and Macrobenchmark
            // rejects duplicate metric names.
            metrics = listOf(
                TraceSectionMetric(section, TraceSectionMetric.Mode.Sum),
                ProcessCpuTimeMetric(),
            ),
            compilationMode = CompilationMode.Partial(),
            startupMode = StartupMode.COLD,
            iterations = Args.iterations,
            setupBlock = { pressHome() },
        ) {
            val intent = Intent()
                .setClassName(pkg, "com.clevertap.perf.host.ApiScenarioActivity")
                .putExtra("scenario", scenario)
            startActivityAndWait(intent)
            check(device.wait(Until.hasObject(By.text("scenario-done")), 10_000)) {
                "Scenario $scenario did not finish within 10 s in $pkg"
            }
        }
    }

    companion object {
        val SCENARIOS = listOf(
            "pushEvent_x1",
            "pushEvent_x100",
            "pushEventProps_x1",
            "pushEventProps_x100",
            "pushProfile_x1",
            "onUserLogin_x1",
            "recordScreen_x1",
            "getInboxMessageCount_x1",
        )

        /** "pushEventProps_x100" -> "CT#pushEventProps" (the host app's trace section name). */
        fun sectionFor(scenario: String) = "CT#" + scenario.substringBefore("_x")

        /** For each scenario, every (round, build) pair in rotated order. */
        @JvmStatic
        @Parameterized.Parameters(name = "{0},{1},{2}")
        fun params(): List<Array<Any>> =
            (Args.scenarios.ifEmpty { SCENARIOS }).flatMap { s ->
                Args.rotated(Args.sdkPackages).map { (r, p) -> arrayOf<Any>(r, p, s) }
            }
    }
}
