package com.clevertap.perf.macro

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * What happens when the user leaves the app (presses Home).
 *
 * New in 9.0.0 (SDK-6343): the SDK flushes queued events when the app goes to the background.
 * This test measures the CPU the app process uses in the 3 seconds after Home is pressed.
 * cand minus noSdk = background work the SDK does; cand minus prev = what SDK-6343 added.
 *
 * The app is started (and has queued its "Home Viewed" event) in setupBlock, which is not
 * traced. Only the Home press and the 3 seconds after it are measured.
 *
 * startupMode is deliberately null. StartupMode.COLD kills the app BETWEEN setupBlock and the
 * measured block, so the app opened in setup would be dead before Home is pressed and the run
 * would measure 0 ms. Instead, setup kills and reopens the app itself, so every run still starts
 * from a fresh process.
 */
@OptIn(ExperimentalMetricApi::class)
@RunWith(Parameterized::class)
class BackgroundBenchmark(@Suppress("unused") private val round: String, private val pkg: String) {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun goToBackground() = rule.measureRepeated(
        packageName = pkg,
        metrics = listOf(ProcessCpuTimeMetric()),
        compilationMode = CompilationMode.Partial(),
        startupMode = null,
        iterations = Args.iterations,
        setupBlock = {
            killProcess()
            startActivityAndWait()
        },
    ) {
        device.pressHome()
        Thread.sleep(3_000)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0},{1}")
        fun params(): List<Array<Any>> = Args.rotated(Args.packages).map { (r, p) -> arrayOf<Any>(r, p) }
    }
}
