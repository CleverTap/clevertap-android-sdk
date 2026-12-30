package com.clevertap.android.sdk

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.RestrictTo
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor

// ApplicationExitInfo.getAnrInfo was added in API 37, Android 17.
private const val API_ANR_INFO = 37

private const val MAX_PARALLEL_READS = 4

// A stuck system call can't be cancelled, only abandoned. A capped view of Dispatchers.IO, so stuck reads
// hold at most MAX_PARALLEL_READS of its threads and none of CTExecutors' own. Tests pass their own executor
// to DeviceInfo.
@Suppress("InjectDispatcher")
@OptIn(ExperimentalCoroutinesApi::class)
@get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal val readExecutor: Executor = Dispatchers.IO.limitedParallelism(MAX_PARALLEL_READS).asExecutor()

private const val IDLE = 0
private const val RUNNING = 1
private const val RUNNING_AND_REQUESTED = 2

private const val THERMAL_CRITICAL = 3

private const val BATTERY_BAND = 10

/**
 * A system service read that runs on [executor] and stores its own result, so no thread waits for it. One run at a
 * time. A request during a run asks for one more run after it, so a later request always gets a fresh read and a stuck
 * system call can't pile up reads behind it.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class BackgroundRead(
    private val name: String,
    private val read: Runnable,
    private val executor: Executor,
) {
    private val state = AtomicInteger(IDLE)

    /** Never blocks, so it is safe on the main thread. */
    fun request() {
        var current = state.get()
        // Idle starts a run, running asks for one more run, and a run already asked for needs nothing.
        while (current != RUNNING_AND_REQUESTED && !state.compareAndSet(current, nextState(current))) {
            current = state.get()
        }
        if (current == IDLE) {
            start()
        }
    }

    private fun nextState(current: Int): Int =
        if (current == IDLE) {
            RUNNING
        } else {
            RUNNING_AND_REQUESTED
        }

    private fun start() {
        try {
            executor.execute(::run)
        } catch (t: Throwable) {
            // The pool refused the read. Back to idle, so a later request can try again.
            state.set(IDLE)
            Logger.v("Unable to start reading $name for the app fields", t)
        }
    }

    private fun run() {
        try {
            read.run()
        } catch (t: Throwable) {
            Logger.v("Unable to read $name for the app fields", t)
        }
        if (!state.compareAndSet(RUNNING, IDLE)) {
            state.set(RUNNING)
            start()
        }
    }
}

/** Runs [read] on the calling thread, so one failing value inside a grouped read doesn't drop the others. */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun <T> catchOrNull(name: String, read: () -> T?): T? =
    try {
        read()
    } catch (e: Exception) {
        Logger.v("Unable to read $name for the app fields", e)
        null
    }

