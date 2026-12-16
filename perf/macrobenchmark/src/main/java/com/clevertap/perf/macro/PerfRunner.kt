package com.clevertap.perf.macro

import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

/**
 * The test runner for the Macrobenchmark APK. Same as AndroidJUnitRunner, plus default settings.
 *
 * Why: device farms limit how many settings (instrumentation arguments) a run can pass.
 * BrowserStack allows at most 5. Our kit needs more, so the defaults live here and a farm only
 * has to pass what differs per run. A setting passed on the command line always wins over a
 * default.
 *
 * Example: BrowserStack passes `ctperf.iterations=3`. This runner adds
 * `androidx.benchmark.output.enable=true`, so the JSON results are still written.
 */
class PerfRunner : AndroidJUnitRunner() {

    override fun onCreate(arguments: Bundle) {
        DEFAULTS.forEach { (key, value) ->
            if (!arguments.containsKey(key)) arguments.putString(key, value)
        }
        // Lets a run prove the defaults were applied (the pilot logs this).
        arguments.putString("ctperf.runner", "PerfRunner")
        bypassProxyForLocalhost()
        super.onCreate(arguments)
    }

    /**
     * Macrobenchmark reads its traces by starting Perfetto's trace processor ON THE PHONE as a
     * small HTTP server at localhost:9001 and talking to it from this test process.
     *
     * Device farms (BrowserStack) set an HTTP proxy on their phones. Without this, the request to
     * localhost goes to the proxy instead, and every benchmark fails with
     * "503: Connect failed ... add http://localhost:9001 to exclusion list".
     *
     * This affects only connections made by THIS test process. The apps under test, and the SDK's
     * own network traffic inside them, keep the phone's normal proxy settings.
     */
    private fun bypassProxyForLocalhost() {
        val local = "localhost|127.0.0.1|[::1]"
        val existing = System.getProperty("http.nonProxyHosts").orEmpty()
        System.setProperty("http.nonProxyHosts", if (existing.isEmpty()) local else "$existing|$local")
        val fallback = ProxySelector.getDefault()
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> =
                if (uri.host in LOCAL_HOSTS) listOf(Proxy.NO_PROXY) else fallback?.select(uri) ?: listOf(Proxy.NO_PROXY)

            override fun connectFailed(uri: URI, address: SocketAddress, e: IOException) {
                fallback?.connectFailed(uri, address, e)
            }
        })
    }

    companion object {
        private val LOCAL_HOSTS = setOf("localhost", "127.0.0.1", "::1", "[::1]")

        val DEFAULTS = mapOf(
            "androidx.benchmark.output.enable" to "true",
            "ctperf.iterations" to "10",
        )
    }
}
