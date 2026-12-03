package com.clevertap.android.sdk.inapp

import com.clevertap.android.sdk.DeviceInfo
import com.clevertap.android.sdk.StoreProvider
import com.clevertap.android.sdk.inapp.store.preference.FileStore
import com.clevertap.android.sdk.inapp.store.preference.ImpressionStore
import com.clevertap.android.sdk.inapp.store.preference.InAppAssetsStore
import com.clevertap.android.sdk.inapp.store.preference.LegacyInAppStore
import com.clevertap.android.sdk.inapp.store.preference.StoreRegistry
import com.clevertap.android.sdk.utils.Clock
import com.clevertap.android.sdk.utils.FakeClock
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.every
import io.mockk.mockk
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import org.junit.*

class ImpressionManagerTest : BaseTestCase() {

    private lateinit var clock: Clock

    private lateinit var deviceInfo: DeviceInfo

    private lateinit var impressionStore: ImpressionStore

    private lateinit var impressionManager: ImpressionManager

    private lateinit var storeRegistry: StoreRegistry

    override fun setUp() {
        super.setUp()
        clock = mockk(relaxed = true)
        deviceInfo = mockk(relaxed = true)
        val mockLegacyInAppStore: LegacyInAppStore = mockk()
        val mockInAppAssetsStore: InAppAssetsStore = mockk()
        val mockFileStore: FileStore = mockk()
        storeRegistry =
            StoreRegistry(
                legacyInAppStore = mockLegacyInAppStore,
                inAppAssetsStore = mockInAppAssetsStore,
                filesStore = mockFileStore,
            )

        impressionManager =
            ImpressionManager(
                impressionStoreProvider = { storeRegistry.impressionStore },
                clock = clock,
                locale = Locale.getDefault(),
            )

        every { deviceInfo.deviceID } returns "device_id"

        impressionStore =
            StoreProvider.getInstance()
                .provideImpressionStore(
                    appCtx,
                    deviceInfo.deviceID!!,
                    "account_id",
                )

        storeRegistry.impressionStore = impressionStore
    }

    @Test
    fun `recordImpression should increase sessionImpressionsTotal`() {
        // Arrange
        val campaignId = "campaign123"

        assertEquals(0, impressionManager.perSessionTotal())

        // Act
        impressionManager.recordImpression(campaignId)

        // Assert
        assertEquals(1, impressionManager.perSessionTotal())
    }

    @Test
    fun `perSession should return correct impression count when campaignId is present`() {
        // Arrange
        val campaignId = "campaign123"

        // Record impressions for the campaign in the session
        impressionManager.recordImpression(campaignId)
        impressionManager.recordImpression(campaignId)
        impressionManager.recordImpression(campaignId)

        // Act
        val result = impressionManager.perSession(campaignId)

        // Assert
        assertEquals(3, result)
    }

    @Test
    fun `perSession should return 0 when campaignId is missing`() {
        // Arrange
        val campaignId = "campaign123"

        // Act
        val result = impressionManager.perSession(campaignId)

        // Assert
        assertEquals(0, result)
    }

    @Test
    fun `perSessionTotal should return 0 with initial value`() {
        // Act
        val result = impressionManager.perSessionTotal()

        // Assert
        assertEquals(0, result)
    }

    @Test
    fun `perSessionTotal should return correct count after recording impressions`() {
        // Arrange
        val campaignId = "campaign123"

        // Record some impressions to update the perSessionTotal value
        impressionManager.recordImpression(campaignId)
        impressionManager.recordImpression(campaignId)
        impressionManager.recordImpression(campaignId)

        // Act
        val result = impressionManager.perSessionTotal()

        // Assert
        assertEquals(3, result)
    }

    @Test
    fun testPerSecond() {
        // Arrange
        val campaignId = "campaign123"
        val currentTimestamp = System.currentTimeMillis() / 1000

        val oneSecondAgo = currentTimestamp - 1
        val twoSecondsAgo = currentTimestamp - 2
        val threeSecondsAgo = currentTimestamp - 3
        val elvenSecondsAgo = currentTimestamp - 11

        // IMP: Impression should be recorded in increasing order of timeStamps otherwise unit test will get failed
        recordImpression(elvenSecondsAgo, campaignId)
        recordImpression(threeSecondsAgo, campaignId)
        recordImpression(twoSecondsAgo, campaignId)
        recordImpression(oneSecondAgo, campaignId)

        every { clock.currentTimeSeconds() } returns currentTimestamp

        // test per 1 second
        assertEquals(1, impressionManager.perSecond(campaignId, 1))

        // test per 10 second
        assertEquals(3, impressionManager.perSecond(campaignId, 10))

        // test per 11 second
        assertEquals(4, impressionManager.perSecond(campaignId, 11))

        // test per 12 second
        assertEquals(4, impressionManager.perSecond(campaignId, 12))
    }

