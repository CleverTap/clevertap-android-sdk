package com.clevertap.android.sdk.inapp.fragment

import android.content.res.Configuration
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.FragmentActivity

/** An Activity on an AppCompat theme, like the screens of the apps that show Header and Footer in-apps. */
class AppCompatTestActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(androidx.appcompat.R.style.Theme_AppCompat_Light)
        super.onCreate(savedInstanceState)
    }
}

/** A host screen with the platform theme. Used where Robolectric cannot copy an AppCompat theme. */
class PlainTestActivity : FragmentActivity()

/** Sets the system font scale the Activity sees, like a user who changed the font size in the settings. */
fun FragmentActivity.applyFontScale(fontScale: Float) {
    val configuration = Configuration(resources.configuration).apply { this.fontScale = fontScale }
    @Suppress("DEPRECATION") resources.updateConfiguration(configuration, resources.displayMetrics)
}
