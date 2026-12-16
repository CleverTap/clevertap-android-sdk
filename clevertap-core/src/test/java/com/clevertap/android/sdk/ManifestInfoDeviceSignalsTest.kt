package com.clevertap.android.sdk

import android.os.Bundle
import com.clevertap.android.shared.test.BaseTestCase
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ManifestInfoDeviceSignalsTest : BaseTestCase() {

    @After
    fun clearManifestInfo() {
        ManifestInfo.clearPreloadedManifestInfo()
    }

    private fun setMetaData(metaData: Bundle) {
        val packageInfo = shadowOf(appCtx.packageManager).getInternalMutablePackageInfo(appCtx.packageName)
        checkNotNull(packageInfo.applicationInfo).metaData = metaData
        ManifestInfo.clearPreloadedManifestInfo()
    }

    @Test
    fun `device signals are on when the manifest does not set the flag`() {
        setMetaData(Bundle())

        assertFalse(ManifestInfo.getInstance(appCtx).isDeviceSignalsDisabled)
    }

    @Test
    fun `CLEVERTAP_DISABLE_DEVICE_SIGNALS set to 1 turns the device signals off`() {
        setMetaData(Bundle().apply { putString("CLEVERTAP_DISABLE_DEVICE_SIGNALS", "1") })

        assertTrue(ManifestInfo.getInstance(appCtx).isDeviceSignalsDisabled)
    }

    @Test
    fun `any other value leaves the device signals on`() {
        setMetaData(Bundle().apply { putString("CLEVERTAP_DISABLE_DEVICE_SIGNALS", "0") })

        assertFalse(ManifestInfo.getInstance(appCtx).isDeviceSignalsDisabled)
    }
}