    @Test
    fun testPerMinute() {
        // Arrange
        val campaignId = "campaign123"
        val currentTimestamp = System.currentTimeMillis() / 1000

        val oneMinuteAgo = currentTimestamp - TimeUnit.MINUTES.toSeconds(1)
        val oneMinuteOneSecondAgo = oneMinuteAgo - 1
        val thirtySecondsAgo = currentTimestamp - 30
        val sixtyFiveMinutesAgo = currentTimestamp - TimeUnit.MINUTES.toSeconds(65)

        // IMP: Impression should be recorded in increasing order of timeStamps otherwise unit test will get failed
        recordImpression(sixtyFiveMinutesAgo, campaignId)
        recordImpression(oneMinuteOneSecondAgo, campaignId)
        recordImpression(oneMinuteAgo, campaignId)
        recordImpression(thirtySecondsAgo, campaignId)

        every { clock.currentTimeSeconds() } returns currentTimestamp

        // test per 1 minute
        assertEquals(2, impressionManager.perMinute(campaignId, 1))

        // test per 2 minutes
        assertEquals(3, impressionManager.perMinute(campaignId, 2))

        // test per 60 minutes
        assertEquals(3, impressionManager.perMinute(campaignId, 60))

        // test per 70 minutes
        assertEquals(4, impressionManager.perMinute(campaignId, 70))
    }

    @Test
    fun testPerHour() {
        // Arrange
        val campaignId = "campaign123"
        val currentTimestamp = System.currentTimeMillis() / 1000

        val thirtyMinutesAgo = currentTimestamp - TimeUnit.MINUTES.toSeconds(30)
        val oneHourAgo = currentTimestamp - TimeUnit.HOURS.toSeconds(1)
        val oneHourOneSecondAgo = oneHourAgo - 1
        val twentyFiveHoursAgo = currentTimestamp - TimeUnit.HOURS.toSeconds(25)
        val twentyFiveHoursOneSecondAgo = twentyFiveHoursAgo - 1

        // IMP: Impression should be recorded in increasing order of timeStamps otherwise unit test will get failed
        recordImpression(twentyFiveHoursOneSecondAgo, campaignId)
        recordImpression(twentyFiveHoursAgo, campaignId)
        recordImpression(oneHourOneSecondAgo, campaignId)
        recordImpression(oneHourAgo, campaignId)
        recordImpression(thirtyMinutesAgo, campaignId)

        every { clock.currentTimeSeconds() } returns currentTimestamp

        // test per 1 hour
        assertEquals(2, impressionManager.perHour(campaignId, 1))

        // test per 2 hours
        assertEquals(3, impressionManager.perHour(campaignId, 2))

        // test per 25 hours
        assertEquals(4, impressionManager.perHour(campaignId, 25))

        // test per 26 hours
        assertEquals(5, impressionManager.perHour(campaignId, 26))
    }

