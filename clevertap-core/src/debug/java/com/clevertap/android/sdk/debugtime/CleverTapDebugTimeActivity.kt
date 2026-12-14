package com.clevertap.android.sdk.debugtime

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Debug-only, no UI. Handles `clevertap-debug://time/<command>?<params>` (see [DebugTimeCommand]), shows the result as
 * a Toast, logs it under the "CleverTapDebugTime" tag, and closes.
 *
 * It runs in its own task and closes before it is shown, so it doesn't bring a backgrounded app to the front, and it
 * never starts or resumes (no CleverTap screen tracking).
 *
 * From Appium: driver.executeScript("mobile: deepLink", {url: "clevertap-debug://time/shift?min=30", package: "<app
 * id>"}). From adb: adb shell am start -a android.intent.action.VIEW -d "clevertap-debug://time/shift?min=30" <app id>
 */
internal class CleverTapDebugTimeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        val link = intent?.data
        // CleverTap records the launch link of every Activity as a deep-link page event. Clear it before
        // super.onCreate() runs the lifecycle callbacks, so a control link is not sent as analytics.
        intent = Intent()
        super.onCreate(savedInstanceState)

        val message =
            DebugTime.handle(
                context = applicationContext,
                name = link?.pathSegments?.firstOrNull(),
                param = { key -> link?.getQueryParameter(key) },
            )
        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
        finish()
    }
}
