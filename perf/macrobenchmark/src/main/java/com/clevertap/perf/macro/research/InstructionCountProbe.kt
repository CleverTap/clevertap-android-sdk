package com.clevertap.perf.macro.research

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clevertap.perf.macro.Args
import com.clevertap.perf.macro.farm.Report
import com.clevertap.perf.macro.farm.Shell
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * RESEARCH, not part of the release gate: CPU instruction counts during a cold start, counted
 * PER APP (the only form a non-rooted farm phone allows; whole-phone counting needs root).
 *
 * Why it is kept: CPU work at start-up can become a BLOCKING gate only after this method passes
 * its validation (planned "probe v4"): steady counts, an identical-build (A/A) comparison showing
 * no difference, and the planted-regression build caught every time on two phones. Its first run
 * (2026-11-27, Pixel 8 on BrowserStack) caught the planted work in 20/20 rounds; spread was
 * 4.2-5.0% because the first launch of each build is a warm-up outlier.
 *
 * Per launch:
 * - two `simpleperf stat --app <pkg>` counters wait for the app process (whole app; and per
 *   thread, to get the main thread);
 * - the app is launched; counting stops 1 s after its first frame (`am start -W` returned).
 *
 * Builds, rotated every round: noSdk, previous, candidate, candidateSlow (candidate + planted
 * extra start-up work). Pass = counts steady (spread <= 2%) AND candidateSlow above candidate
 * in every round by a consistent amount.
 *
 * Each launch logs: `v3.sample.<pkg> | round=<r> total=<instr> main=<instr> time=<ms>`.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class InstructionCountProbe {

    private val pkgs = listOf(Args.NO_SDK, Args.PREVIOUS, Args.CANDIDATE, Args.PLANTED)
    private val rounds = 20

    @Test
    fun w01_prepare() {
        Report.line("v3.packages", Shell.run("pm list packages com.clevertap.perf.host"))
        for (pkg in pkgs) {
            Report.line("v3.compile.$pkg", Shell.run("cmd package compile -f -m speed-profile $pkg"))
            Shell.run("am start -W -n $pkg/com.clevertap.perf.host.MainActivity")
            Shell.run("am force-stop $pkg")
        }
    }

    @Test
    fun w02_instructionCounts() {
        for (r in 1..rounds) {
            for (i in pkgs.indices) {
                val pkg = pkgs[(i + r - 1) % pkgs.size]
                val out = Shell.script(
                    """
                    PKG=$pkg
                    T=/data/local/tmp
                    am force-stop ${'$'}PKG
                    sleep 0.5
                    rm -f ${'$'}T/ct3_tot.txt ${'$'}T/ct3_thr.csv ${'$'}T/ct3_tot.err ${'$'}T/ct3_thr.err
                    simpleperf stat --app ${'$'}PKG -e instructions:u -o ${'$'}T/ct3_tot.txt > ${'$'}T/ct3_tot.err 2>&1 &
                    S1=${'$'}!
                    simpleperf stat --app ${'$'}PKG --per-thread --csv -e instructions:u -o ${'$'}T/ct3_thr.csv > ${'$'}T/ct3_thr.err 2>&1 &
                    S2=${'$'}!
                    sleep 0.5
                    am start -W -n ${'$'}PKG/com.clevertap.perf.host.MainActivity > ${'$'}T/ct3.start
                    APID=${'$'}(pidof ${'$'}PKG)
                    sleep 1
                    kill -INT ${'$'}S1 ${'$'}S2
                    wait ${'$'}S1
                    wait ${'$'}S2
                    echo "PID=${'$'}APID"
                    grep -E "TotalTime" ${'$'}T/ct3.start
                    echo "---tot"
                    grep -E "instructions" ${'$'}T/ct3_tot.txt
                    echo "---thr"
                    grep -E ",${'$'}APID,${'$'}APID," ${'$'}T/ct3_thr.csv
                    echo "---thrhead"
                    head -3 ${'$'}T/ct3_thr.csv
                    echo "---err"
                    grep -v "Waiting for process" ${'$'}T/ct3_tot.err ${'$'}T/ct3_thr.err | head -4
                    """.trimIndent()
                )
                if (r == 1) Report.line("v3.raw.$pkg", out.lines().filter { it.isNotBlank() }.take(16).joinToString(" ; "))
                Report.line("v3.sample.$pkg", "round=$r " + parse(out))
            }
        }
        Shell.run("am force-stop ${pkgs.last()}")
    }

    private fun parse(out: String): String {
        val pid = Regex("""PID=(\d+)""").find(out)?.groupValues?.get(1) ?: "NA"
        val time = Regex("""TotalTime: (\d+)""").find(out)?.groupValues?.get(1) ?: "NA"
        val totalSection = out.substringAfter("---tot", "").substringBefore("---thr")
        val total = Regex("""([\d,]+)\s+instructions""").find(totalSection)
            ?.groupValues?.get(1)?.replace(",", "") ?: "NA"
        // Per-thread CSV row of the main thread (tid == pid): "...,<pid>,<pid>,<count>,..."
        val thrSection = out.substringAfter("---thr\n", "").substringBefore("---thrhead")
        val main = thrSection.lines().firstNotNullOfOrNull { line ->
            val t = line.split(',').map { it.trim() }
            val p = t.indexOf(pid)
            if (p >= 0 && p + 2 < t.size && t[p + 1] == pid) t[p + 2].replace(",", "").toLongOrNull() else null
        }?.toString() ?: "NA"
        return "total=$total main=$main time=$time"
    }
}