    @Test
    fun testPerDay() {
        // Arrange
        val campaignId = "campaign123"
        val currentTimestamp = System.currentTimeMillis() / 1000
        // perDay now derives "now" from the injected Clock (SDK-6131); pin it to the single captured
        // instant (not a fresh Date()) so the injected boundary and the reference timestamps below can't
        // diverge across a local-midnight boundary.
        every { clock.newDate() } returns Date(currentTimestamp * 1000)

        val referenceTimestamp = getSecondsSinceLastMidnight()

        // Boundaries are built with Calendar.add (calendar days), not fixed 24h blocks, so they stay on
        // the real local midnight across a daylight-saving change (a 23h or 25h day).
        val twoDayBeforeMidnightMinus1s = midnightDaysAgo(2) - 1
        val twoDaysBeforeMidnightOffset1s = midnightDaysAgo(2) + 1
        val oneDayBeforeMidnightMinus1s = midnightDaysAgo(1) - 1
        val oneDayBeforeMidnightOffset1s = midnightDaysAgo(1) + 1
        val tenHoursBeforeMidnight = referenceTimestamp - TimeUnit.HOURS.toSeconds(10)
        val oneMinuteBeforeMidnight = referenceTimestamp - TimeUnit.MINUTES.toSeconds(1)
        val tenHoursFromMidnight = referenceTimestamp + TimeUnit.HOURS.toSeconds(10)
        val oneSecondAgo = currentTimestamp - 1

        // Window rule: days=1 starts at TODAY 00:00, days=2 at yesterday 00:00,
        // days=3 at the day before yesterday 00:00, days=4 one day further back.

        // Arrange: impression just before the start of "3 days ago" -> only a 4-day window sees it
        recordImpression(twoDayBeforeMidnightMinus1s, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(0, impressionManager.perDay(campaignId, 1))
        assertEquals(0, impressionManager.perDay(campaignId, 2))
        assertEquals(0, impressionManager.perDay(campaignId, 3))
        assertEquals(1, impressionManager.perDay(campaignId, 4))

        // Arrange: impression just after the start of "2 days ago" -> 3-day window sees it
        recordImpression(twoDaysBeforeMidnightOffset1s, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(0, impressionManager.perDay(campaignId, 1))
        assertEquals(0, impressionManager.perDay(campaignId, 2))
        assertEquals(1, impressionManager.perDay(campaignId, 3))
        assertEquals(2, impressionManager.perDay(campaignId, 4))

        // Arrange: impression just before yesterday 00:00 -> still outside a 2-day window
        recordImpression(oneDayBeforeMidnightMinus1s, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(0, impressionManager.perDay(campaignId, 1))
        assertEquals(0, impressionManager.perDay(campaignId, 2))
        assertEquals(2, impressionManager.perDay(campaignId, 3))
        assertEquals(3, impressionManager.perDay(campaignId, 4))

        // Arrange: impression just after yesterday 00:00 -> 2-day window sees it, 1-day does not
        recordImpression(oneDayBeforeMidnightOffset1s, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(0, impressionManager.perDay(campaignId, 1))
        assertEquals(1, impressionManager.perDay(campaignId, 2))
        assertEquals(3, impressionManager.perDay(campaignId, 3))
        assertEquals(4, impressionManager.perDay(campaignId, 4))

        // Arrange: impression yesterday afternoon -> the SDK-6157 case: must NOT count for "1 day"
        recordImpression(tenHoursBeforeMidnight, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(0, impressionManager.perDay(campaignId, 1))
        assertEquals(2, impressionManager.perDay(campaignId, 2))
        assertEquals(4, impressionManager.perDay(campaignId, 3))
        assertEquals(5, impressionManager.perDay(campaignId, 4))

        // Arrange: one more yesterday, two today
        recordImpression(oneMinuteBeforeMidnight, campaignId)
        recordImpression(tenHoursFromMidnight, campaignId)
        recordImpression(oneSecondAgo, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(2, impressionManager.perDay(campaignId, 1))
        assertEquals(5, impressionManager.perDay(campaignId, 2))
        assertEquals(7, impressionManager.perDay(campaignId, 3))
        assertEquals(8, impressionManager.perDay(campaignId, 4))
    }

    @Test
    fun `perDay treats a days value below 1 as today only`() {
        // A malformed payload (frequency = 0, or negative) must behave exactly like "1 day",
        // never like an empty window (which would let a capped campaign show every time).
        val campaignId = "campaign123"
        val currentTimestamp = System.currentTimeMillis() / 1000
        every { clock.newDate() } returns Date(currentTimestamp * 1000)
        val midnight = getSecondsSinceLastMidnight()

        recordImpression(midnight - TimeUnit.HOURS.toSeconds(10), campaignId) // yesterday afternoon
        recordImpression(midnight + TimeUnit.HOURS.toSeconds(1), campaignId) // today
        recordImpression(currentTimestamp - 1, campaignId) // today

        every { clock.currentTimeSeconds() } returns currentTimestamp
        val today = impressionManager.perDay(campaignId, 1)
        assertEquals(2, today)
        assertEquals(today, impressionManager.perDay(campaignId, 0))
        assertEquals(today, impressionManager.perDay(campaignId, -5))
    }

    @Test
    fun testPerWeek() {
        // Arrange
        val campaignId = "campaign123"
        val currentTimestamp = System.currentTimeMillis() / 1000
        // perWeek now derives "now" from the injected Clock (SDK-6131); pin it to the single captured
        // instant (not a fresh Date()) so the injected boundary and the reference timestamps below can't
        // diverge across a local-midnight boundary.
        every { clock.newDate() } returns Date(currentTimestamp * 1000)

        val referenceTimestamp = getSecondsSinceFirstDayOfCurrentWeek()

        // Boundaries are built with Calendar.add (calendar weeks), not fixed 7x24h blocks, so they stay on
        // the real start of week across a daylight-saving change (a 167h or 169h week).
        val twoWeeksBeforeStartOfWeekMinus1s = startOfWeekWeeksAgo(2) - 1
        val twoWeeksBeforeStartOfWeekOffset1s = startOfWeekWeeksAgo(2) + 1
        val oneWeekBeforeStartOfWeekMinus1s = startOfWeekWeeksAgo(1) - 1
        val oneWeekBeforeStartOfWeekOffset1s = startOfWeekWeeksAgo(1) + 1
        val tenHoursBeforeStartOfWeek = referenceTimestamp - TimeUnit.HOURS.toSeconds(10)
        val oneMinuteBeforeStartOfWeek = referenceTimestamp - TimeUnit.MINUTES.toSeconds(1)
        val tenHoursFromStartOfWeek = referenceTimestamp + TimeUnit.HOURS.toSeconds(10)
        val oneSecondAgo = currentTimestamp - 1

        // Window rule (SDK-6157, same as iOS): weeks=1 starts at THIS week's first day, weeks=2 at last
        // week's first day, weeks=3 two weeks back, weeks=4 three weeks back. weeks=0 behaves like 1.

        // Arrange
        recordImpression(twoWeeksBeforeStartOfWeekMinus1s, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(0, impressionManager.perWeek(campaignId, 0))
        assertEquals(0, impressionManager.perWeek(campaignId, 1))
        assertEquals(0, impressionManager.perWeek(campaignId, 2))
        assertEquals(0, impressionManager.perWeek(campaignId, 3))
        assertEquals(1, impressionManager.perWeek(campaignId, 4))

        // Arrange
        recordImpression(twoWeeksBeforeStartOfWeekOffset1s, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(0, impressionManager.perWeek(campaignId, 0))
        assertEquals(0, impressionManager.perWeek(campaignId, 1))
        assertEquals(0, impressionManager.perWeek(campaignId, 2))
        assertEquals(1, impressionManager.perWeek(campaignId, 3))
        assertEquals(2, impressionManager.perWeek(campaignId, 4))

        // Arrange
        recordImpression(oneWeekBeforeStartOfWeekMinus1s, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(0, impressionManager.perWeek(campaignId, 0))
        assertEquals(0, impressionManager.perWeek(campaignId, 1))
        assertEquals(0, impressionManager.perWeek(campaignId, 2))
        assertEquals(2, impressionManager.perWeek(campaignId, 3))
        assertEquals(3, impressionManager.perWeek(campaignId, 4))

        // Arrange
        recordImpression(oneWeekBeforeStartOfWeekOffset1s, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(0, impressionManager.perWeek(campaignId, 0))
        assertEquals(0, impressionManager.perWeek(campaignId, 1))
        assertEquals(1, impressionManager.perWeek(campaignId, 2))
        assertEquals(3, impressionManager.perWeek(campaignId, 3))
        assertEquals(4, impressionManager.perWeek(campaignId, 4))

        // Arrange
        recordImpression(tenHoursBeforeStartOfWeek, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(0, impressionManager.perWeek(campaignId, 0))
        assertEquals(0, impressionManager.perWeek(campaignId, 1))
        assertEquals(2, impressionManager.perWeek(campaignId, 2))
        assertEquals(4, impressionManager.perWeek(campaignId, 3))
        assertEquals(5, impressionManager.perWeek(campaignId, 4))

        // Arrange
        recordImpression(oneMinuteBeforeStartOfWeek, campaignId)
        recordImpression(tenHoursFromStartOfWeek, campaignId)
        recordImpression(oneSecondAgo, campaignId)
        // Act and Assert
        every { clock.currentTimeSeconds() } returns currentTimestamp
        assertEquals(2, impressionManager.perWeek(campaignId, 0))
        assertEquals(2, impressionManager.perWeek(campaignId, 1))
        assertEquals(5, impressionManager.perWeek(campaignId, 2))
        assertEquals(7, impressionManager.perWeek(campaignId, 3))
        assertEquals(8, impressionManager.perWeek(campaignId, 4))
    }

    /** Today's local midnight as a Calendar, so callers can step back whole calendar days or weeks. */
    private fun todayMidnight(): Calendar =
        Calendar.getInstance(Locale.US).apply {
            time = Date()
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    /** Seconds at local midnight [daysAgo] calendar days before today (0 = today's midnight). */
    private fun midnightDaysAgo(daysAgo: Int): Long =
        TimeUnit.MILLISECONDS.toSeconds(
            todayMidnight().apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }.timeInMillis,
        )

    /** Seconds at the first day of the week, [weeksAgo] calendar weeks before this week (0 = this week). */
    private fun startOfWeekWeeksAgo(weeksAgo: Int): Long =
        TimeUnit.MILLISECONDS.toSeconds(
            todayMidnight()
                .apply {
                    set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                    add(Calendar.WEEK_OF_YEAR, -weeksAgo)
                }
                .timeInMillis,
        )

    private fun getSecondsSinceFirstDayOfCurrentWeek(): Long = startOfWeekWeeksAgo(0)

    @Test
    fun testClearSessionData() {
        // Arrange
        val campaignId = "campaign123"

        // Record an impression to ensure sessionImpressions is not empty
        impressionManager.recordImpression(campaignId)

        // Verify that sessionImpressions is not empty initially
        val initialSessionImpressionsSize = impressionManager.perSessionTotal()
        assert(initialSessionImpressionsSize > 0)

        // Act
        impressionManager.clearSessionData()

        // Assert
        val clearedSessionImpressionsSize = impressionManager.perSessionTotal()
        assertEquals(0, clearedSessionImpressionsSize) // Expecting sessionImpressions to be cleared
    }

    @Test
    fun getImpressionCountEmptyArray() {
        val campaignId = "campaign123"
        assertEquals(0, impressionManager.getImpressionCount(campaignId, 5))
    }

    @Test
    fun getImpressionCountTargetEqualToFirstElement() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(5, impressionManager.getImpressionCount(campaignId, 1))
    }

    @Test
    fun getImpressionCountTargetEqualToLastElement() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(1, impressionManager.getImpressionCount(campaignId, 9))
    }

    @Test
    fun getImpressionCountTargetEqualToFirstElementWithLeftDuplicates() {
        val campaignId = "campaign123"
        listOf(1, 1, 1, 1, 1, 3, 5, 7, 9).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(9, impressionManager.getImpressionCount(campaignId, 1))
    }

    @Test
    fun getImpressionCountTargetEqualToLastElementWithRightDuplicates() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9, 9, 9, 9, 9).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(5, impressionManager.getImpressionCount(campaignId, 9))
    }

    @Test
    fun getImpressionCountTargetGreaterThanAllElements() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(0, impressionManager.getImpressionCount(campaignId, 10))
    }

    @Test
    fun getImpressionCountTargetLessThanAllElements() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(5, impressionManager.getImpressionCount(campaignId, 0))
    }

    @Test
    fun getImpressionCountTargetEqualToExistingElement() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(3, impressionManager.getImpressionCount(campaignId, 5))
    }

    @Test
    fun getImpressionCountTargetWithDuplicates() {
        val campaignId = "campaign123"
        listOf(1, 1, 3, 5, 7, 9).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(4, impressionManager.getImpressionCount(campaignId, 3))
    }

    @Test
    fun `getImpressionCount with single element greater than target`() {
        val campaignId = "campaign123"
        listOf(5).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(1, impressionManager.getImpressionCount(campaignId, 4))
    }

    @Test
    fun `getImpressionCount with single element equals to target`() {
        val campaignId = "campaign123"
        listOf(5).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(1, impressionManager.getImpressionCount(campaignId, 5))
    }

    @Test
    fun `getImpressionCount with single element less than target`() {
        val campaignId = "campaign123"
        listOf(5).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(0, impressionManager.getImpressionCount(campaignId, 6))
    }

    @Test
    fun `getImpressionCount with all equal elements and target greater`() {
        val campaignId = "campaign123"
        listOf(1, 1, 1, 1, 1).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(0, impressionManager.getImpressionCount(campaignId, 2))
    }

    @Test
    fun `getImpressionCount with duplicates`() {
        val campaignId = "campaign123"
        listOf(1, 1, 2, 2, 3, 3).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(4, impressionManager.getImpressionCount(campaignId, 2))
    }

    @Test
    fun `getImpressionCount with all equal elements and target equal`() {
        val campaignId = "campaign123"
        listOf(1, 1, 1, 1, 1).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(5, impressionManager.getImpressionCount(campaignId, 1))
    }

    @Test
    fun getImpressionCountTargetWithNegativeNumbers() {
        val campaignId = "campaign123"
        listOf(-5, -3, -1, 1, 3).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(2, impressionManager.getImpressionCount(campaignId, 0))
    }

    @Test
    fun getImpressionCountTargetEqualToFirstElementWithEvenListSize() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9, 11).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(6, impressionManager.getImpressionCount(campaignId, 1))
    }

    @Test
    fun getImpressionCountTargetEqualToLastElementWithEvenListSize() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9, 11).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(1, impressionManager.getImpressionCount(campaignId, 11))
    }

