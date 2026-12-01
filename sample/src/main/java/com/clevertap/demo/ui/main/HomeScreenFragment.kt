package com.clevertap.demo.ui.main

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ExpandableListView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.clevertap.android.geofence.CTGeofenceAPI
import com.clevertap.android.geofence.CTGeofenceSettings
import com.clevertap.android.geofence.interfaces.CTGeofenceEventsListener
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.demo.BuildConfig
import com.clevertap.demo.HomeScreenActivity
import com.clevertap.demo.MyApplication
import com.clevertap.demo.R
import com.clevertap.demo.ViewModelFactory
import com.clevertap.demo.WebViewActivity
import com.clevertap.demo.action
import com.clevertap.demo.snack
import com.clevertap.demo.ui.inbox.CustomInboxComposeActivity
import org.json.JSONObject

private const val TAG = "HomeScreenFragment"
private const val PERMISSIONS_REQUEST_CODE = 34

data class HomeScreenFragmentBinding(
    val expandableListView: ExpandableListView,
    val root: CoordinatorLayout,
)

class HomeScreenFragment : Fragment() {

    private val viewModel by viewModels<HomeScreenViewModel> { ViewModelFactory(MyApplication.ctInstance) }

    companion object {
        fun newInstance() = HomeScreenFragment()
    }

    private lateinit var listItemBinding: HomeScreenFragmentBinding

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = LayoutInflater.from(context).inflate(R.layout.home_screen_fragment, container, false)
        listItemBinding =
            HomeScreenFragmentBinding(
                expandableListView = view.findViewById(R.id.expandableListView),
                root = view.findViewById(R.id.home_root),
            )

        listItemBinding.expandableListView.isNestedScrollingEnabled = true
        applySystemBarsInsets(listItemBinding.expandableListView)

        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupListAdapter()
        val cleverTapInstance = (activity as? HomeScreenActivity)?.cleverTapDefaultInstance
        val context = activity?.applicationContext!!

