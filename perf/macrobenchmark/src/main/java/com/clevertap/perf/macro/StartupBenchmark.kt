package com.clevertap.perf.macro

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.MemoryUsageMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.TraceSectionMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Cold start of the host app: the process is killed before every run, as when a user opens the
 * app for the first time that day.
 *
 * What comes out, per build:
 * - timeToInitialDisplayMs: tap to first frame. cand minus noSdk = what the SDK adds to start-up.
 * - CT#initSumMs: main-thread time inside the SDK's start-up calls in Application.onCreate.
 * - processCpuMs: CPU used by all threads of the app during start-up.
 * - memory*: memory in use when start-up ends.
 *
 * CompilationMode.Partial() is the most realistic "fresh install from Play" state, per the
 * Android docs. It is stated explicitly because the default differs between Android versions.
 */
@OptIn(ExperimentalMetricApi::class)
@RunWith(Parameterized::class)
class StartupBenchmark(@Suppress("unused") private val round: String, private val pkg: String) {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun coldStart() = rule.measureRepeated(
        packageName = pkg,
        metrics = listOf(
            StartupTimingMetric(),
            TraceSectionMetric("CT#init", TraceSectionMetric.Mode.Sum),
            ProcessCpuTimeMetric(),
            MemoryUsageMetric(MemoryUsageMetric.Mode.Last),
        ),
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.COLD,
        iterations = Args.iterations,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0},{1}")
        fun params(): List<Array<Any>> = Args.rotated(Args.packages).map { (r, p) -> arrayOf<Any>(r, p) }
    }
}