    @Test
    fun getImpressionCountTargetEqualToFirstElementWithLeftDuplicatesWithEvenListSize() {
        val campaignId = "campaign123"
        listOf(1, 1, 1, 1, 1, 3, 5, 7, 9, 11).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(10, impressionManager.getImpressionCount(campaignId, 1))
    }

    @Test
    fun getImpressionCountTargetEqualToLastElementWithRightDuplicatesWithEvenListSize() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9, 11, 11, 11, 11, 11).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(5, impressionManager.getImpressionCount(campaignId, 11))
    }

    @Test
    fun getImpressionCountTargetGreaterThanAllElementsWithEvenListSize() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9, 11).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(0, impressionManager.getImpressionCount(campaignId, 12))
    }

    @Test
    fun getImpressionCountTargetLessThanAllElementsWithEvenListSize() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9, 11).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(6, impressionManager.getImpressionCount(campaignId, 0))
    }

    @Test
    fun getImpressionCountTargetEqualToExistingElementWithEvenListSize() {
        val campaignId = "campaign123"
        listOf(1, 3, 5, 7, 9, 11).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(3, impressionManager.getImpressionCount(campaignId, 7))
    }

    @Test
    fun getImpressionCountTargetWithDuplicatesWithEvenListSize() {
        val campaignId = "campaign123"
        listOf(1, 1, 3, 5, 7, 9, 11).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(5, impressionManager.getImpressionCount(campaignId, 3))
    }

    @Test
    fun `getImpressionCount with all equal elements and target greater with even list size`() {
        val campaignId = "campaign123"
        listOf(1, 1, 1, 1, 1, 1).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(0, impressionManager.getImpressionCount(campaignId, 2))
    }

    @Test
    fun `getImpressionCount with duplicates with even list size`() {
        val campaignId = "campaign123"
        listOf(1, 1, 2, 2, 3, 3, 4, 4).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(4, impressionManager.getImpressionCount(campaignId, 3))
    }

    @Test
    fun `getImpressionCount with all equal elements and target equal with even list size`() {
        val campaignId = "campaign123"
        listOf(1, 1, 1, 1, 1, 1).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(6, impressionManager.getImpressionCount(campaignId, 1))
    }

    @Test
    fun getImpressionCountTargetWithNegativeNumbersWithEvenListSize() {
        val campaignId = "campaign123"
        listOf(-5, -3, -1, 1, 3, 5).forEach { recordImpression(it.toLong(), campaignId) }
        assertEquals(3, impressionManager.getImpressionCount(campaignId, 0))
    }

    private fun getSecondsSinceLastMidnight(): Long = midnightDaysAgo(0)

    @Test
    fun `perDay and perWeek follow the injected clock`() {
        // The point of SDK-6131: day/week windows now honour the injected Clock, so a FakeClock can
        // drive them deterministically (previously perDay/perWeek read the real system Date()).
        val fakeClock = FakeClock() // fixed instant; newDate() == Date(timeMillis), consistent w/ seconds
        val im = ImpressionManager(impressionStoreProvider = { storeRegistry.impressionStore }, clock = fakeClock)
        val campaignId = "clock_driven"

        // Two shows "today" (at the fake clock's instant).
        im.recordImpression(campaignId)
        im.recordImpression(campaignId)

        assertEquals(2, im.perDay(campaignId, 1))
        assertEquals(2, im.perWeek(campaignId, 1))

        // Advance the injected clock past the day window — the shows must age out (proves it follows
        // the Clock, not the real device date). perDay(id,1) counts since TODAY 00:00, so
        // crossing one calendar day clears an impression stamped today.
        fakeClock.advanceOneDay()
        assertEquals(0, im.perDay(campaignId, 1))

        // ...and past the week window.
        repeat(8) { fakeClock.advanceOneDay() }
        assertEquals(0, im.perWeek(campaignId, 1))
    }

    private fun recordImpression(timestamp: Long, campaignId: String) {
        every { clock.currentTimeSeconds() } returns timestamp
        impressionManager.recordImpression(campaignId)
    }
}