/** Device state sent in the af fields, with the iOS keys. A value that can't be read is null and left out. */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal data class DeviceState(
    val lowPower: Boolean?,
    val thermal: Int?,
    val darkMode: Boolean?,
    val textSize: Double?,
    val reduceMotion: Boolean?,
    val pushStatus: Int?,
    val batt: Int?,
    val chg: Boolean?,
    val boldText: Boolean?,
) {

    /** This state with display values from [configuration]. */
    fun withDisplay(configuration: Configuration): DeviceState =
        copy(
            darkMode = darkMode(configuration),
            textSize = textSize(configuration),
            boldText = boldText(configuration),
        )

    fun withPushStatus(pushStatus: Int?): DeviceState = copy(pushStatus = pushStatus)

    // One small mapping or read per value, kept together with the state they fill.
    @Suppress("TooManyFunctions")
    companion object {

        // Same numbers as iOS UNAuthorizationStatus. Android has no not determined, provisional or ephemeral, so
        // on Android 13+ users who have not been asked for the permission yet are also sent as 1.
        const val PUSH_STATUS_DENIED = 1
        const val PUSH_STATUS_ALLOWED = 2

        /** Only the display values. No system calls, so safe on the main thread. */
        @JvmStatic
        fun displayOnly(configuration: Configuration): DeviceState =
            DeviceState(
                lowPower = null,
                thermal = null,
                darkMode = darkMode(configuration),
                textSize = textSize(configuration),
                reduceMotion = null,
                pushStatus = null,
                batt = null,
                chg = null,
                boldText = boldText(configuration),
            )

        /** Null below API 24, where the framework can't report the notification setting. */
        @JvmStatic
        fun pushStatus(notificationsEnabled: Boolean): Int? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                return null
            }
            return if (notificationsEnabled) {
                PUSH_STATUS_ALLOWED
            } else {
                PUSH_STATUS_DENIED
            }
        }

        /** Maps Android's 7 thermal statuses to the iOS 0 to 3 scale (nominal, fair, serious, critical). */
        @JvmStatic
        fun thermalLevel(status: Int): Int? =
            when (status) {
                PowerManager.THERMAL_STATUS_NONE -> 0
                PowerManager.THERMAL_STATUS_LIGHT,
                PowerManager.THERMAL_STATUS_MODERATE -> 1
                PowerManager.THERMAL_STATUS_SEVERE -> 2
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> THERMAL_CRITICAL
                else -> null
            }

        @JvmStatic
        fun darkMode(configuration: Configuration): Boolean? =
            when (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
                Configuration.UI_MODE_NIGHT_YES -> true
                Configuration.UI_MODE_NIGHT_NO -> false
                else -> null
            }

        /** Raw font scale, rounded to two decimals since 1.15f widens to 1.149999976158142. */
        @JvmStatic
        fun textSize(configuration: Configuration): Double? =
            configuration.fontScale.takeIf { it > 0f }?.let { Math.round(it * 100) / 100.0 }

        /** True when bold text is on. API 31+ only, UNDEFINED means no value. */
        @JvmStatic
        fun boldText(configuration: Configuration): Boolean? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                return null
            }
            val adjustment = configuration.fontWeightAdjustment
            if (adjustment == Configuration.FONT_WEIGHT_ADJUSTMENT_UNDEFINED) {
                return null
            }
            return adjustment > 0
        }

        /** Battery percent rounded down to 10s, so 47 is sent as 40. Null outside 0 to 100. */
        @JvmStatic
        fun batteryBand(level: Int): Int? =
            if (level in 0..100) {
                level / BATTERY_BAND * BATTERY_BAND
            } else {
                null
            }

        /** True when charging or full, same as iOS. */
        @JvmStatic
        fun chargingFromStatus(status: Int): Boolean? =
            when (status) {
                BatteryManager.BATTERY_STATUS_CHARGING,
                BatteryManager.BATTERY_STATUS_FULL -> true
                BatteryManager.BATTERY_STATUS_DISCHARGING,
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> false
                else -> null
            }

        /** True when Data Saver is on, even if this app is exempt. */
        @JvmStatic
        fun dataSaverOn(restrictBackgroundStatus: Int): Boolean? =
            when (restrictBackgroundStatus) {
                ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED -> false
                ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED,
                ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> true
                else -> null
            }

        // The read functions below make system calls, so run them off the main thread. Each returns how to
        // put its values on a state, so DeviceInfo can apply it to the latest state under its lock.
        @JvmStatic
        fun readPower(context: Context): (DeviceState) -> DeviceState {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val lowPower = powerManager?.let { catchOrNull("low power mode") { it.isPowerSaveMode } }
            val thermal = powerManager?.let { catchOrNull("thermal status") { readThermal(it) } }
            return { it.copy(lowPower = lowPower, thermal = thermal) }
        }

        private fun readThermal(powerManager: PowerManager): Int? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                return null
            }
            return thermalLevel(powerManager.currentThermalStatus)
        }

        @JvmStatic
        fun readBattery(context: Context): (DeviceState) -> DeviceState {
            val batt =
                catchOrNull("battery level") {
                    val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                    // Not getIntProperty, which returns 0 for an unsupported property when the app targets below API
                    // 28.
                    batteryManager
                        ?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                        ?.takeIf { it in 0..100 }
                        ?.let { batteryBand(it.toInt()) }
                }
            val chg = catchOrNull("charging state") { readCharging(context) }
            return { it.copy(batt = batt, chg = chg) }
        }

        // A duration scale of 0 turns animations off.
        @JvmStatic
        fun readReduceMotion(context: Context): (DeviceState) -> DeviceState {
            val reduceMotion =
                Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            return { it.copy(reduceMotion = reduceMotion) }
        }

        // Framework call, since NotificationManagerCompat is only compileOnly in core.
        @JvmStatic
        fun readPushStatus(context: Context): Int? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                return null
            }
            val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return null
            return pushStatus(notificationManager.areNotificationsEnabled())
        }

        // Last battery broadcast, no receiver registered. isCharging() lagged on the emulator, this didn't.
        private fun readCharging(context: Context): Boolean? {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val battery =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(null, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    context.registerReceiver(null, filter)
                }
            return battery?.let { chargingFromStatus(it.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) }
        }

        // Metered and data saver are not part of DeviceState, since they are only sent when network info
        // reporting is on. Metered needs ACCESS_NETWORK_STATE, which the SDK doesn't declare. Lint misses this
        // check, hence the suppression.
        @JvmStatic
        @SuppressLint("MissingPermission")
        fun readMetered(context: Context): Boolean? {
            val granted = context.checkCallingOrSelfPermission(Manifest.permission.ACCESS_NETWORK_STATE)
            if (granted != PackageManager.PERMISSION_GRANTED) {
                return null
            }
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            return connectivityManager?.isActiveNetworkMetered
        }

        @JvmStatic
        fun readDataSaver(context: Context): Boolean? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                return null
            }
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            return connectivityManager?.let { dataSaverOn(it.restrictBackgroundStatus) }
        }
    }
}

