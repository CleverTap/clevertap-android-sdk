package com.clevertap.perf.macro

import androidx.test.platform.app.InstrumentationRegistry

/**
 * Run-time settings, passed as instrumentation arguments (`-e key value`), with defaults in
 * [PerfRunner].
 *
 * Example: `-e ctperf.rounds 5 -e ctperf.iterations 4` measures every build 5 x 4 = 20 times.
 */
object Args {
    const val NO_SDK = "com.clevertap.perf.host.nosdk"
    const val PREVIOUS = "com.clevertap.perf.host.prev"
    const val CANDIDATE = "com.clevertap.perf.host.cand"

    /** TEST-ONLY planted-regression build: candidate + known extra start-up work. */
    const val PLANTED = "com.clevertap.perf.host.cands"

    private val args get() = InstrumentationRegistry.getArguments()

    /** Host packages to measure, in round-1 order. */
    val packages: List<String>
        get() = (args.getString("ctperf.packages") ?: "$NO_SDK,$PREVIOUS,$CANDIDATE")
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Runs per build in ONE round. Total runs per build = rounds x iterations. */
    val iterations: Int
        get() = args.getString("ctperf.iterations")?.toInt() ?: 10

    /** How many rounds. Each round measures every build once, in a rotated order. */
    val rounds: Int
        get() = args.getString("ctperf.rounds")?.toInt() ?: 1

    /** Packages that contain the SDK. API-call tests skip noSdk: it has no SDK calls to time. */
    val sdkPackages: List<String>
        get() = packages.filter { it != NO_SDK }

    /** Optional subset of API scenarios, comma separated. Empty means all. */
    val scenarios: List<String>
        get() = args.getString("ctperf.scenarios").orEmpty()
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * (round, package) pairs in the order to run them. The order rotates every round:
     *
     *     r1: nosdk, prev, cand    r2: prev, cand, nosdk    r3: cand, nosdk, prev ...
     *
     * Why: a phone warms up while it works, and a warm phone is slower. If "cand" always ran last
     * it would always run on the warmest phone and look slower than it really is. Rotating inside
     * ONE test run works on any device farm, including ones that allow a single session only.
     */
    fun rotated(pkgs: List<String>): List<Pair<String, String>> =
        (1..rounds).flatMap { r ->
            pkgs.indices.map { i -> "r$r" to pkgs[(i + r - 1) % pkgs.size] }
        }
}
