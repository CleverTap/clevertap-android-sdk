package com.clevertap.perf.macro

import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.TraceMetric
import androidx.benchmark.traceprocessor.TraceProcessor

/**
 * Total CPU time used by the measured app process during one run, from the Perfetto scheduler
 * data. It counts every thread: the main thread and all background threads.
 *
 * Why we need it: much SDK work happens on background threads (event queue, database, network).
 * It does not freeze the UI, but it competes with the app's own work for the CPU, which matters
 * most on cheap 4-8 core phones. Our SDK threads have default names (`pool-N-thread-M`), so we
 * cannot pick them out by name. Instead we compare builds: cand CPU time minus noSdk CPU time is
 * the CPU the SDK used. Example: noSdk 180 ms, cand 236 ms -> the SDK used 56 ms of CPU.
 */
@OptIn(ExperimentalMetricApi::class)
class ProcessCpuTimeMetric : TraceMetric() {
    override fun getMeasurements(
        captureInfo: CaptureInfo,
        traceSession: TraceProcessor.Session,
    ): List<Measurement> {
        val pkg = captureInfo.targetPackageName
        // Android sometimes records only the LAST 15 characters of a process name, e.g.
        // "perf.host.nosdk" for "com.clevertap.perf.host.nosdk". Matching the full name only would
        // count 0 ms for those runs, so a 15-character name that ends the package name also counts.
        val rows = traceSession.query(
            """
            SELECT COALESCE(SUM(s.dur), 0) AS cpu_ns
            FROM sched s
            JOIN thread t USING (utid)
            JOIN process p USING (upid)
            WHERE p.name = '$pkg'
               OR p.name LIKE '$pkg:%'
               OR (LENGTH(p.name) = 15 AND '$pkg' LIKE '%' || p.name)
            """.trimIndent()
        ).toList()
        val cpuNs = rows.firstOrNull()?.long("cpu_ns") ?: 0L
        return listOf(Measurement("processCpuMs", cpuNs / 1_000_000.0))
    }
}