/** Device facts that can't change while the app runs, read once per launch. Null when unreadable. */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal data class DeviceSpecs(
    val ram: Int?,
    val cpu: Int?,
    val instSrc: String?,
    val lastExit: LastExit? = null,
) {

    /**
     * How this process last died, from ApplicationExitInfo. Its REASON_ and IMPORTANCE_ codes are sent as is. The same
     * record is read again on later launches until a new exit replaces it, so the time of the exit goes with it, in
     * epoch seconds like an event's ep.
     */
    data class LastExit(
        val reason: Int,
        val status: Int,
        val importance: Int,
        val timestampSeconds: Long,
        val anr: Anr? = null,
    )

    /** From ApplicationExitInfo.AnrInfo, read only for REASON_ANR. AnrTypes code sent as is. */
    data class Anr(val type: Int, val timeoutMs: Long, val userPerceptible: Boolean)

    companion object {

        private val RAM_TIERS_GB = intArrayOf(1, 2, 3, 4, 6, 8, 12, 16)

        /** Before the reads below land. The core count is in process, so it is there from the start. */
        @JvmStatic
        fun unread() = DeviceSpecs(ram = null, cpu = Runtime.getRuntime().availableProcessors(), instSrc = null)

        // The two reads below make system calls, so run them off the main thread. Each returns how to put
        // its values on the specs, so DeviceInfo can apply it under its lock.

        /** Total memory and the last exit both come from ActivityManager, so one read for the two. */
        @JvmStatic
        fun readActivity(context: Context): (DeviceSpecs) -> DeviceSpecs {
            val activityManager =
                catchOrNull("activity manager") {
                    context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                }
            val ram = activityManager?.let { catchOrNull("total memory") { readRamTier(it) } }
            val lastExit = activityManager?.let { catchOrNull("last exit") { readLastExit(it) } }
            return { it.copy(ram = ram, lastExit = lastExit) }
        }

        /** Installing store's package name, null for installs like adb. */
        @JvmStatic
        fun readInstaller(context: Context): (DeviceSpecs) -> DeviceSpecs {
            val instSrc = catchOrNull("install source") { installer(context) }
            return { it.copy(instSrc = instSrc) }
        }

        private fun readRamTier(activityManager: ActivityManager): Int? {
            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(memoryInfo)
            return ramTier(memoryInfo.totalMem)
        }

        // The records cover every process of the app, newest first. Ask for one, since it is this process's
        // unless another process of the app died later. Only then fetch them all (maxNum 0) to find ours.
        private fun readLastExit(activityManager: ActivityManager): LastExit? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                return null
            }
            val processName = Application.getProcessName()
            val newest = activityManager.getHistoricalProcessExitReasons(null, 0, 1).firstOrNull() ?: return null
            val exit =
                if (newest.processName == processName) {
                    newest
                } else {
                    activityManager.getHistoricalProcessExitReasons(null, 0, 0).firstOrNull {
                        it.processName == processName
                    }
                }
            return exit?.let {
                LastExit(
                    reason = it.reason,
                    status = it.status,
                    importance = it.importance,
                    timestampSeconds = TimeUnit.MILLISECONDS.toSeconds(it.timestamp),
                    anr = readAnr(it),
                )
            }
        }

        private fun readAnr(exitInfo: ApplicationExitInfo): Anr? {
            if (Build.VERSION.SDK_INT < API_ANR_INFO) {
                return null
            }
            // The docs say it is set only for REASON_ANR, but an Android 17 emulator also set it on other exits.
            if (exitInfo.reason != ApplicationExitInfo.REASON_ANR) {
                return null
            }
            return exitInfo.anrInfo?.let { Anr(it.anrType, it.timeoutMillis, it.isUserPerceptible) }
        }

        /** Smallest GB tier that holds the total memory, so 7.4 GB is 8. Above 16 GB is sent as 16. */
        @JvmStatic
        fun ramTier(totalBytes: Long): Int? {
            if (totalBytes <= 0) {
                return null
            }
            val gb = totalBytes / (1024.0 * 1024.0 * 1024.0)
            return RAM_TIERS_GB.firstOrNull { it >= gb } ?: RAM_TIERS_GB.last()
        }

        private fun installer(context: Context): String? {
            val packageManager = context.packageManager
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION") packageManager.getInstallerPackageName(context.packageName)
            }
        }
    }
}
