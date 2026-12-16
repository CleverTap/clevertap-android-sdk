package com.clevertap.perf.macro.farm

import com.clevertap.perf.macro.ApiCallBenchmark
import com.clevertap.perf.macro.BackgroundBenchmark
import com.clevertap.perf.macro.StartupBenchmark
import org.junit.runner.RunWith
import org.junit.runners.Suite

/**
 * A full gate run on a device farm, in one session on one phone:
 * 1. FarmSetupTest: records the phone's state and installs previous + candidate next to noSdk.
 * 2. Start-up, API-call and background benchmarks. Each rotates the build order every round
 *    (see Args.rotated), so all builds share the same phone and the same warm-up.
 * 3. ExportTest: packs results where the farm collects them.
 *
 * Size it with ctperf.rounds x ctperf.iterations to stay inside the farm's session limit
 * (BrowserStack: 2 hours).
 */
@RunWith(Suite::class)
@Suite.SuiteClasses(
    FarmSetupTest::class,
    StartupBenchmark::class,
    ApiCallBenchmark::class,
    BackgroundBenchmark::class,
    ExportTest::class,
)
class GateSuite
