package com.clevertap.android.sdk

import android.os.Bundle
import com.clevertap.android.shared.test.BaseTestCase
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows

/** SDK-6397: an app without a default account creates its accounts in code, after the first screen resumed. */
class CleverTapAPIActivityResumeTest : BaseTestCase() {

    @Before
    override fun setUp() {
        super.setUp()
        removeDefaultAccountFromManifest()
        CleverTapAPI.setInstances(null)
        CoreMetaData.setCurrentActivity(null)
        CoreMetaData.setAppForeground(false)
        CoreMetaData.setActivityCount(0)
        CoreMetaData.setInitialAppEnteredForegroundTime(0)
    }

    /** The shared test manifest has a default account. This bug only exists for apps that have none. */
    private fun removeDefaultAccountFromManifest() {
        val packageInfo =
            Shadows.shadowOf(application.packageManager).getInternalMutablePackageInfo(application.packageName)
        packageInfo.applicationInfo?.metaData = Bundle()
        application.applicationInfo.metaData = Bundle()
        ManifestInfo.clearPreloadedManifestInfo()
        CleverTapAPI.defaultConfig = null
    }

    /** Puts a default account back, like an app that has the account ID and token in its manifest. */
    private fun addDefaultAccountToManifest() {
        val metaData =
            Bundle().apply {
                putString("CLEVERTAP_ACCOUNT_ID", "defaultAcc")
                putString("CLEVERTAP_TOKEN", "defaultToken")
            }
        val packageInfo =
            Shadows.shadowOf(application.packageManager).getInternalMutablePackageInfo(application.packageName)
        packageInfo.applicationInfo?.metaData = metaData
        application.applicationInfo.metaData = metaData
        ManifestInfo.clearPreloadedManifestInfo()
        CleverTapAPI.defaultConfig = null
    }

    @After
    fun tearDown() {
        ManifestInfo.clearPreloadedManifestInfo()
        CleverTapAPI.defaultConfig = null
        CleverTapAPI.setInstances(null)
        CoreMetaData.setCurrentActivity(null)
        CoreMetaData.setAppForeground(false)
        CoreMetaData.setActivityCount(0)
        CoreMetaData.setInitialAppEnteredForegroundTime(0)
    }

    @Test
    fun test_onActivityResumed_whenNoInstanceExists_rememberCurrentActivity() {
        val activity = activityController.create().resume().get()

        CleverTapAPI.onActivityResumed(activity)

        assertSame(activity, CoreMetaData.getCurrentActivity())
    }

    @Test
    fun test_instanceWithConfig_whenScreenResumedBeforeInstanceExisted_runsActivityResumedStep() {
        val activity = activityController.create().resume().get()
        CleverTapAPI.onActivityResumed(activity) // no instance yet, like Flutter/RN without default account

        val instance = CleverTapAPI.instanceWithConfig(application, cleverTapInstanceConfig)!!

        // activityResumed() is what fires App Launched
        assertTrue(instance.coreState.coreMetaData.isAppLaunchPushed)
    }

    @Test
    fun test_instanceWithConfig_whenNoScreenResumed_doesNotRunActivityResumedStep() {
        val instance = CleverTapAPI.instanceWithConfig(application, cleverTapInstanceConfig)!!

        assertFalse(instance.coreState.coreMetaData.isAppLaunchPushed)
        assertNull(CoreMetaData.getCurrentActivity())
    }

    @Test
    fun test_instanceWithConfig_whenAppIsInBackground_doesNotRunActivityResumedStep() {
        val activity = activityController.create().resume().get()
        CleverTapAPI.onActivityResumed(activity)
        CoreMetaData.setAppForeground(false) // user left the app before the account was created

        val instance = CleverTapAPI.instanceWithConfig(application, cleverTapInstanceConfig)!!

        assertFalse(instance.coreState.coreMetaData.isAppLaunchPushed)
    }

    @Test
    fun test_instanceWithConfig_whenInstanceAlreadyExists_doesNotRunActivityResumedStepAgain() {
        val activity = activityController.create().resume().get()
        CleverTapAPI.onActivityResumed(activity)
        val instance = CleverTapAPI.instanceWithConfig(application, cleverTapInstanceConfig)!!
        assertTrue(instance.coreState.coreMetaData.isAppLaunchPushed)
        instance.coreState.coreMetaData.isAppLaunchPushed = false // so a second run would be visible

        val sameInstance = CleverTapAPI.instanceWithConfig(application, cleverTapInstanceConfig)!!

        assertSame(instance, sameInstance)
        assertFalse(sameInstance.coreState.coreMetaData.isAppLaunchPushed)
    }

    @Test
    fun test_instanceWithConfig_whenTwoAccountsCreatedAfterScreenResumed_bothRunActivityResumedStep() {
        val activity = activityController.create().resume().get()
        CleverTapAPI.onActivityResumed(activity)
        val configB = CleverTapInstanceConfig.createInstance(application, "accountB", "tokenB")

        val instanceA = CleverTapAPI.instanceWithConfig(application, cleverTapInstanceConfig)!!
        val instanceB = CleverTapAPI.instanceWithConfig(application, configB)!!

        assertTrue(instanceA.coreState.coreMetaData.isAppLaunchPushed)
        assertTrue(instanceB.coreState.coreMetaData.isAppLaunchPushed)
    }

    @Test
    fun test_onActivityResumed_whenAppHasDefaultAccount_createsOneInstanceAndSendsAppLaunched() {
        addDefaultAccountToManifest()

        val activity = activityController.create().resume().get()

        CleverTapAPI.onActivityResumed(activity)

        val instances = CleverTapAPI.getInstances()
        assertEquals(1, instances.size)
        assertTrue(instances.values.first().coreState.coreMetaData.isAppLaunchPushed)
    }

    @Test
    fun test_instanceWithConfig_whenAppWentToBackgroundBeforeInstanceExisted_doesNotRunActivityResumedStep() {
        val activity = activityController.create().resume().get()
        CleverTapAPI.onActivityResumed(activity)
        CleverTapAPI.onActivityPaused() // Home pressed, no instance exists yet

        val instance = CleverTapAPI.instanceWithConfig(application, cleverTapInstanceConfig)!!

        assertFalse(instance.coreState.coreMetaData.isAppLaunchPushed)
    }

    @Test
    fun test_onActivityResumed_whenNoInstanceExists_savesFirstForegroundTime() {
        val activity = activityController.create().resume().get()

        CleverTapAPI.onActivityResumed(activity)

        assertTrue(CoreMetaData.getInitialAppEnteredForegroundTime() > 0)
    }

    @Test
    fun test_instanceWithConfig_whenScreenResumedBeforeInstanceExisted_sendsFreshLaunchFlag() {
        val activity = activityController.create().resume().get()
        CleverTapAPI.onActivityResumed(activity)

        val instance = CleverTapAPI.instanceWithConfig(application, cleverTapInstanceConfig)!!

        assertTrue(instance.coreState.coreMetaData.isFreshAppLaunch)
    }

    @Test
    fun test_instanceWithConfig_whenNoScreenResumed_doesNotSendFreshLaunchFlag() {
        val instance = CleverTapAPI.instanceWithConfig(application, cleverTapInstanceConfig)!!

        assertFalse(instance.coreState.coreMetaData.isFreshAppLaunch)
    }
}
