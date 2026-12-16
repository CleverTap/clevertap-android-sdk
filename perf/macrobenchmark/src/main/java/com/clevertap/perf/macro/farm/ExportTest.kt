package com.clevertap.perf.macro.farm

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Last step of a farm run: hands the results back to the device farm, within its limits.
 *
 * BrowserStack collects /sdcard/Download/assets/session_data when `sessionData` is on, but only
 * up to 500 MB and 100 files in total. Above that it drops EVERYTHING, including the small JSON
 * with the numbers. A full gate run (5 rounds x 4 runs) wrote ~350 traces, 865 MB, and lost all
 * its files that way.
 *
 * So this sends back:
 * 1. the benchmark JSON (always; ~200 KB; these are the numbers);
 * 2. ONE trace per test case (build x scenario x round: its first measured run), packed into a
 *    single .tar.gz, capped at [MAX_TRACES] traces and [MAX_TRACE_BYTES] before compression;
 * 3. a manifest saying which traces were kept and how many were skipped.
 * If the archive still ends up over [MAX_ARCHIVE_BYTES], it is removed so the JSON survives.
 * Every metric's individual runs are also written to the instrumentation log, as a last resort.
 *
 * Example: 352 traces, 34 test cases -> 34 traces kept (~85 MB raw), 318 skipped.
 */
@RunWith(AndroidJUnit4::class)
class ExportTest {

    @Test
    fun z99_export() {
        @Suppress("DEPRECATION")
        val src = InstrumentationRegistry.getInstrumentation().context.externalMediaDirs.first()
        val dst = "/sdcard/Download/assets/session_data"
        val json = File(src, "com.clevertap.perf.macro-benchmarkData.json")

        val traces = src.listFiles { f -> f.name.endsWith(".perfetto-trace") }.orEmpty().sortedBy { it.name }
        // "StartupBenchmark_coldStart_r2,com...cand__iter001_2026-...perfetto-trace" -> one group per test case.
        val byCase = traces.groupBy { it.name.substringBefore("_iter") }.toSortedMap()
        // When there are more test cases than MAX_TRACES, take cases IN TURNS across the suites
        // (start-up first), so no suite is cut off entirely. Alphabetical order alone would fill
        // the cap with "ApiCallBenchmark" cases and drop every start-up trace.
        val bySuite = byCase.keys.groupBy { it.substringBefore("_") }
        val suiteOrder = bySuite.keys.sortedBy { SUITE_PRIORITY.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }
        val queues = suiteOrder.map { ArrayDeque(bySuite.getValue(it)) }
        val picked = mutableListOf<File>()
        var bytes = 0L
        while (picked.size < MAX_TRACES && queues.any { it.isNotEmpty() }) {
            for (queue in queues) {
                val case = queue.removeFirstOrNull() ?: continue
                val files = byCase.getValue(case)
                val first = files.firstOrNull { it.name.contains("_iter000_") } ?: files.first()
                if (picked.size < MAX_TRACES && bytes + first.length() <= MAX_TRACE_BYTES) {
                    picked += first
                    bytes += first.length()
                }
            }
        }

        val stage = File(src, "export-stage").apply { deleteRecursively(); mkdirs() }
        picked.forEach { it.copyTo(File(stage, it.name), overwrite = true) }
        val manifest = File(src, "ctperf-export-manifest.txt")
        manifest.writeText(
            buildString {
                appendLine("traces_total=${traces.size}")
                appendLine("test_cases=${byCase.size}")
                appendLine("traces_kept=${picked.size}")
                appendLine("traces_skipped=${traces.size - picked.size}")
                appendLine("kept_raw_bytes=$bytes")
                appendLine("limits: max_traces=$MAX_TRACES max_trace_bytes=$MAX_TRACE_BYTES max_archive_bytes=$MAX_ARCHIVE_BYTES")
                picked.forEach { appendLine("kept ${it.name}") }
            }
        )
        Report.line(
            "export.selection",
            "${picked.size} of ${traces.size} traces kept (1 per test case, ${byCase.size} cases), ${bytes / 1_048_576} MB raw"
        )

        Shell.run("mkdir -p $dst")
        Shell.run("rm -f $dst/ctperf-traces.tar.gz $dst/ctperf-benchmarkData.json $dst/ctperf-export-manifest.txt")
        if (json.exists()) Shell.run("cp ${json.absolutePath} $dst/ctperf-benchmarkData.json")
        Shell.run("cp ${manifest.absolutePath} $dst/ctperf-export-manifest.txt")
        if (picked.isNotEmpty()) Shell.run("tar -czf $dst/ctperf-traces.tar.gz -C ${stage.absolutePath} .")

        val archiveBytes = Shell.run("stat -c %s $dst/ctperf-traces.tar.gz").toLongOrNull() ?: 0L
        if (archiveBytes > MAX_ARCHIVE_BYTES) {
            Shell.run("rm -f $dst/ctperf-traces.tar.gz")
            Report.line("export.archive", "REMOVED: $archiveBytes bytes is over the $MAX_ARCHIVE_BYTES limit; JSON kept")
        } else {
            Report.line("export.archive", "$archiveBytes bytes")
        }
        Report.line("export.listing", Shell.run("ls -l $dst"))
        stage.deleteRecursively()

        // Fallback: every metric's individual runs in the log, in case the farm drops the files.
        if (!json.exists()) {
            Report.line("result", "NO JSON FOUND")
            return
        }
        val benchmarks = JSONObject(json.readText()).getJSONArray("benchmarks")
        for (i in 0 until benchmarks.length()) {
            val b = benchmarks.getJSONObject(i)
            val metrics = b.getJSONObject("metrics")
            metrics.keys().forEach { m ->
                val metric = metrics.getJSONObject(m)
                Report.line("result.${b.getString("name")}.$m", "median=${metric.getDouble("median")} runs=${metric.getJSONArray("runs")}")
            }
        }
    }

    companion object {
        /** Order in which suites get their turn when traces must be cut. */
        val SUITE_PRIORITY = listOf("StartupBenchmark", "BackgroundBenchmark", "ApiCallBenchmark", "FloodBenchmark")

        /** BrowserStack allows 100 files; we send 3 (JSON, manifest, one archive). */
        const val MAX_TRACES = 40

        /** Raw trace bytes before compression. BrowserStack's total limit is 500 MB. */
        const val MAX_TRACE_BYTES = 300L * 1024 * 1024

        /** Hard stop for the compressed archive, leaving room for the JSON and manifest. */
        const val MAX_ARCHIVE_BYTES = 450L * 1024 * 1024
    }
}
