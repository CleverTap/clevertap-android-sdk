package com.clevertap.perf.macro.farm

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.clevertap.perf.macro.Args
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * First step of every device-farm run: records the phone's state and gets all builds ready.
 * Steps run in name order (s01, s02, ...); every finding goes to the log (see [Report]).
 *
 * The farm installs only ONE app (the noSdk build). The previous and candidate builds are packed
 * inside this test APK as assets and installed by [s03_installBundledApks], because
 * BrowserStack's Espresso API has no option to install extra apps.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class FarmSetupTest {

    /** The settings this run received, after PerfRunner added its defaults. */
    @Test
    fun s01_arguments() {
        val args = InstrumentationRegistry.getArguments()
        args.keySet().sorted().forEach { Report.line("arg.$it", args.getString(it).orEmpty()) }
        Report.line("runner.defaults", if (args.getString("ctperf.runner") == "PerfRunner") "applied" else "MISSING")
    }

    /** Which physical phone, and in what state. The report prints these next to the numbers. */
    @Test
    fun s02_device() {
        Report.line("device.model", Shell.run("getprop ro.product.model"))
        Report.line("device.serial", Shell.run("getprop ro.serialno"))
        Report.line("device.fingerprint", Shell.run("getprop ro.build.fingerprint"))
        Report.line("device.battery", Shell.run("dumpsys battery").lines().filter {
            it.contains("level") || it.contains("powered") || it.contains("temperature") || it.contains("status")
        }.joinToString("; ") { it.trim() })
        Report.line("device.uptime", Shell.run("uptime"))
        Report.line("device.proxy", Shell.run("settings get global http_proxy"))
    }

    /** Installs previous, candidate and (only in research runs) the planted-regression build. */
    @Test
    fun s03_installBundledApks() {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val bundled = assets.list("").orEmpty().toSet()
        for (name in listOf("prev.apk", "cand.apk", "cands.apk").filter { it in bundled }) {
            // Assets are stored compressed, so their size is unknown until read. The apps are about
            // 2 MB each, so reading them into memory is fine. `install -S` needs the exact size.
            val bytes = assets.open(name).use { it.readBytes() }
            Report.line("install.$name", Shell.runWithInput("cmd package install -r -t -S ${bytes.size}", bytes.inputStream()))
        }
        val installed = Shell.run("pm list packages com.clevertap.perf.host")
        Report.line("install.packages", installed)
        listOf(Args.NO_SDK, Args.PREVIOUS, Args.CANDIDATE).forEach {
            assertTrue("$it is not installed", installed.contains(it))
        }
    }

    /**
     * Opens and closes each app once. A freshly installed app sits in Android's "stopped" state
     * and receives no broadcasts; Macrobenchmark talks to it through a broadcast
     * (ProfileInstaller), so without this the first benchmark fails.
     */
    @Test
    fun s04_openEachAppOnce() {
        for (pkg in listOf(Args.NO_SDK, Args.PREVIOUS, Args.CANDIDATE)) {
            Report.line("open.$pkg", Shell.run("am start -W -n $pkg/com.clevertap.perf.host.MainActivity").lines().firstOrNull { it.startsWith("Status") } ?: "no status")
            Shell.run("am force-stop $pkg")
        }
    }
}