        viewModel.clickCommand.observe(viewLifecycleOwner) { commandPosition ->
            when (commandPosition) {
                "7-0" -> startActivity(Intent(activity, WebViewActivity::class.java))
                "8-0" -> { // init Geofence API
                    when {
                        // proceed only if cleverTap instance is not null
                        cleverTapInstance == null -> println("cleverTapInstance is null")
                        !checkPermissions() -> requestPermissions()
                        else -> initCTGeofenceApi(cleverTapInstance)
                    }
                }

                "8-1" -> { // trigger location
                    try {
                        CTGeofenceAPI.getInstance(context).triggerLocation()
                    } catch (e: IllegalStateException) {
                        // geofence not initialized
                        e.printStackTrace()
                        // init geofence
                        initCTGeofenceApi(cleverTapInstance!!)
                    }
                }

                "8-2" -> CTGeofenceAPI.getInstance(context).deactivate() // deactivate geofence
                "3-16" ->
                    startActivity(Intent(activity, CustomInboxComposeActivity::class.java)) // Launch Compose Inbox
                // LIVE UPDATES section (group 19)
                "19-0" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.DEFAULT,
                    ) // baseline progress tracker
                "19-1" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.ACTIONS,
                    ) // tap deep link + action buttons
                "19-2" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.COUNTDOWN,
                    ) // countdown chip + promotion
                "19-3" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.NON_PROMOTED,
                    ) // promotion off
                "19-4" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.ICONS,
                    ) // start/end icons + styled-by-progress
                "19-5" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.PLAIN_BAR,
                    ) // plain determinate bar (no segments)
                "19-6" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.PLAIN_BAR_ICONS,
                    ) // plain bar + start/end icons
                "19-7" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.INDETERMINATE,
                    ) // indeterminate bar
                "19-8" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.INDETERMINATE_ICONS,
                    ) // indeterminate bar + start/end icons
                "19-9" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.UNEQUAL_SEGMENTS,
                    ) // unequal segments 10/80/10
                "19-10" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.PROGRESS_ON_TRACK,
                    ) // tracker on track + styled by progress
                "19-11" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.PROGRESS_NO_TRACKER,
                    ) // fade-only progress (no tracker)
                "19-12" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.THEME_COLORS,
                    ) // light/dark: default + white + black colors
                "19-13" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.EDGE_POINTS,
                    ) // points at 0/100: ends hidden on every tier
                "19-14" ->
                    com.clevertap.demo.ProgressLiveUpdateDemo.start(
                        context,
                        com.clevertap.demo.ProgressLiveUpdateDemo.Variant.EDGE_POINTS_CONTROL,
                    ) // points at 5/95: all 4 dots
                "19-15" ->
                    com.clevertap.demo.CustomLiveUpdateDemo.start(context) // custom-factory (Mode A) Live Update demo
                "19-16" ->
                    startActivity(
                        Intent(activity, com.clevertap.demo.LiveUpdatePayloadActivity::class.java),
                    ) // QA: paste a full payload, sent like a real FCM push
                HomeScreenModel.localPushCommand -> openLocalPushTester()
            }
        }

        viewModel.showCustomEventDialog.observe(viewLifecycleOwner) { show ->
            if (show == true) {
                showCustomEventDialog()
                viewModel.resetShowCustomEventDialog()
            }
        }
    }

    private fun showCustomEventDialog() {
        val ctx = requireContext()
        val padding = (16 * resources.displayMetrics.density).toInt()

        val layout =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(padding, padding, padding, 0)
            }

        val eventNameInput =
            EditText(ctx).apply {
                hint = "Event Name"
                setSingleLine()
            }

        val propertiesInput =
            EditText(ctx).apply {
                hint = "Properties (key1:value1, key2:value2)"
                setSingleLine()
            }

        layout.addView(eventNameInput)
        layout.addView(propertiesInput)

        AlertDialog.Builder(ctx)
            .setTitle("Push Custom Event")
            .setView(layout)
            .setPositiveButton("Push") { _, _ ->
                val eventName = eventNameInput.text.toString().trim()
                if (eventName.isEmpty()) {
                    Toast.makeText(ctx, "Event name cannot be empty", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val propertiesText = propertiesInput.text.toString().trim()
                val properties = parseProperties(propertiesText)
                viewModel.pushCustomEvent(eventName, properties)
                Toast.makeText(ctx, "Event '$eventName' pushed", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun parseProperties(text: String): Map<String, Any>? {
        if (text.isEmpty()) return null
        val map = mutableMapOf<String, Any>()
        text.split(",").forEach { pair ->
            val trimmed = pair.trim()
            val colonIndex = trimmed.indexOf(':')
            if (colonIndex > 0) {
                val key = trimmed.substring(0, colonIndex).trim()
                val value = trimmed.substring(colonIndex + 1).trim()
                if (key.isNotEmpty()) {
                    map[key] = value
                }
            }
        }
        return map.ifEmpty { null }
    }

    /**
     * LocalPushActivity lives in the debug source set, so `main` cannot name the class directly. Launching it by name
     * keeps this compiling in every build type, and a build without it just says so.
     */
    private fun openLocalPushTester() {
        val intent = Intent().setClassName(requireContext(), "com.clevertap.demo.LocalPushActivity")

        if (intent.resolveActivity(requireContext().packageManager) != null) {
            startActivity(intent)
        } else {
            Toast.makeText(requireContext(), "Local push tester is debug-only", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupListAdapter() {
        listItemBinding.expandableListView.setAdapter(
            HomeScreenListAdapter(viewModel, HomeScreenModel.listData.keys.toList(), HomeScreenModel.listData),
        )
    }

    private fun initCTGeofenceApi(cleverTapInstance: CleverTapAPI) {
        val context = requireContext()

        CTGeofenceAPI.getInstance(context).apply {
            init(
                CTGeofenceSettings.Builder()
                    .enableBackgroundLocationUpdates(true)
                    .setLogLevel(com.clevertap.android.geofence.Logger.DEBUG)
                    .setLocationAccuracy(CTGeofenceSettings.ACCURACY_HIGH)
                    .setLocationFetchMode(CTGeofenceSettings.FETCH_CURRENT_LOCATION_PERIODIC)
                    .setGeofenceMonitoringCount(99)
                    .setInterval(3600000) // 1 hour
                    .setFastestInterval(1800000) // 30 minutes
                    .setSmallestDisplacement(1000f) // 1 km
                    .setGeofenceNotificationResponsiveness(300000) // 5 minute
                    .build(),
                cleverTapInstance,
            )
            setOnGeofenceApiInitializedListener {
                Toast.makeText(context, "Geofence API initialized", Toast.LENGTH_SHORT).show()
            }
            setCtGeofenceEventsListener(
                object : CTGeofenceEventsListener {
                    override fun onGeofenceEnteredEvent(jsonObject: JSONObject) {
                        Toast.makeText(context, "Geofence Entered", Toast.LENGTH_SHORT).show()
                    }

                    override fun onGeofenceExitedEvent(jsonObject: JSONObject) {
                        Toast.makeText(context, "Geofence Exited", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            setCtLocationUpdatesListener { Toast.makeText(context, "Location updated", Toast.LENGTH_SHORT).show() }
        }
    }

    /** Return the current state of the permissions needed. */
    private fun checkPermissions(): Boolean {
        val applicationContext = activity?.applicationContext!!
        val fineLocationPermissionState = ContextCompat.checkSelfPermission(applicationContext, ACCESS_FINE_LOCATION)

        val backgroundLocationPermissionState =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ContextCompat.checkSelfPermission(applicationContext, ACCESS_BACKGROUND_LOCATION)
            else PackageManager.PERMISSION_GRANTED

        return fineLocationPermissionState == PackageManager.PERMISSION_GRANTED &&
            backgroundLocationPermissionState == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("InlinedApi")
    private fun requestPermissions() {
        val applicationContext = activity?.applicationContext!!

        val permissionAccessFineLocationApproved =
            (ActivityCompat.checkSelfPermission(
                applicationContext,
                ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED)

        val backgroundLocationPermissionApproved =
            (ActivityCompat.checkSelfPermission(
                applicationContext,
                ACCESS_BACKGROUND_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED)

        val shouldProvideRationale = permissionAccessFineLocationApproved && backgroundLocationPermissionApproved

        // Provide an additional rationale to the user. This would happen if the user denied the
        // request previously, but didn't check the "Don't ask again" checkbox.
        if (shouldProvideRationale) {
            listItemBinding.root.snack(R.string.permission_rationale) {
                action(R.string.ok) {
                    requestPermissions(
                        arrayOf(ACCESS_FINE_LOCATION, ACCESS_BACKGROUND_LOCATION),
                        PERMISSIONS_REQUEST_CODE,
                    )
                }
            }
        } else {
            // Request permission. It's possible this can be auto answered if device policy
            // sets the permission in a given state or the user denied the permission
            // previously and checked "Never ask again".
            requestPermissions(
                arrayOf(ACCESS_FINE_LOCATION, ACCESS_BACKGROUND_LOCATION),
                PERMISSIONS_REQUEST_CODE,
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == PERMISSIONS_REQUEST_CODE) {
            when {
                grantResults.isEmpty() -> println("user permission interaction was interrupted")
                grantResults[0] == PERMISSION_GRANTED && grantResults[1] == PERMISSION_GRANTED ->
                    initCTGeofenceApi((activity as? HomeScreenActivity)?.cleverTapDefaultInstance!!)
                else -> {
                    listItemBinding.root.snack(R.string.permission_denied_explanation) {
                        action(R.string.settings) {
                            startActivity(
                                Intent().apply {
                                    action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                                    data = Uri.fromParts("package", BuildConfig.APPLICATION_ID, null)
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun applySystemBarsInsets(view: ExpandableListView) {
        view.clipToPadding = false
        ViewCompat.setOnApplyWindowInsetsListener(view) { v: View, insets: WindowInsetsCompat ->
            val bars: Insets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, 0, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }
}
