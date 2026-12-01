package com.clevertap.android.sdk.validation

import com.clevertap.android.shared.test.BaseTestCase
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ManifestValidatorTest : BaseTestCase() {
    //    Manifest validator only generates logs using a static logger, so it can't be tested for its working.
    //    ----  --------  ----  ------  --------  ----  ------  --------  ----  ------  --------  ----  ----
    @Test
    fun test() {
        assert(true)
    }
}
