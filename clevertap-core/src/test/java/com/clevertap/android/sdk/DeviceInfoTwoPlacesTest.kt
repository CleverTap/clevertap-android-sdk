package com.clevertap.android.sdk

import kotlin.test.assertEquals
import org.junit.Test

class DeviceInfoTwoPlacesTest {
    @Test
    fun toTwoPlaces_roundsLikeJavaMathRound() {
        assertEquals(2.57, toTwoPlaces(1080.0 / 420.0))
        assertEquals(0.0, toTwoPlaces(0.0))
    }

    @Test
    fun toTwoPlaces_returnsZeroForNaN_insteadOfThrowing() {
        // Width 0 and density 0 give 0 / 0 = NaN; Java's Math.round returned 0, roundToLong() threw (SDK-6447).
        assertEquals(0.0, toTwoPlaces(0.0 / 0.0))
    }
}
