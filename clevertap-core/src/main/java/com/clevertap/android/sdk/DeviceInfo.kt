package com.clevertap.android.sdk

import android.Manifest
import android.annotation.SuppressLint
import android.app.UiModeManager
import android.app.usage.UsageStatsManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Context.USAGE_STATS_SERVICE
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Build
import android.telephony.TelephonyManager
import android.util.DisplayMetrics
import android.view.Display.DEFAULT_DISPLAY
import android.view.WindowInsets
import android.view.WindowManager
import androidx.annotation.IntDef
import androidx.annotation.RequiresApi
import androidx.annotation.RestrictTo
import androidx.annotation.RestrictTo.Scope
import com.clevertap.android.sdk.inapp.InAppController.Companion.LOCAL_INAPP_COUNT
import com.clevertap.android.sdk.login.LoginInfoProvider
import com.clevertap.android.sdk.network.NetworkMonitor
import com.clevertap.android.sdk.utils.CTJsonConverter
import com.clevertap.android.sdk.validation.ValidationError
import com.clevertap.android.sdk.validation.ValidationResult
import com.clevertap.android.sdk.validation.ValidationResultFactory
import java.lang.reflect.Method
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONObject

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
// Named arguments (SDK-6441), which ktfmt lays out one per line, push this over the LargeClass limit; not split here.
// The device state and specs reads add the functions over the TooManyFunctions limit.
@Suppress("LargeClass", "TooManyFunctions")
internal open class DeviceInfo
internal constructor(
    val context: Context,
    private val config: CleverTapInstanceConfig,
    @Suppress("UNUSED_PARAMETER") cleverTapID: String?,
    private val coreMetaData: CoreMetaData,
    private val networkMonitor: NetworkMonitor?,
    // False when the app sets CLEVERTAP_DISABLE_DEVICE_SIGNALS: the device signal fields are then neither read nor
    // sent.
    private val deviceSignalsEnabled: Boolean = true,
    private val deviceReadExecutor: Executor = readExecutor,
) {

    /**
     * Values read once per launch from system services, one background read per service. Null until that read lands, so
     * an af build sends what is there and never makes the system call itself.
     */
    private data class LaunchValues(
        val versionName: String? = null,
        val build: Int? = null,
        val bluetoothVersion: String? = null,
        val carrier: String? = null,
        val countryCode: String? = null,
        // True once the telephony read has ended, with or without values.
        val telephonyRead: Boolean = false,
        val windowSize: WindowSize? = null,
        val appBucket: String? = null,
    )

    // The read functions below make system calls, so they run on deviceReadExecutor. Each returns how to put its
    // values on the launch values, so storeLaunchValues can apply it to the latest ones under the lock.

    // One getPackageInfo for both version values, plus the feature lookups, all on PackageManager.
    private fun readPackageValues(): (LaunchValues) -> LaunchValues {
        val packageInfo = catchOrNull("package info") { readPackageInfo() }
        @Suppress("DEPRECATION") val build = packageInfo?.versionCode
        val bluetoothVersion = catchOrNull("bluetooth version") { readBluetoothVersion() }
        return { it.copy(versionName = packageInfo?.versionName, build = build, bluetoothVersion = bluetoothVersion) }
    }

    private fun readTelephonyValues(): (LaunchValues) -> LaunchValues {
        val manager =
            catchOrNull("telephony") { context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager? }
        val carrier = manager?.let { catchOrNull("carrier") { it.networkOperatorName } }
        val countryCode = manager?.let { catchOrNull("sim country") { it.simCountryIso } }
        return { it.copy(carrier = carrier, countryCode = countryCode, telephonyRead = true) }
    }

    private fun readWindowValues(): (LaunchValues) -> LaunchValues {
        val windowSize = catchOrNull("window size") { readWindowSize() }
        return { it.copy(windowSize = windowSize) }
    }

    private fun readAppBucketValue(): (LaunchValues) -> LaunchValues {
        val appBucket =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                catchOrNull("app standby bucket") { readAppBucket() }
            } else {
                null
            }
        return { it.copy(appBucket = appBucket) }
    }

    private fun readWindowSize(): WindowSize {
        val wm = getWindowManager()

        if (wm == null) {
            config.logger.verbose(
                config.accountId,
                "WindowManager is null, returning zero dimension for width/height",
            )
            return WindowSize(0, 0.0, 0.0)
        }

        val localWidth: Int
        val localHeight: Int
        val localXDpi: Float
        val localYDpi: Float
        val localDpi: Int

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val windowMetrics = wm.currentWindowMetrics
            val configuration = context.resources.configuration
            val insets = windowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemGestures())

            localWidth = windowMetrics.bounds.width() - insets.right - insets.left
            localHeight = windowMetrics.bounds.height() - insets.top - insets.bottom

            localXDpi = configuration.densityDpi.toFloat()
            localYDpi = configuration.densityDpi.toFloat()
            localDpi = configuration.densityDpi
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getMetrics(dm)

            localWidth = dm.widthPixels
            localHeight = dm.heightPixels
            localXDpi = dm.xdpi
            localYDpi = dm.ydpi
            localDpi = dm.densityDpi
        }

        // legacy code -> conversion to double is copied
        // (int / float is a float division, widened to double, as in Java)
        val doubleWidth = (localWidth / localXDpi).toDouble()
        val doubleHeight = (localHeight / localYDpi).toDouble()
        return WindowSize(localDpi, toTwoPlaces(doubleWidth), toTwoPlaces(doubleHeight))
    }

    private fun readBluetoothVersion(): String =
        when {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) -> "ble"
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) -> "classic"
            else -> "none"
        }

    private fun readPackageInfo(): PackageInfo? =
        try {
            context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            config.logger.debug(config.accountId, "Unable to get app version and build", e)
            null
        }

    /**
     * This method is used for devices above API 28 This method gets the standby values for app.Standby buckets are
     * divided into the following:- STANDBY_BUCKET_ACTIVE - The app was used very recently, currently in use or likely
     * to be used very soon. STANDBY_BUCKET_FREQUENT - The app was used in the last few days and/or likely to be used in
     * the next few days. STANDBY_BUCKET_RARE - The app has not be used for several days and/or is unlikely to be used
     * for several days. STANDBY_BUCKET_RESTRICTED - The app has not be used for several days, is unlikely to be used
     * for several days, and has been misbehaving in some manner. STANDBY_BUCKET_WORKING_SET - The app was used recently
     * and/or likely to be used in the next few hours.
     *
     * @return one of the possible String value of AppStandbyBucket(). If no AppBucket info is found, returns empty
     *   String
     */
    @RequiresApi(api = Build.VERSION_CODES.P)
    private fun readAppBucket(): String {
        // Java dereferenced the service without a null check; a missing service still fails here.
        val usm =
            checkNotNull(context.getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager?) {
                "UsageStatsManager is not available"
            }
        return when (usm.appStandbyBucket) {
            UsageStatsManager.STANDBY_BUCKET_ACTIVE -> STANDBY_BUCKET_ACTIVE
            UsageStatsManager.STANDBY_BUCKET_FREQUENT -> STANDBY_BUCKET_FREQUENT
            UsageStatsManager.STANDBY_BUCKET_RARE -> STANDBY_BUCKET_RARE
            UsageStatsManager.STANDBY_BUCKET_RESTRICTED -> STANDBY_BUCKET_RESTRICTED
            UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> STANDBY_BUCKET_WORKING_SET
            else -> ""
        }
    }

    private fun readDeviceLocale(): String {
        val language = Locale.getDefault().language.ifEmpty { "xx" }
        val country = Locale.getDefault().country.ifEmpty { "XX" }
        return "${language}_$country"
    }

    /**
     * A simple class representing the size of a window. It stores the local DPI (dots per inch) along with the window's
     * width and height.
     */
    private class WindowSize(val localDpi: Int, val width: Double, val height: Double)

    private fun getWindowManager(): WindowManager? {
        // (The Java version null-checked the context here; it is non-null in Kotlin.)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val primaryDisplay = context.getSystemService(DisplayManager::class.java)?.getDisplay(DEFAULT_DISPLAY)
                if (primaryDisplay != null) {
                    val windowContext =
                        context
                            .createDisplayContext(primaryDisplay)
                            .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION, null)
                    return windowContext.getSystemService(WindowManager::class.java)
                }
            } catch (e: Exception) {
                config.logger.verbose(config.accountId, "Window context creation failed", e)
            }
        }

        return context.getSystemService(Context.WINDOW_SERVICE) as WindowManager?
    }

    /**
     * Type of a device with below possible values
     * - [DeviceInfo.SMART_PHONE]
     * - [DeviceInfo.TABLET]
     * - [DeviceInfo.TV]
     * - [DeviceInfo.UNKNOWN]
     * - [DeviceInfo.NULL]
     */
    @RestrictTo(Scope.LIBRARY_GROUP)
    @IntDef(SMART_PHONE, TABLET, TV, UNKNOWN, NULL)
    @Retention(AnnotationRetention.SOURCE)
    annotation class DeviceType

    private val adIDLock = Any()

    private var adIdRun = false

    private val deviceIDLock = Any()

    private var enableNetworkInfoReporting = false

    private var googleAdIDValue: String? = null

    open var library: String? = null

    private var limitAdTracking = false

    private val validationResults = ArrayList<ValidationResult>()

    var customLocale: String? = null

    // The af values fall into buckets by how often they can change. A new value goes in the slowest one that fits.
    // - Per launch: launchValues, deviceSpecs and the device type, read once.
    // - Per resume: deviceState and the network snapshot, read at init and on each resume. The network snapshot is
    //   also read on a network change.
    // - Live: push status per request header.
    // Every system call runs on deviceReadExecutor. An af build, which runs on the event and network threads, only
    // takes what has been read so far, so a slow or stuck system service can't hold up sending events.

    // Per launch. Can't change while the app runs, so read once in the background.
    @Volatile private var launchValues = LaunchValues()

    private val launchValuesRequested = AtomicBoolean()

    // One read per system service, since a stuck service stalls every call to it.
    private val packageRead =
        BackgroundRead("package info", { storeLaunchValues(readPackageValues()) }, deviceReadExecutor)

    private val telephonyRead =
        BackgroundRead("telephony", { storeLaunchValues(readTelephonyValues()) }, deviceReadExecutor)

    private val windowRead =
        BackgroundRead("window size", { storeLaunchValues(readWindowValues()) }, deviceReadExecutor)

    private val appBucketRead =
        BackgroundRead("app standby bucket", { storeLaunchValues(readAppBucketValue()) }, deviceReadExecutor)

    // Stores into the process wide cache in getDeviceType.
    private val deviceTypeRead = BackgroundRead("device type", { getDeviceType(context) }, deviceReadExecutor)

    // Loaded from storage on first use, which cacheDeviceInfoAsync makes happen in the background. Incremented on the
    // main thread when a local in-app shows and read by af builds, hence atomic.
    private val localInAppCounter: AtomicInteger by lazy {
        AtomicInteger(StorageHelper.getInt(context, LOCAL_INAPP_COUNT, 0))
    }

    private val deviceLocaleValue: String by lazy { readDeviceLocale() }

    @Volatile private var specs: DeviceSpecs = DeviceSpecs.unread()

    private val deviceSpecsRequested = AtomicBoolean()

    // One read per system service, since a stuck service stalls every call to it.
    private val activitySpecsRead =
        BackgroundRead("activity manager", { storeDeviceSpecs(DeviceSpecs.readActivity(context)) }, deviceReadExecutor)

    private val installerRead =
        BackgroundRead("install source", { storeDeviceSpecs(DeviceSpecs.readInstaller(context)) }, deviceReadExecutor)

    // Per resume. Background reads store into it, the request header stores the push status.
    // Callers only take what is here, they never wait for a read.
    @Volatile private var state: DeviceState? = null

    // Guards writes to launchValues, state, specs and the two fields below.
    private val deviceStateLock = Any()

    // Bumped on each header push status, guarded by deviceStateLock. A background read that overlaps one is dropped.
    private var pushStatusGeneration = 0L

    // Last resumed activity's configuration, guarded by deviceStateLock. Its display values win, so darkMode is
    // the theme the app shows, including the app's own night mode override. iOS reads the key window the same way.
    private var activityConfiguration: Configuration? = null

    private val powerRead =
        BackgroundRead("power state", { storeDeviceState(DeviceState.readPower(context)) }, deviceReadExecutor)

    private val batteryRead =
        BackgroundRead("battery state", { storeDeviceState(DeviceState.readBattery(context)) }, deviceReadExecutor)

    private val reduceMotionRead =
        BackgroundRead(
            "animator duration scale",
            { storeDeviceState(DeviceState.readReduceMotion(context)) },
            deviceReadExecutor,
        )

    private val pushStatusRead = BackgroundRead("notification permission", { readPushStatus() }, deviceReadExecutor)

    // Per resume and on network change. Only sent when network info reporting is on, so not part of state.
    // Bluetooth has no callback here, so turning it on or off shows up at the next resume or network change.
    @Volatile private var lastNetworkSnapshot: NetworkSnapshot? = null

    private val networkSnapshotRead = BackgroundRead("network info", { readNetworkSnapshot() }, deviceReadExecutor)

    init {
        // Wifi, radio and metered change when the phone moves between wifi and mobile data, without a resume.
        networkMonitor?.onNetworkChanged = Runnable { requestNetworkSnapshotRead() }
    }

    /** Log tag of the device-id resolution path. */
    private val asyncDeviceIdTag: String
        get() = "${config.accountId}:async_deviceID"

    private val deviceIdStorageKey: String
        get() = "${Constants.DEVICE_ID_TAG}:${config.accountId}"

    private val fallbackIdStorageKey: String
        get() = "${Constants.FALLBACK_ID_TAG}:${config.accountId}"

    private val fallbackDeviceID: String?
        get() = StorageHelper.getString(context, fallbackIdStorageKey, null)

    // What the launch reads have stored so far. The first use asks for the reads, if cacheDeviceInfoAsync hasn't.
    private val cachedLaunchValues: LaunchValues
        get() {
            requestLaunchValuesRead()
            return launchValues
        }

    private fun requestLaunchValuesRead() {
        if (!launchValuesRequested.compareAndSet(false, true)) {
            return
        }
        packageRead.request()
        telephonyRead.request()
        windowRead.request()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            appBucketRead.request()
        }
    }

    private fun storeLaunchValues(change: (LaunchValues) -> LaunchValues) {
        synchronized(deviceStateLock) { launchValues = change(launchValues) }
    }

    fun forceNewDeviceID() {
        forceUpdateDeviceId(generateGUID())
    }

    fun forceUpdateCustomCleverTapID(cleverTapID: String?): String {
        if (Utils.validateCTID(cleverTapID)) {
            config.logger.info(config.accountId, "Setting CleverTap ID to custom CleverTap ID : $cleverTapID")
            val id = Constants.CUSTOM_CLEVERTAP_ID_PREFIX + cleverTapID
            forceUpdateDeviceId(id)
            return id
        }
        val fallbackId = generateFallbackDeviceID()
        removeDeviceID()
        val error = recordDeviceError(ValidationError.INVALID_CT_CUSTOM_ID, cleverTapID, fallbackDeviceID)
        config.logger.info(config.accountId, error)
        return fallbackId
    }

    /**
     * Force updates the device ID, with the ID specified.
     *
     * This is used internally by the SDK, there is no need to call this explicitly.
     *
     * @param id The new device ID
     */
    @SuppressLint("CommitPrefEdits")
    fun forceUpdateDeviceId(id: String?) {
        config.logger.verbose(config.accountId, "Force updating the device ID to $id")
        synchronized(deviceIDLock) { StorageHelper.putString(context, deviceIdStorageKey, id) }
    }

    // Event
    open val appLaunchedFields: JSONObject
        get() =
            try {
                val deviceIsMultiUser = googleAdID != null && LoginInfoProvider(context, config).deviceIsMultiUser()
                CTJsonConverter.from(
                    deviceInfo = this,
                    coreMetaData = coreMetaData,
                    enableNetworkInfoReporting = enableNetworkInfoReporting,
                    deviceIsMultiUser = deviceIsMultiUser,
                )
            } catch (t: Throwable) {
                config.logger.verbose(config.accountId, "Failed to construct App Launched event", t)
                JSONObject()
            }

    // The launch values below are null until their background read lands, and then left out of af.
    open val bluetoothVersion: String?
        get() = cachedLaunchValues.bluetoothVersion

    open val build: Int?
        get() = cachedLaunchValues.build

    open val carrier: String?
        get() = cachedLaunchValues.carrier

    open val countryCode: String?
        get() = cachedLaunchValues.countryCode

    /**
     * The SIM country for phone number validation, which reports a number without a leading + as invalid when the
     * country is unknown. So unlike the af fields it can't settle for what is there: if the background telephony read
     * hasn't landed, which only happens right at start up, it reads on the calling thread, as every caller did before.
     * The normalizer asks for it only when a Phone key is pushed.
     */
    fun countryCodeForValidation(): String? {
        val values = cachedLaunchValues
        if (values.telephonyRead) {
            return values.countryCode
        }
        storeLaunchValues(readTelephonyValues())
        return launchValues.countryCode
    }

    open val dpi: Int?
        get() = cachedLaunchValues.windowSize?.localDpi

    open val deviceID: String?
        get() = storedDeviceID() ?: fallbackDeviceID

    open val googleAdID: String?
        get() = synchronized(adIDLock) { googleAdIDValue }

    open val height: Double?
        get() = cachedLaunchValues.windowSize?.height

    // Build constants, no system call.
    open val manufacturer: String?
        get() = Build.MANUFACTURER

    open val appBucket: String?
        get() = cachedLaunchValues.appBucket

    open val model: String?
        get() = Build.MODEL.replace(Build.MANUFACTURER, "")

    /** The device type once a background read has resolved it, else null and the read is asked for. */
    open val deviceType: Int?
        get() {
            val type = resolvedDeviceType()
            if (type == null) {
                deviceTypeRead.request()
            }
            return type
        }

    open val networkType: String?
        get() = catchOrNull("radio") { networkMonitor?.getNetworkTypeString() }

    /**
     * Network values for one af build, from the last background read, so an af build makes no system call for them.
     * Before the first read lands every value is null and left out; init, each resume and turning reporting on already
     * ask for that read. Below Android 7, where NetworkMonitor has no callback to refresh them, each build also asks
     * for a fresh read, so the next build carries it.
     */
    open val networkSnapshot: NetworkSnapshot
        get() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                requestNetworkSnapshotRead()
            }
            return lastNetworkSnapshot ?: NO_NETWORK_SNAPSHOT
        }

    class NetworkSnapshot(
        val wifi: Boolean?,
        val radio: String?,
        val bluetoothEnabled: Boolean?,
        val metered: Boolean?,
        val lowData: Boolean?,
    )

    open val osName: String?
        get() = OS_NAME

    open val osVersion: String?
        get() = Build.VERSION.RELEASE

    open val sdkVersion: Int
        get() = BuildConfig.VERSION_CODE

    val localInAppCount: Int
        get() = localInAppCounter.get()

    fun incrementLocalInAppCount() {
        localInAppCounter.incrementAndGet()
    }

    // Read once, as before. No system call.
    val deviceLocale: String
        get() = deviceLocaleValue

    val locale: String?
        // If locale is set by the client then use that, otherwise fetch it from the device
        get() =
            if (customLocale.isNullOrEmpty()) {
                deviceLocale
            } else {
                customLocale
            }

    /** Returns the pending device validation results and clears them. */
    internal fun drainValidationResults(): List<ValidationResult> {
        val pending = ArrayList(validationResults)
        validationResults.clear()
        return pending
    }

    open val versionName: String?
        get() = cachedLaunchValues.versionName

    open val width: Double?
        get() = cachedLaunchValues.windowSize?.width

    open val isBluetoothEnabled: Boolean?
        @SuppressLint("MissingPermission")
        get() =
            try {
                val hasBluetoothPermission =
                    context.packageManager.checkPermission(Manifest.permission.BLUETOOTH, context.packageName)
                if (hasBluetoothPermission == PackageManager.PERMISSION_GRANTED) {
                    @Suppress("DEPRECATION") BluetoothAdapter.getDefaultAdapter()?.isEnabled
                } else {
                    null
                }
            } catch (e: Throwable) {
                // do nothing since we don't have permissions
                null
            }

    val isErrorDeviceId: Boolean
        get() = deviceID?.startsWith(Constants.ERROR_PROFILE_PREFIX) == true

    open val isLimitAdTrackingEnabled: Boolean
        get() = synchronized(adIDLock) { limitAdTracking }

    open val isWifiConnected: Boolean?
        get() =
            catchOrNull("wifi") {
                when {
                    PackageManager.PERMISSION_GRANTED !=
                        context.checkCallingOrSelfPermission(Manifest.permission.ACCESS_NETWORK_STATE) -> null

                    networkMonitor == null -> null
                    networkMonitor.getNetworkType() == NetworkMonitor.NetworkType.UNDETECTED -> null
                    else -> networkMonitor.isWifiConnected()
                }
            }

    val isLowPowerMode: Boolean?
        get() = deviceState.lowPower

    val thermalLevel: Int?
        get() = deviceState.thermal

    val isDarkMode: Boolean?
        get() = deviceState.darkMode

    val textSize: Double?
        get() = deviceState.textSize

    val isReduceMotion: Boolean?
        get() = deviceState.reduceMotion

    val pushStatus: Int?
        get() = deviceState.pushStatus

    val batteryLevel: Int?
        get() = deviceState.batt

    val isCharging: Boolean?
        get() = deviceState.chg

    val isBoldText: Boolean?
        get() = deviceState.boldText

    val ramTier: Int?
        get() = deviceSpecs.ram

    val cpuCores: Int?
        get() = deviceSpecs.cpu

    val installSource: String?
        get() = deviceSpecs.instSrc

    /** ApplicationExitInfo reason of this process's last death, API 30 and up. Null when there is no record. */
    val lastExitReason: Int?
        get() = deviceSpecs.lastExit?.reason

    val lastExitStatus: Int?
        get() = deviceSpecs.lastExit?.status

    val lastExitImportance: Int?
        get() = deviceSpecs.lastExit?.importance

    /** When that exit happened, in epoch seconds. */
    val lastExitTimestampSeconds: Long?
        get() = deviceSpecs.lastExit?.timestampSeconds

    /** AnrTypes code on the last exit record, API 37 and up. Only set when that exit was an ANR. */
    val lastAnrType: Int?
        get() = deviceSpecs.lastExit?.anr?.type

    /** How long the system waited before declaring the ANR, in milliseconds. */
    val lastAnrTimeoutMs: Long?
        get() = deviceSpecs.lastExit?.anr?.timeoutMs

    val isLastAnrUserPerceptible: Boolean?
        get() = deviceSpecs.lastExit?.anr?.userPerceptible

    private val deviceSpecs: DeviceSpecs
        get() {
            if (!deviceSignalsEnabled) {
                return NO_DEVICE_SPECS
            }
            if (deviceSpecsRequested.compareAndSet(false, true)) {
                activitySpecsRead.request()
                installerRead.request()
            }
            return specs
        }

    private fun storeDeviceSpecs(change: (DeviceSpecs) -> DeviceSpecs) {
        synchronized(deviceStateLock) { specs = change(specs) }
    }

    /**
     * Asks for a fresh read of the device state. Returns at once and the values land in the background, so it is safe
     * on the main thread.
     */
    fun requestDeviceStateRefresh() {
        requestNetworkSnapshotRead()
        if (!deviceSignalsEnabled) {
            return
        }
        synchronized(deviceStateLock) {
            // No resumed activity yet, so take the display values from the app. No system call.
            if (activityConfiguration == null) {
                state = state?.withDisplay(context.resources.configuration)
            }
        }
        powerRead.request()
        batteryRead.request()
        reduceMotionRead.request()
        pushStatusRead.request()
    }

    private fun storeDeviceState(change: (DeviceState) -> DeviceState) {
        synchronized(deviceStateLock) { state = change(currentDeviceState()) }
    }

    // Dropped if a header stored a newer push status during the read.
    private fun readPushStatus() {
        val generation = synchronized(deviceStateLock) { pushStatusGeneration }
        val pushStatus = DeviceState.readPushStatus(context)
        synchronized(deviceStateLock) {
            if (generation == pushStatusGeneration) {
                state = currentDeviceState().withPushStatus(pushStatus)
            }
        }
    }

    /** Stores a resumed activity's display values. No system calls, so safe on the main thread. */
    fun updateDisplayState(activityConfig: Configuration) {
        if (!deviceSignalsEnabled) {
            return
        }
        val copy = Configuration(activityConfig)
        synchronized(deviceStateLock) {
            activityConfiguration = copy
            state = currentDeviceState().withDisplay(copy)
        }
    }

    /** Stores the notification setting the header read for ddnd, so pushStatus matches it without a second read. */
    fun refreshPushStatus(notificationsEnabled: Boolean) {
        if (!deviceSignalsEnabled) {
            return
        }
        val pushStatus = DeviceState.pushStatus(notificationsEnabled)
        synchronized(deviceStateLock) {
            pushStatusGeneration++
            state = currentDeviceState().withPushStatus(pushStatus)
        }
    }

    // Callers hold deviceStateLock. Starts with the display values only, which need no system call.
    private fun currentDeviceState(): DeviceState =
        state ?: DeviceState.displayOnly(activityConfiguration ?: context.resources.configuration).also { state = it }

    /** What is known now. Never reads or waits, so values not read yet are null and left out of af. */
    val deviceState: DeviceState
        get() {
            if (!deviceSignalsEnabled) {
                return NO_DEVICE_STATE
            }
            state?.let {
                return it
            }
            requestDeviceStateRefresh()
            return synchronized(deviceStateLock) { currentDeviceState() }
        }

    fun enableDeviceNetworkInfoReporting(value: Boolean) {
        enableNetworkInfoReporting = value
        requestNetworkSnapshotRead()
        StorageHelper.putBoolean(
            context = context,
            accountId = config.accountId,
            key = Constants.NETWORK_INFO,
            value = enableNetworkInfoReporting,
        )
        config.logger.verbose(
            config.accountId,
            "Device Network Information reporting set to $enableNetworkInfoReporting",
        )
    }

    open val attributionID: String?
        get() = deviceID

    // Starts the device reads (model, screen size, carrier, …) so their values are there by the first af build.
    // Device-id resolution itself now happens in CleverTapFactory's device-id barrier via
    // initDeviceID(), not here (SDK-6254).
    open fun cacheDeviceInfoAsync() {
        config.logger.verbose(asyncDeviceIdTag, "DeviceInfo() called")
        // None of these waits. The reads run in the background and store their own results.
        requestLaunchValuesRead()
        deviceType
        try {
            deviceReadExecutor.execute { localInAppCounter }
        } catch (t: Throwable) {
            // Loaded on first use instead.
            config.logger.verbose(config.accountId, "Unable to load the local in-app count in the background", t)
        }
        requestDeviceStateRefresh()
        deviceSpecs
    }

    fun setCurrentUserOptOutStateFromStorage() {
        val key = optOutKey()
        if (key == null) {
            config.logger.verbose(
                config.accountId,
                "Unable to set current user OptOut state from storage: storage key is null",
            )
            return
        }
        val storedOptOut = StorageHelper.getBooleanFromPrefs(context, config.accountId, key)
        coreMetaData.isCurrentUserOptedOut = storedOptOut
        config.logger.verbose(
            config.accountId,
            "Set current user OptOut state from storage to: $storedOptOut for key: $key",
        )
    }

    fun saveOptOutState(userOptOut: Boolean) {
        // persist the new optOut state
        val key = optOutKey()
        if (key == null) {
            config.logger.verbose(config.accountId, "Unable to persist user OptOut state, storage key is null")
            return
        }
        StorageHelper.putBoolean(context = context, accountId = config.accountId, key = key, value = userOptOut)
        config.logger.verbose(config.accountId, "Set current user OptOut state to: $userOptOut")
    }

    fun setSystemEventsAllowedStateFromStorage() {
        val key = allowedSystemEventsKey()
        if (key == null) {
            config.logger.verbose(
                config.accountId,
                "Unable to set current user allowed system events and communications flag from storage: storage key is null",
            )
            return
        }
        val storedAllowedSystemEvents = StorageHelper.getBooleanFromPrefs(context, config.accountId, key)
        coreMetaData.enabledSystemEvents = storedAllowedSystemEvents
        config.logger.verbose(
            config.accountId,
            "Set current user allowed system events and communications flag state from storage to: $storedAllowedSystemEvents for key: $key",
        )
    }

    fun saveAllowedSystemEventsState(allowedSystemEvents: Boolean) {
        val key = allowedSystemEventsKey()
        if (key == null) {
            config.logger.verbose(
                config.accountId,
                "Unable to persist user allowed system events and communications flag state, storage key is null",
            )
            return
        }
        StorageHelper.putBoolean(
            context = context,
            accountId = config.accountId,
            key = key,
            value = allowedSystemEvents,
        )
        config.logger.verbose(
            config.accountId,
            "Set current user allowed system events and communications flag state to: $allowedSystemEvents",
        )
    }

    private fun optOutKey(): String? = deviceID?.let { "OptOut:$it" }

    private fun allowedSystemEventsKey(): String? = deviceID?.let { "allowSystemEvents:$it" }

    fun setDeviceNetworkInfoReportingFromStorage() {
        val enabled = StorageHelper.getBooleanFromPrefs(context, config.accountId, Constants.NETWORK_INFO)
        config.logger.verbose(config.accountId, "Setting device network info reporting state from storage to $enabled")
        enableNetworkInfoReporting = enabled
        requestNetworkSnapshotRead()
    }

    // Skipped while reporting is off, so it is also asked for when reporting turns on.
    private fun requestNetworkSnapshotRead() {
        if (enableNetworkInfoReporting) {
            networkSnapshotRead.request()
        }
    }

    private fun readNetworkSnapshot() {
        lastNetworkSnapshot =
            NetworkSnapshot(
                wifi = isWifiConnected,
                radio = networkType,
                bluetoothEnabled = isBluetoothEnabled,
                metered = readIfDeviceSignalsEnabled("metered network") { DeviceState.readMetered(context) },
                lowData = readIfDeviceSignalsEnabled("data saver") { DeviceState.readDataSaver(context) },
            )
    }

    private fun <T> readIfDeviceSignalsEnabled(name: String, read: () -> T?): T? =
        if (deviceSignalsEnabled) {
            catchOrNull(name, read)
        } else {
            null
        }

    private fun storedDeviceID(): String? {
        val stored = StorageHelper.getString(context, deviceIdStorageKey, null)
        return if (config.isDefaultInstance) {
            stored ?: StorageHelper.getString(context, Constants.DEVICE_ID_TAG, null)
        } else {
            stored
        }
    }

    @Synchronized
    private fun fetchGoogleAdID() {
        config.logger.verbose(asyncDeviceIdTag, "fetchGoogleAdID() called!")
        if (googleAdID != null || adIdRun) {
            return
        }
        var advertisingID: String? = null
        try {
            adIdRun = true
            val adIdClient = Class.forName("com.google.android.gms.ads.identifier.AdvertisingIdClient")
            val getAdInfo: Method = adIdClient.getMethod("getAdvertisingIdInfo", Context::class.java)
            // A null adInfo fails here and is caught below, as in Java.
            val adInfo = checkNotNull(getAdInfo.invoke(null, context)) { "advertising id info is null" }
            val isLimitAdTracking = adInfo.javaClass.getMethod("isLimitAdTrackingEnabled")
            val limitedAdTracking = isLimitAdTracking.invoke(adInfo) as Boolean?
            synchronized(adIDLock) {
                limitAdTracking = limitedAdTracking == true
                config.logger.verbose(asyncDeviceIdTag, "limitAdTracking = $limitAdTracking")
                if (limitAdTracking) {
                    config.logger.debug(
                        config.accountId,
                        "Device user has opted out of sharing Advertising ID, falling back to random UUID for CleverTap ID generation",
                    )
                    return
                }
            }
            val getAdId = adInfo.javaClass.getMethod("getId")
            advertisingID = getAdId.invoke(adInfo) as String?
        } catch (t: Throwable) {
            val cause = t.cause
            if (cause != null) {
                config.logger.verbose(config.accountId, "Failed to get Advertising ID: $t$cause")
            } else {
                config.logger.verbose(config.accountId, "Failed to get Advertising ID: $t")
            }
        }
        if (advertisingID != null && advertisingID.trim { it <= ' ' }.length > 2) {
            synchronized(adIDLock) {
                if (advertisingID.contains("00000000")) {
                    // Device has opted out of sharing Google Advertising ID
                    config.logger.debug(
                        config.accountId,
                        "Device user has opted out of sharing Advertising ID, falling back to random UUID for CleverTap ID generation",
                    )
                    return
                }
                googleAdIDValue = advertisingID.replace("-", "")
            }
        }

        config.logger.verbose(asyncDeviceIdTag, "fetchGoogleAdID() done executing!")
    }

    @Synchronized
    private fun generateDeviceID(): String {
        config.logger.verbose(asyncDeviceIdTag, "generateDeviceID() called!")
        val generatedDeviceID =
            googleAdID?.let { Constants.GUID_PREFIX_GOOGLE_AD_ID + it } ?: synchronized(deviceIDLock) { generateGUID() }
        forceUpdateDeviceId(generatedDeviceID)
        config.logger.verbose(asyncDeviceIdTag, "generateDeviceID() done executing!")
        return generatedDeviceID
    }

    private fun generateGUID(): String = GUID_PREFIX + UUID.randomUUID().toString().replace("-", "")

    fun initDeviceID(cleverTapID: String?): String {
        config.logger.verbose(asyncDeviceIdTag, "Called initDeviceID()")
        // Show logging as per Manifest flag
        if (config.enableCustomCleverTapId) {
            if (cleverTapID == null) {
                config.logger.info(recordDeviceError(ValidationError.USE_CUSTOM_ID_FALLBACK))
            }
        } else if (cleverTapID != null) {
            config.logger.info(recordDeviceError(ValidationError.USE_CUSTOM_ID_MISSING_IN_MANIFEST))
        }

        config.logger.verbose(asyncDeviceIdTag, "Calling _getDeviceID")
        val deviceID = storedDeviceID()
        config.logger.verbose(asyncDeviceIdTag, "Called _getDeviceID")
        if (deviceID != null && deviceID.trim { it <= ' ' }.length > 2) {
            config.logger.verbose(config.accountId, "CleverTap ID already present for profile")
            if (cleverTapID != null) {
                val error = recordDeviceError(ValidationError.UNABLE_TO_SET_CT_CUSTOM_ID, deviceID, cleverTapID)
                config.logger.info(config.accountId, error)
            }
            return deviceID
        }

        if (config.enableCustomCleverTapId) {
            return forceUpdateCustomCleverTapID(cleverTapID)
        }

        if (!config.isUseGoogleAdId) {
            config.logger.verbose(asyncDeviceIdTag, "Calling generateDeviceID()")
            val genId = generateDeviceID()
            config.logger.verbose(asyncDeviceIdTag, "Called generateDeviceID()")
            return genId
        }

        // fetch the googleAdID to generate GUID
        // has to be called on background thread
        fetchGoogleAdID()
        val genId = generateDeviceID()

        config.logger.verbose(asyncDeviceIdTag, "initDeviceID() done executing!")
        return genId
    }

    private fun recordDeviceError(error: ValidationError, vararg varargs: String?): String {
        // Null entries flow through unchanged, as they did from Java.
        @Suppress("UNCHECKED_CAST")
        val validationResult = ValidationResultFactory.create(error, *(varargs as Array<String>))
        validationResults.add(validationResult)
        // ValidationResultFactory always sets the description.
        return validationResult.errorDesc.orEmpty()
    }

    private fun removeDeviceID() {
        StorageHelper.remove(context, deviceIdStorageKey)
    }

    @Synchronized
    private fun generateFallbackDeviceID(): String =
        fallbackDeviceID
            ?: synchronized(deviceIDLock) {
                val newFallbackDeviceID = Constants.ERROR_PROFILE_PREFIX + UUID.randomUUID().toString().replace("-", "")
                updateFallbackID(newFallbackDeviceID)
                newFallbackDeviceID
            }

    private fun updateFallbackID(fallbackId: String) {
        config.logger.verbose(config.accountId, "Updating the fallback id - $fallbackId")
        StorageHelper.putString(context, fallbackIdStorageKey, fallbackId)
    }

    @RestrictTo(Scope.LIBRARY_GROUP)
    companion object {

        private const val TAG = "DeviceInfo"

        private const val STANDBY_BUCKET_ACTIVE = "active"
        private const val STANDBY_BUCKET_FREQUENT = "frequent"
        private const val STANDBY_BUCKET_RARE = "rare"
        private const val STANDBY_BUCKET_RESTRICTED = "restricted"
        private const val STANDBY_BUCKET_WORKING_SET = "working_set"

        private const val GUID_PREFIX = "__"

        private const val OS_NAME = "Android"

        /** Device is a smart phone */
        const val SMART_PHONE: Int = 1

        /** Device is a tablet */
        const val TABLET: Int = 2

        /** Device is a television */
        const val TV: Int = 3

        /** Device type is not known */
        const val UNKNOWN: Int = 0

        /** Initial state of device type before determining */
        const val NULL: Int = -1

        /** Device type resolved once per app run by [getDeviceType]. */
        @Volatile @DeviceType private var cachedDeviceType: Int = NULL

        // Sent while the device signals are off: every value null, so each is left out of af.
        private val NO_DEVICE_STATE =
            DeviceState(
                lowPower = null,
                thermal = null,
                darkMode = null,
                textSize = null,
                reduceMotion = null,
                pushStatus = null,
                batt = null,
                chg = null,
                boldText = null,
            )

        private val NO_DEVICE_SPECS = DeviceSpecs(ram = null, cpu = null, instSrc = null)

        private val NO_NETWORK_SNAPSHOT =
            NetworkSnapshot(wifi = null, radio = null, bluetoothEnabled = null, metered = null, lowData = null)

        /** The device type once [getDeviceType] has resolved it in this process, else null. Never reads. */
        private fun resolvedDeviceType(): Int? = cachedDeviceType.takeIf { it != NULL }

        /**
         * Returns the integer identifier for the default app icon.
         *
         * @param context The Android context
         * @return The integer identifier for the image resource
         */
        @JvmStatic // Signed Call links `invokestatic DeviceInfo.getAppIconAsIntId`
        fun getAppIconAsIntId(context: Context): Int = context.applicationInfo.icon

        /**
         * Determines if a device is tablet, smart phone or TV
         *
         * @param context context
         * @return one of the possible value of [DeviceType]
         */
        @JvmStatic // was `public static` in Java (cross-SDK consumers link the static form)
        @DeviceType
        fun getDeviceType(context: Context?): Int {
            if (cachedDeviceType != NULL) {
                return cachedDeviceType
            }
            try {
                // A null context / service fails here and is handled below, as in Java.
                val uiModeManager =
                    checkNotNull(checkNotNull(context).getSystemService(Context.UI_MODE_SERVICE) as UiModeManager?)
                if (uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) {
                    cachedDeviceType = TV
                    return cachedDeviceType
                }
            } catch (e: Exception) {
                // uiModeManager or context is null
                Logger.d(TAG, "Failed to decide whether device is a TV!", e)
            }

            cachedDeviceType =
                try {
                    if (checkNotNull(context).resources.getBoolean(R.bool.ctIsTablet)) {
                        TABLET
                    } else {
                        SMART_PHONE
                    }
                } catch (e: Exception) {
                    // resource not found or context is null
                    Logger.d(TAG, "Failed to decide whether device is a smart phone or tablet!", e)
                    UNKNOWN
                }
            return cachedDeviceType
        }
    }
}

/**
 * Rounds to two decimal places with Java's `Math.round`, as the 8.x Java code did: NaN (width and density 0) becomes 0.
 * `roundToLong()` would throw on NaN and break every device-info read (SDK-6447).
 */
@RestrictTo(Scope.LIBRARY_GROUP) internal fun toTwoPlaces(n: Double): Double = Math.round(n * 100) / 100.0
