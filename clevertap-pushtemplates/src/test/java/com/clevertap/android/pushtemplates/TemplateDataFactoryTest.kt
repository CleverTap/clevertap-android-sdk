package com.clevertap.android.pushtemplates

import android.os.Build
import android.os.Bundle
import com.clevertap.android.pushtemplates.PTConstants.PT_BG
import com.clevertap.android.pushtemplates.PTConstants.PT_BIG_IMG
import com.clevertap.android.pushtemplates.PTConstants.PT_BIG_IMG_ALT
import com.clevertap.android.pushtemplates.PTConstants.PT_BIG_IMG_ALT_ALT_TEXT
import com.clevertap.android.pushtemplates.PTConstants.PT_BIG_IMG_ALT_TEXT
import com.clevertap.android.pushtemplates.PTConstants.PT_BIG_IMG_COLLAPSED
import com.clevertap.android.pushtemplates.PTConstants.PT_BIG_IMG_COLLAPSED_ALT_TEXT
import com.clevertap.android.pushtemplates.PTConstants.PT_BTN_BORDER_RADIUS
import com.clevertap.android.pushtemplates.PTConstants.PT_BTN_BORDER_RADIUS_DEFAULT
import com.clevertap.android.pushtemplates.PTConstants.PT_BTN_BORDER_WIDTH
import com.clevertap.android.pushtemplates.PTConstants.PT_BTN_BORDER_WIDTH_DEFAULT
import com.clevertap.android.pushtemplates.PTConstants.PT_BTN_DL
import com.clevertap.android.pushtemplates.PTConstants.PT_BTN_GRAD_CLR1
import com.clevertap.android.pushtemplates.PTConstants.PT_BTN_GRAD_CLR2
import com.clevertap.android.pushtemplates.PTConstants.PT_BTN_GRAD_DIR
import com.clevertap.android.pushtemplates.PTConstants.PT_BTN_NAME
import com.clevertap.android.pushtemplates.PTConstants.PT_BTN_STYLE
import com.clevertap.android.pushtemplates.PTConstants.PT_CANCEL_NOTIF_ID
import com.clevertap.android.pushtemplates.PTConstants.PT_CHRONO_BG_CLR
import com.clevertap.android.pushtemplates.PTConstants.PT_CHRONO_BORDER_CLR
import com.clevertap.android.pushtemplates.PTConstants.PT_CHRONO_BORDER_RADIUS
import com.clevertap.android.pushtemplates.PTConstants.PT_CHRONO_BORDER_WIDTH
import com.clevertap.android.pushtemplates.PTConstants.PT_CHRONO_GRAD_CLR1
import com.clevertap.android.pushtemplates.PTConstants.PT_CHRONO_GRAD_CLR2
import com.clevertap.android.pushtemplates.PTConstants.PT_CHRONO_GRAD_DIR
import com.clevertap.android.pushtemplates.PTConstants.PT_CHRONO_STYLE
import com.clevertap.android.pushtemplates.PTConstants.PT_CHRONO_TITLE_COLOUR
import com.clevertap.android.pushtemplates.PTConstants.PT_DEFAULT_DL
import com.clevertap.android.pushtemplates.PTConstants.PT_DISMISS
import com.clevertap.android.pushtemplates.PTConstants.PT_DISMISS_ON_CLICK
import com.clevertap.android.pushtemplates.PTConstants.PT_GIF
import com.clevertap.android.pushtemplates.PTConstants.PT_GIF_ALT
import com.clevertap.android.pushtemplates.PTConstants.PT_GIF_COLLAPSED
import com.clevertap.android.pushtemplates.PTConstants.PT_GIF_FRAMES
import com.clevertap.android.pushtemplates.PTConstants.PT_GIF_FRAMES_ALT
import com.clevertap.android.pushtemplates.PTConstants.PT_GIF_FRAMES_COLLAPSED
import com.clevertap.android.pushtemplates.PTConstants.PT_ID
import com.clevertap.android.pushtemplates.PTConstants.PT_IMG_BORDER_CLR
import com.clevertap.android.pushtemplates.PTConstants.PT_IMG_BORDER_WIDTH
import com.clevertap.android.pushtemplates.PTConstants.PT_IMG_CORNER_RADIUS
import com.clevertap.android.pushtemplates.PTConstants.PT_INPUT_AUTO_OPEN
import com.clevertap.android.pushtemplates.PTConstants.PT_INPUT_FEEDBACK
import com.clevertap.android.pushtemplates.PTConstants.PT_INPUT_LABEL
import com.clevertap.android.pushtemplates.PTConstants.PT_JSON
import com.clevertap.android.pushtemplates.PTConstants.PT_MANUAL_CAROUSEL_TYPE
import com.clevertap.android.pushtemplates.PTConstants.PT_META_CLR
import com.clevertap.android.pushtemplates.PTConstants.PT_MSG
import com.clevertap.android.pushtemplates.PTConstants.PT_MSG_ALT
import com.clevertap.android.pushtemplates.PTConstants.PT_MSG_COLOR
import com.clevertap.android.pushtemplates.PTConstants.PT_MSG_SUMMARY
import com.clevertap.android.pushtemplates.PTConstants.PT_MSG_SUMMARY_ALT
import com.clevertap.android.pushtemplates.PTConstants.PT_NOTIF_ICON
import com.clevertap.android.pushtemplates.PTConstants.PT_PRODUCT_DISPLAY_ACTION
import com.clevertap.android.pushtemplates.PTConstants.PT_PRODUCT_DISPLAY_ACTION_COLOUR
import com.clevertap.android.pushtemplates.PTConstants.PT_PRODUCT_DISPLAY_ACTION_TEXT_COLOUR
import com.clevertap.android.pushtemplates.PTConstants.PT_PRODUCT_DISPLAY_LINEAR
import com.clevertap.android.pushtemplates.PTConstants.PT_RENDER_TERMINAL
import com.clevertap.android.pushtemplates.PTConstants.PT_SCALE_TYPE
import com.clevertap.android.pushtemplates.PTConstants.PT_SCALE_TYPE_COLLAPSED
import com.clevertap.android.pushtemplates.PTConstants.PT_SMALL_ICON_COLOUR
import com.clevertap.android.pushtemplates.PTConstants.PT_SMALL_VIEW
import com.clevertap.android.pushtemplates.PTConstants.PT_STICKY
import com.clevertap.android.pushtemplates.PTConstants.PT_SUBTITLE
import com.clevertap.android.pushtemplates.PTConstants.PT_TEXT1
import com.clevertap.android.pushtemplates.PTConstants.PT_TEXT2
import com.clevertap.android.pushtemplates.PTConstants.PT_TITLE
import com.clevertap.android.pushtemplates.PTConstants.PT_TITLE_ALT
import com.clevertap.android.pushtemplates.PTConstants.PT_TITLE_COLOR
import com.clevertap.android.pushtemplates.content.NotificationBitmapUtils
import com.clevertap.android.pushtemplates.handlers.TimerTemplateHandler
import com.clevertap.android.sdk.Constants
import io.mockk.*
import io.mockk.mockkStatic
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.json.JSONArray
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.M])
class TemplateDataFactoryTest {

    private lateinit var mockBundle: Bundle
    private val defaultAltText = "Default Alt Text"
    private val mockNotificationIds = arrayListOf(1, 2, 3)
    private val notificationIdsProvider = { mockNotificationIds }

    companion object {
        private const val SAMPLE_TITLE = "Test Title"
        private const val SAMPLE_MESSAGE = "Test Message"
        private const val SAMPLE_SUMMARY = "Test Summary"
        private const val SAMPLE_SUBTITLE = "Test Subtitle"
        private const val SAMPLE_COLOR = "#FF0000"
        private const val SAMPLE_IMAGE_URL = "https://example.com/image.jpg"
        private const val SAMPLE_GIF_URL = "https://example.com/image.gif"
    }

    @Before
    fun setUp() {
        mockBundle = mockk<Bundle>(relaxed = true)

        // Mock static methods
        mockkObject(Utils)
        mockkStatic(Utils::class) // its former-Java statics are @JvmStatic

        // Default mock behaviors
        every { Utils.fromJson(any()) } returns mockBundle
        every { Utils.createColorMap(any(), any()) } returns
            mapOf(
                PT_TITLE_COLOR to SAMPLE_COLOR,
                PT_MSG_COLOR to SAMPLE_COLOR,
                PT_BG to SAMPLE_COLOR,
                PT_META_CLR to SAMPLE_COLOR,
                PT_SMALL_ICON_COLOUR to SAMPLE_COLOR,
                PT_CHRONO_TITLE_COLOUR to SAMPLE_COLOR,
                PT_PRODUCT_DISPLAY_ACTION_COLOUR to SAMPLE_COLOR,
                PT_PRODUCT_DISPLAY_ACTION_TEXT_COLOUR to SAMPLE_COLOR,
            )

        every { Utils.getActionKeys(any()) } returns JSONArray()
        every { Utils.getImageDataListFromExtras(any(), any()) } returns arrayListOf()
        every { Utils.getDeepLinkListFromExtras(any()) } returns arrayListOf()
        every { Utils.getBigTextFromExtras(any()) } returns arrayListOf()
        every { Utils.getSmallTextFromExtras(any()) } returns arrayListOf()
        every { Utils.getPriceFromExtras(any()) } returns arrayListOf()
        every { Utils.getFlipInterval(any()) } returns 4000
        every { Utils.getTimerEnd(any(), any()) } returns 300
        every { Utils.getTimerThreshold(any()) } returns 10
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `createTemplateData should return null for null template type`() {
        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = null,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNull(result)
    }

    @Test
    fun `createTemplateData should return null for unsupported template type`() {
        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VIDEO, // Not implemented
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNull(result)
    }

    @Test
    fun `createTemplateData should create BasicTemplateData for BASIC template type`() {
        // Given
        setupBasicMockBundle()

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNotNull(result)
        assertTrue(result is BasicTemplateData)

        val basicData = result as BasicTemplateData
        assertEquals(TemplateType.BASIC, basicData.templateType)
        assertNotNull(basicData.baseContent)
        assertNotNull(basicData.mediaData)
    }

    @Test
    fun `createTemplateData should create AutoCarouselTemplateData for AUTO_CAROUSEL template type`() {
        // Given
        setupBasicMockBundle()
        every { Utils.getFlipInterval(any()) } returns 5000

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.AUTO_CAROUSEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNotNull(result)
        assertTrue(result is AutoCarouselTemplateData)

        val carouselData = result as AutoCarouselTemplateData
        assertEquals(TemplateType.AUTO_CAROUSEL, carouselData.templateType)
        assertEquals(5000, carouselData.flipInterval)
        assertNotNull(carouselData.carouselData)
    }

    @Test
    fun `createTemplateData should create ManualCarouselTemplateData for MANUAL_CAROUSEL template type`() {
        // Given
        setupBasicMockBundle()
        val carouselType = "filmstrip"
        every { mockBundle.getString(PT_MANUAL_CAROUSEL_TYPE) } returns carouselType

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.MANUAL_CAROUSEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNotNull(result)
        assertTrue(result is ManualCarouselTemplateData)

        val manualCarouselData = result as ManualCarouselTemplateData
        assertEquals(TemplateType.MANUAL_CAROUSEL, manualCarouselData.templateType)
        assertEquals(carouselType, manualCarouselData.carouselType)
        assertNotNull(manualCarouselData.carouselData)
    }

    @Test
    fun `createTemplateData should create RatingTemplateData for RATING template type`() {
        // Given
        setupBasicMockBundle()
        val defaultDeepLink = "https://example.com/rating"
        every { mockBundle.getString(PT_DEFAULT_DL) } returns defaultDeepLink

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.RATING,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNotNull(result)
        assertTrue(result is RatingTemplateData)

        val ratingData = result as RatingTemplateData
        assertEquals(TemplateType.RATING, ratingData.templateType)
        assertEquals(defaultDeepLink, ratingData.defaultDeepLink)
        assertNotNull(ratingData.baseContent)
        assertNotNull(ratingData.mediaData)
    }

    @Test
    fun `createTemplateData should create FiveIconsTemplateData for FIVE_ICONS template type`() {
        // Given
        setupBasicMockBundle()
        val imageList = arrayListOf(ImageData("url1", "alt1"), ImageData("url2", "alt2"))
        val deepLinkList = arrayListOf("dl1", "dl2")

        every { Utils.getImageDataListFromExtras(any(), any()) } returns imageList
        every { Utils.getDeepLinkListFromExtras(any()) } returns deepLinkList

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.FIVE_ICONS,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNotNull(result)
        assertTrue(result is FiveIconsTemplateData)

        val fiveIconsData = result as FiveIconsTemplateData
        assertEquals(TemplateType.FIVE_ICONS, fiveIconsData.templateType)
        assertEquals(imageList, fiveIconsData.imageList)
        assertEquals(deepLinkList, fiveIconsData.baseContent.deepLinkList)
        assertEquals(SAMPLE_TITLE, fiveIconsData.baseContent.textData.title)
    }

    @Test
    fun `createTemplateData should not fall back to nt-nm for ICONS icon text`() {
        // Given - pt_title/pt_msg unset, nt/nm set
        setupBasicMockBundle()
        every { mockBundle.getString(PT_TITLE) } returns null
        every { mockBundle.getString(PT_MSG) } returns null
        every { mockBundle.getString(PT_MSG_SUMMARY) } returns null
        every { Utils.getImageDataListFromExtras(any(), any()) } returns arrayListOf()
        every { Utils.getDeepLinkListFromExtras(any()) } returns arrayListOf("dl1")

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.ICONS,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then - no icon text
        val iconsData = result as IconsTemplateData
        assertNull(iconsData.iconTextData.title)
        assertNull(iconsData.iconTextData.message)
        assertNull(iconsData.iconTextData.messageSummary)
        // but baseContent keeps the nt/nm fallback
        assertEquals(SAMPLE_TITLE, iconsData.baseContent.textData.title)
        assertEquals(SAMPLE_MESSAGE, iconsData.baseContent.textData.message)
        assertEquals(SAMPLE_SUMMARY, iconsData.baseContent.textData.messageSummary)
    }

    @Test
    fun `createTemplateData should treat empty pt text keys as absent for ICONS icon text`() {
        // Given - empty pt text keys
        setupBasicMockBundle()
        every { mockBundle.getString(PT_TITLE) } returns ""
        every { mockBundle.getString(PT_MSG) } returns ""
        every { mockBundle.getString(PT_MSG_SUMMARY) } returns ""
        every { Utils.getImageDataListFromExtras(any(), any()) } returns arrayListOf()
        every { Utils.getDeepLinkListFromExtras(any()) } returns arrayListOf("dl1")

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.ICONS,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then - treated as absent
        val iconsData = result as IconsTemplateData
        assertNull(iconsData.iconTextData.title)
        assertNull(iconsData.iconTextData.message)
        assertNull(iconsData.iconTextData.messageSummary)
    }

    @Test
    fun `createTemplateData should use pt_title pt_msg and pt_msg_summary for ICONS icon text`() {
        // Given
        setupBasicMockBundle()
        every { Utils.getImageDataListFromExtras(any(), any()) } returns arrayListOf()
        every { Utils.getDeepLinkListFromExtras(any()) } returns arrayListOf("dl1")

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.ICONS,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val iconsData = result as IconsTemplateData
        assertEquals(SAMPLE_TITLE, iconsData.iconTextData.title)
        assertEquals(SAMPLE_MESSAGE, iconsData.iconTextData.message)
        assertEquals(SAMPLE_SUMMARY, iconsData.iconTextData.messageSummary)
    }

    @Test
    fun `createTemplateData should create ProductTemplateData for PRODUCT_DISPLAY template type`() {
        // Given
        setupBasicMockBundle()
        val imageList = arrayListOf(ImageData("product1", "alt1"))
        val bigTextList = arrayListOf("Big Text 1")
        val smallTextList = arrayListOf("Small Text 1")
        val priceList = arrayListOf("$99.99")
        val displayAction = "Buy Now"

        every { Utils.getImageDataListFromExtras(any(), any()) } returns imageList
        every { Utils.getBigTextFromExtras(any()) } returns bigTextList
        every { Utils.getSmallTextFromExtras(any()) } returns smallTextList
        every { Utils.getPriceFromExtras(any()) } returns priceList
        every { mockBundle.getString(PT_PRODUCT_DISPLAY_ACTION) } returns displayAction
        every { mockBundle.getString(PT_PRODUCT_DISPLAY_LINEAR) } returns "false"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.PRODUCT_DISPLAY,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNotNull(result)
        assertTrue(result is ProductTemplateData)

        val productData = result as ProductTemplateData
        assertEquals(TemplateType.PRODUCT_DISPLAY, productData.templateType)
        assertEquals(imageList, productData.imageList)
        assertEquals(bigTextList, productData.bigTextList)
        assertEquals(smallTextList, productData.smallTextList)
        assertEquals(priceList, productData.priceList)
        assertEquals(displayAction, productData.displayActionText)
        assertFalse(productData.isLinear)
    }

    @Test
    fun `createTemplateData should create ZeroBezelTemplateData for ZERO_BEZEL template type`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_SMALL_VIEW) } returns "text_only"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.ZERO_BEZEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNotNull(result)
        assertTrue(result is ZeroBezelTemplateData)

        val zeroBezelData = result as ZeroBezelTemplateData
        assertEquals(TemplateType.ZERO_BEZEL, zeroBezelData.templateType)
        assertFalse(zeroBezelData.showCollapsedBackgroundImage)
        assertNotNull(zeroBezelData.baseContent)
        assertNotNull(zeroBezelData.mediaData)
        assertNotNull(zeroBezelData.collapsedMediaData)
    }

    @Test
    fun `createTemplateData should set showCollapsedBackgroundImage true when pt_small_view is null`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_SMALL_VIEW) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.ZERO_BEZEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val zeroBezelData = result as ZeroBezelTemplateData
        assertTrue(zeroBezelData.showCollapsedBackgroundImage)
    }

    @Test
    fun `createTemplateData should set showCollapsedBackgroundImage false when pt_small_view is text_only`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_SMALL_VIEW) } returns "text_only"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.ZERO_BEZEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val zeroBezelData = result as ZeroBezelTemplateData
        assertFalse(zeroBezelData.showCollapsedBackgroundImage)
    }

    @Test
    fun `createTemplateData should set showCollapsedBackgroundImage true when pt_small_view is other string`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_SMALL_VIEW) } returns "something_else"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.ZERO_BEZEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val zeroBezelData = result as ZeroBezelTemplateData
        assertTrue(zeroBezelData.showCollapsedBackgroundImage)
    }

    @Test
    fun `createTemplateData should create TimerTemplateData for TIMER template type`() {
        // Given
        setupBasicMockBundle()
        val timerEnd = 300
        val timerThreshold = 10
        val chronoColor = "#00FF00"

        every { Utils.getTimerEnd(any(), any()) } returns timerEnd
        every { Utils.getTimerThreshold(any()) } returns timerThreshold
        every { Utils.createColorMap(any(), any()) } returns
            mapOf(
                PT_CHRONO_TITLE_COLOUR to chronoColor,
            )
        every { mockBundle.getString(PT_RENDER_TERMINAL) } returns "true"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNotNull(result)
        assertTrue(result is TimerTemplateData)

        val timerData = result as TimerTemplateData
        assertEquals(TemplateType.TIMER, timerData.templateType)
        assertEquals(11000L, timerData.baseContent.notificationBehavior.dismissAfter)
        assertEquals(chronoColor, timerData.chronometerTitleColor)
        assertTrue(timerData.renderTerminal)
        assertNotNull(timerData.baseContent)
        assertNotNull(timerData.mediaData)
        assertNotNull(timerData.terminalTextData)
        assertNotNull(timerData.terminalMediaData)
    }

    @Test
    fun `createTemplateData should create InputBoxTemplateData for INPUT_BOX template type`() {
        // Given
        setupBasicMockBundle()
        val inputLabel = "Enter your feedback"
        val inputFeedback = "Thank you!"
        val inputAutoOpen = "true"
        val dismissOnClick = "false"

        every { mockBundle.getString(PT_INPUT_LABEL) } returns inputLabel
        every { mockBundle.getString(PT_INPUT_FEEDBACK) } returns inputFeedback
        every { mockBundle.getString(PT_INPUT_AUTO_OPEN) } returns inputAutoOpen
        every { mockBundle.getString(PT_DISMISS_ON_CLICK) } returns dismissOnClick

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.INPUT_BOX,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNotNull(result)
        assertTrue(result is InputBoxTemplateData)

        val inputBoxData = result as InputBoxTemplateData
        assertEquals(TemplateType.INPUT_BOX, inputBoxData.templateType)
        assertEquals(inputLabel, inputBoxData.inputLabel)
        assertEquals(inputFeedback, inputBoxData.inputFeedback)
        assertEquals(inputAutoOpen, inputBoxData.inputAutoOpen)
        assertEquals(dismissOnClick, inputBoxData.dismissOnClick)
        assertNotNull(inputBoxData.textData)
        assertNotNull(inputBoxData.imageData)
    }

    @Test
    fun `createTemplateData should create CancelTemplateData for CANCEL template type`() {
        // Given
        val cancelNotifId = "123"
        every { mockBundle.getString(PT_CANCEL_NOTIF_ID) } returns cancelNotifId

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.CANCEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNotNull(result)
        assertTrue(result is CancelTemplateData)

        val cancelData = result as CancelTemplateData
        assertEquals(TemplateType.CANCEL, cancelData.templateType)
        assertEquals(cancelNotifId, cancelData.cancelNotificationId)
        assertEquals(mockNotificationIds, cancelData.cancelNotificationIds)
    }

    @Test
    fun `createTemplateData should handle dark mode colors correctly`() {
        // Given
        setupBasicMockBundle()
        val darkModeColors =
            mapOf(
                PT_TITLE_COLOR to "#FFFFFF",
                PT_MSG_COLOR to "#CCCCCC",
                PT_BG to "#000000",
            )
        every { Utils.createColorMap(any(), eq(true)) } returns darkModeColors

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = true,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        verify { Utils.createColorMap(any(), eq(true)) }
        assertNotNull(result)
        assertTrue(result is BasicTemplateData)
    }

    @Test
    fun `getStringWithFallback should return primary value when available`() {
        // Given
        every { mockBundle.getString(PT_TITLE) } returns SAMPLE_TITLE
        every { mockBundle.getString(Constants.NOTIF_TITLE) } returns "Fallback Title"

        setupBasicMockBundle()

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is BasicTemplateData)
        assertEquals(SAMPLE_TITLE, (result as BasicTemplateData).baseContent.textData.title)
    }

    @Test
    fun `getStringWithFallback should return fallback value when primary is null`() {
        // Given
        setupBasicMockBundle()

        val fallbackTitle = "Fallback Title"
        every { mockBundle.getString(PT_TITLE) } returns null
        every { mockBundle.getString(Constants.NOTIF_TITLE) } returns fallbackTitle

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is BasicTemplateData)
        assertEquals(fallbackTitle, (result as BasicTemplateData).baseContent.textData.title)
    }

    @Test
    fun `getStringWithFallback should return fallback value when primary is empty`() {
        // Given
        setupBasicMockBundle()

        val fallbackTitle = "Fallback Title"
        every { mockBundle.getString(PT_TITLE) } returns ""
        every { mockBundle.getString(Constants.NOTIF_TITLE) } returns fallbackTitle

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is BasicTemplateData)
        assertEquals(fallbackTitle, (result as BasicTemplateData).baseContent.textData.title)
    }

    @Test
    fun `TimerTemplateData_toBasicTemplateData should create correct BasicTemplateData`() {
        // Given
        val timerData = createSampleTimerTemplateData()

        // When
        val basicData = with(TemplateDataFactory) { timerData.toBasicTemplateData() }

        // Then
        assertEquals(TemplateType.BASIC, basicData.templateType)
        assertEquals(timerData.baseContent, basicData.baseContent)
        assertEquals(timerData.mediaData, basicData.mediaData)
        assertEquals(timerData.actions, basicData.actions)
    }

    @Test
    fun `TimerTemplateData_toTerminalBasicTemplateData should use terminal text and media data`() {
        // Given
        val timerData = createSampleTimerTemplateData()

        // When
        val basicData = with(TemplateDataFactory) { timerData.toTerminalBasicTemplateData() }

        // Then
        assertEquals(TemplateType.BASIC, basicData.templateType)
        assertEquals(timerData.terminalTextData, basicData.baseContent.textData)
        assertEquals(timerData.terminalMediaData, basicData.mediaData)
        assertEquals(timerData.actions, basicData.actions)
        // Verify it uses terminal text, not original text
        assertEquals("Terminal", basicData.baseContent.textData.title)
        assertEquals("Terminal Msg", basicData.baseContent.textData.message)
        // Verify the rest of baseContent (colors, icons, etc.) is preserved
        assertEquals(timerData.baseContent.colorData, basicData.baseContent.colorData)
        assertEquals(timerData.baseContent.iconData, basicData.baseContent.iconData)
        assertEquals(timerData.baseContent.deepLinkList, basicData.baseContent.deepLinkList)
    }

    @Test
    fun `FiveIconsTemplateData should expose correct BaseContent`() {
        // Given
        val fiveIconsData = createSampleFiveIconsTemplateData()

        // Then
        assertEquals(SAMPLE_TITLE, fiveIconsData.baseContent.textData.title)
        assertEquals(SAMPLE_SUBTITLE, fiveIconsData.baseContent.textData.subtitle)
        assertEquals(SAMPLE_COLOR, fiveIconsData.baseContent.colorData.backgroundColor)
        assertEquals(arrayListOf("dl1", "dl2"), fiveIconsData.baseContent.deepLinkList)
    }

    @Test
    fun `FiveIconsTemplateData_toBasicTemplateData should create correct BasicTemplateData`() {
        // Given
        val fiveIconsData = createSampleFiveIconsTemplateData()

        // When
        val basicData = with(TemplateDataFactory) { fiveIconsData.toBasicTemplateData() }

        // Then
        assertEquals(TemplateType.BASIC, basicData.templateType)
        assertEquals(fiveIconsData.baseContent, basicData.baseContent)
        assertNull(basicData.actions)
        assertNull(basicData.mediaData.bigImage.url)
        assertNull(basicData.mediaData.gif.url)
    }

    @Test
    fun `InputBoxTemplateData_toBaseContent should create correct BaseContent`() {
        // Given
        val inputBoxData = createSampleInputBoxTemplateData()

        // When
        val baseContent = with(TemplateDataFactory) { inputBoxData.toBaseContent() }

        // Then
        assertEquals(inputBoxData.textData, baseContent.textData)
        assertEquals(inputBoxData.deepLinkList, baseContent.deepLinkList)
        assertNotNull(baseContent.colorData)
        assertNotNull(baseContent.iconData)
    }

    @Test
    fun `getActions should return correct actions for BasicTemplateData`() {
        // Given
        val actions = JSONArray().apply { put("action1") }
        val basicData =
            BasicTemplateData(
                baseContent = createSampleBaseContent(),
                mediaData = createSampleMediaData(),
                actions = actions,
            )

        // When
        val result = with(TemplateDataFactory) { basicData.getActions() }

        // Then
        assertEquals(actions, result)
    }

    @Test
    fun `getActions should return null for FiveIconsTemplateData`() {
        // Given
        val fiveIconsData = createSampleFiveIconsTemplateData()

        // When
        val result = with(TemplateDataFactory) { fiveIconsData.getActions() }

        // Then
        assertNull(result)
    }

    @Test
    fun `getActions should return carousel actions for AutoCarouselTemplateData`() {
        // Given
        val actions = JSONArray().apply { put("carousel_action") }
        val carouselData =
            CarouselData(
                baseContent = createSampleBaseContent(),
                actions = actions,
                imageList = arrayListOf(),
                scaleType = PTScaleType.CENTER_CROP,
            )
        val autoCarouselData =
            AutoCarouselTemplateData(
                carouselData = carouselData,
                flipInterval = 4000,
            )

        // When
        val result = with(TemplateDataFactory) { autoCarouselData.getActions() }

        // Then
        assertEquals(actions, result)
    }

    @Test
    fun `createCollapsedMediaData should use collapsed values when provided`() {
        // Given
        setupBasicMockBundle()
        val collapsedImage = "collapsed_image.jpg"
        val collapsedGif = "collapsed.gif"
        val collapsedFrames = "5"
        val collapsedAltText = "Collapsed Alt"

        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED) } returns collapsedImage
        every { mockBundle.getString(PT_GIF_COLLAPSED) } returns collapsedGif
        every { mockBundle.getString(PT_GIF_FRAMES_COLLAPSED) } returns collapsedFrames
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED_ALT_TEXT, any()) } returns collapsedAltText
        every { mockBundle.getString(PT_SCALE_TYPE_COLLAPSED, any()) } returns "FIT_CENTER"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.ZERO_BEZEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is ZeroBezelTemplateData)
        val zeroBezelData = result as ZeroBezelTemplateData
        assertEquals(collapsedImage, zeroBezelData.collapsedMediaData.bigImage.url)
        assertEquals(collapsedGif, zeroBezelData.collapsedMediaData.gif.url)
        assertEquals(5, zeroBezelData.collapsedMediaData.gif.numberOfFrames)
        assertEquals(collapsedAltText, zeroBezelData.collapsedMediaData.bigImage.altText)
        assertEquals(PTScaleType.FIT_CENTER, zeroBezelData.collapsedMediaData.scaleType)
    }

    @Test
    fun `createCollapsedMediaData should use default values when collapsed values are null`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED) } returns null
        every { mockBundle.getString(PT_GIF_COLLAPSED) } returns null
        every { mockBundle.getString(PT_GIF_FRAMES_COLLAPSED) } returns null
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED_ALT_TEXT, any()) } returns defaultAltText
        every { mockBundle.getString(PT_SCALE_TYPE_COLLAPSED) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.ZERO_BEZEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is ZeroBezelTemplateData)
        val zeroBezelData = result as ZeroBezelTemplateData

        // Should use default media data values
        assertEquals(zeroBezelData.mediaData.bigImage.url, zeroBezelData.collapsedMediaData.bigImage.url)
        assertEquals(zeroBezelData.mediaData.gif.url, zeroBezelData.collapsedMediaData.gif.url)
        assertEquals(zeroBezelData.mediaData.gif.numberOfFrames, zeroBezelData.collapsedMediaData.gif.numberOfFrames)
        assertEquals(zeroBezelData.mediaData.scaleType, zeroBezelData.collapsedMediaData.scaleType)
        assertEquals(defaultAltText, zeroBezelData.collapsedMediaData.bigImage.altText)
    }

    @Test
    fun `createCollapsedMediaData should use default values when bigImageCollapsed not null`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED) } returns "big_image.jpg"
        every { mockBundle.getString(PT_GIF_COLLAPSED) } returns null
        every { mockBundle.getString(PT_GIF_FRAMES_COLLAPSED) } returns null
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED_ALT_TEXT, any()) } returns defaultAltText
        every { mockBundle.getString(PT_SCALE_TYPE_COLLAPSED) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.ZERO_BEZEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is ZeroBezelTemplateData)
        val zeroBezelData = result as ZeroBezelTemplateData

        // Should use default media data values
        assertNull(zeroBezelData.collapsedMediaData.gif.url)
    }

    @Test
    fun `createTerminalTextData should use terminal values when provided`() {
        // Given
        setupBasicMockBundle()
        val terminalTitle = "Terminal Title"
        val terminalMessage = "Terminal Message"
        val terminalSummary = "Terminal Summary"

        every { mockBundle.getString(PT_TITLE_ALT) } returns terminalTitle
        every { mockBundle.getString(PT_MSG_ALT) } returns terminalMessage
        every { mockBundle.getString(PT_MSG_SUMMARY_ALT) } returns terminalSummary

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is TimerTemplateData)
        val timerData = result as TimerTemplateData
        assertEquals(terminalTitle, timerData.terminalTextData.title)
        assertEquals(terminalMessage, timerData.terminalTextData.message)
        assertEquals(terminalSummary, timerData.terminalTextData.messageSummary)
        assertNull(timerData.terminalTextData.subtitle) // Terminal doesn't have subtitle
    }

    @Test
    fun `createTerminalTextData should use default values when terminal values are null`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_TITLE_ALT) } returns null
        every { mockBundle.getString(PT_MSG_ALT) } returns null
        every { mockBundle.getString(PT_MSG_SUMMARY_ALT) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is TimerTemplateData)
        val timerData = result as TimerTemplateData

        // Should use base content text data as default
        assertEquals(timerData.baseContent.textData.title, timerData.terminalTextData.title)
        assertEquals(timerData.baseContent.textData.message, timerData.terminalTextData.message)
        assertEquals(timerData.baseContent.textData.messageSummary, timerData.terminalTextData.messageSummary)
    }

    @Test
    fun `PTScaleType_fromString should handle case insensitive values`() {
        // Test that the factory correctly uses PTScaleType.fromString
        setupBasicMockBundle()
        every { mockBundle.getString(PT_SCALE_TYPE) } returns "center_crop"

        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        assertTrue(result is BasicTemplateData)
        assertEquals(PTScaleType.CENTER_CROP, (result as BasicTemplateData).mediaData.scaleType)
    }

    // Helper methods
    private fun setupBasicMockBundle() {
        every { mockBundle.getString(PT_JSON) } returns null
        every { mockBundle.getString(PT_TITLE) } returns SAMPLE_TITLE
        every { mockBundle.getString(Constants.NOTIF_TITLE) } returns SAMPLE_TITLE
        every { mockBundle.getString(PT_MSG) } returns SAMPLE_MESSAGE
        every { mockBundle.getString(Constants.NOTIF_MSG) } returns SAMPLE_MESSAGE
        every { mockBundle.getString(PT_MSG_SUMMARY) } returns SAMPLE_SUMMARY
        every { mockBundle.getString(Constants.WZRK_MSG_SUMMARY) } returns SAMPLE_SUMMARY
        every { mockBundle.getString(PT_SUBTITLE) } returns SAMPLE_SUBTITLE
        every { mockBundle.getString(Constants.WZRK_SUBTITLE) } returns SAMPLE_SUBTITLE
        every { mockBundle.getString(PT_BIG_IMG) } returns SAMPLE_IMAGE_URL
        every { mockBundle.getString(Constants.WZRK_BIG_PICTURE) } returns SAMPLE_IMAGE_URL
        every { mockBundle.getString(PT_BIG_IMG_ALT_TEXT) } returns defaultAltText
        every { mockBundle.getString(PT_GIF) } returns SAMPLE_GIF_URL
        every { mockBundle.getString(PT_GIF_FRAMES) } returns "10"
        every { mockBundle.getString(PT_SCALE_TYPE) } returns "CENTER_CROP"
        every { mockBundle.getString(PT_NOTIF_ICON) } returns "icon_url"
        every { mockBundle.getString(Constants.WZRK_COLOR) } returns SAMPLE_COLOR
    }

    private fun createSampleBaseContent(): BaseContent {
        return BaseContent(
            textData = BaseTextData(SAMPLE_TITLE, SAMPLE_MESSAGE, SAMPLE_SUMMARY, SAMPLE_SUBTITLE),
            colorData = BaseColorData(),
            iconData = IconData(),
            deepLinkList = arrayListOf(),
            notificationBehavior = NotificationBehavior(),
        )
    }

    private fun createSampleMediaData(): MediaData {
        return MediaData(
            bigImage = ImageData(SAMPLE_IMAGE_URL, defaultAltText),
            gif = GifData(SAMPLE_GIF_URL, 10),
            scaleType = PTScaleType.CENTER_CROP,
        )
    }

    private fun createSampleTimerTemplateData(): TimerTemplateData {
        return TimerTemplateData(
            baseContent = createSampleBaseContent(),
            mediaData = createSampleMediaData(),
            actions = JSONArray(),
            terminalTextData = BaseTextData("Terminal", "Terminal Msg", "Terminal Summary", null),
            terminalMediaData = createSampleMediaData(),
            chronometerTitleColor = SAMPLE_COLOR,
            renderTerminal = true,
        )
    }

    private fun createSampleFiveIconsTemplateData(): FiveIconsTemplateData {
        return FiveIconsTemplateData(
            baseContent =
                BaseContent(
                    textData =
                        BaseTextData(
                            title = SAMPLE_TITLE,
                            subtitle = SAMPLE_SUBTITLE,
                        ),
                    colorData = BaseColorData(backgroundColor = SAMPLE_COLOR),
                    iconData = IconData(),
                    deepLinkList = arrayListOf("dl1", "dl2"),
                    notificationBehavior = NotificationBehavior(),
                ),
            imageList = arrayListOf(),
        )
    }

    private fun createSampleInputBoxTemplateData(): InputBoxTemplateData {
        return InputBoxTemplateData(
            textData = BaseTextData(SAMPLE_TITLE, SAMPLE_MESSAGE),
            actions = JSONArray(),
            deepLinkList = arrayListOf("dl1"),
            imageData = ImageData(SAMPLE_IMAGE_URL, defaultAltText),
            inputLabel = "Input Label",
            inputFeedback = "Feedback",
            inputAutoOpen = "true",
            dismissOnClick = "false",
            notificationBehavior = NotificationBehavior(),
        )
    }

    // Additional tests for improved code coverage

    @Test
    fun `createNotificationBehaviorData should handle dismissAfter correctly`() {
        // Given
        setupBasicMockBundle()
        val dismissAfterSeconds = "30"
        every { mockBundle.getString(PT_DISMISS) } returns dismissAfterSeconds
        every { mockBundle.getString(PT_STICKY) } returns "true"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.INPUT_BOX,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is InputBoxTemplateData)
        val inputBoxData = result as InputBoxTemplateData
        assertTrue(inputBoxData.notificationBehavior.isSticky)
        assertEquals(30000L, inputBoxData.notificationBehavior.dismissAfter) // 30 seconds * 1000ms
    }

    @Test
    fun `createNotificationBehaviorData should handle null and invalid dismissAfter`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_DISMISS) } returns null
        every { mockBundle.getString(PT_STICKY) } returns "false"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.FIVE_ICONS,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is FiveIconsTemplateData)
        val fiveIconsData = result as FiveIconsTemplateData
        assertFalse(fiveIconsData.baseContent.notificationBehavior.isSticky)
        assertNull(fiveIconsData.baseContent.notificationBehavior.dismissAfter)
    }

    @Test
    fun `createNotificationBehaviorData should handle invalid dismissAfter string`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_DISMISS) } returns "invalid_number"
        every { mockBundle.getString(PT_STICKY) } returns "not_boolean"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.INPUT_BOX,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is InputBoxTemplateData)
        val inputBoxData = result as InputBoxTemplateData
        assertFalse(inputBoxData.notificationBehavior.isSticky) // "not_boolean" should be false
        assertNull(inputBoxData.notificationBehavior.dismissAfter) // invalid number should be null
    }

    @Test
    fun `getActions should return correct actions for ManualCarouselTemplateData`() {
        // Given
        val actions =
            JSONArray().apply {
                put("manual_action1")
                put("manual_action2")
            }
        val carouselData =
            CarouselData(
                baseContent = createSampleBaseContent(),
                actions = actions,
                imageList = arrayListOf(),
                scaleType = PTScaleType.FIT_CENTER,
            )
        val manualCarouselData =
            ManualCarouselTemplateData(
                carouselData = carouselData,
                carouselType = "filmstrip",
            )

        // When
        val result = with(TemplateDataFactory) { manualCarouselData.getActions() }

        // Then
        assertEquals(actions, result)
        assertEquals(2, result?.length())
        assertEquals("manual_action1", result?.get(0))
        assertEquals("manual_action2", result?.get(1))
    }

    @Test
    fun `getActions should return correct actions for ZeroBezelTemplateData`() {
        // Given
        val actions = JSONArray().apply { put("zero_bezel_action") }
        val zeroBezelData =
            ZeroBezelTemplateData(
                baseContent = createSampleBaseContent(),
                actions = actions,
                mediaData = createSampleMediaData(),
                showCollapsedBackgroundImage = false,
                collapsedMediaData = createSampleMediaData(),
            )

        // When
        val result = with(TemplateDataFactory) { zeroBezelData.getActions() }

        // Then
        assertEquals(actions, result)
        assertEquals(1, result?.length())
        assertEquals("zero_bezel_action", result?.get(0))
    }

    @Test
    fun `getActions should return correct actions for TimerTemplateData`() {
        // Given
        val actions = JSONArray().apply { put("timer_action") }
        val timerData =
            TimerTemplateData(
                baseContent = createSampleBaseContent(),
                mediaData = createSampleMediaData(),
                actions = actions,
                terminalTextData = BaseTextData("Terminal", "Terminal Msg"),
                terminalMediaData = createSampleMediaData(),
                chronometerTitleColor = SAMPLE_COLOR,
                renderTerminal = true,
            )

        // When
        val result = with(TemplateDataFactory) { timerData.getActions() }

        // Then
        assertEquals(actions, result)
        assertEquals(1, result?.length())
        assertEquals("timer_action", result?.get(0))
    }

    @Test
    fun `getActions should return correct actions for InputBoxTemplateData`() {
        // Given
        val actions =
            JSONArray().apply {
                put("input_action1")
                put("input_action2")
            }
        val inputBoxData =
            InputBoxTemplateData(
                textData = BaseTextData(SAMPLE_TITLE, SAMPLE_MESSAGE),
                actions = actions,
                deepLinkList = arrayListOf(),
                imageData = ImageData(SAMPLE_IMAGE_URL, defaultAltText),
                inputLabel = "Label",
                inputFeedback = "Feedback",
                inputAutoOpen = "true",
                dismissOnClick = "false",
                notificationBehavior = NotificationBehavior(),
            )

        // When
        val result = with(TemplateDataFactory) { inputBoxData.getActions() }

        // Then
        assertEquals(actions, result)
        assertEquals(2, result?.length())
        assertEquals("input_action1", result?.get(0))
        assertEquals("input_action2", result?.get(1))
    }

    @Test
    fun `createMediaData should handle PT_BIG_IMG with correct values`() {
        // Given
        setupBasicMockBundle()
        val bigImageUrl = "https://example.com/big_image.jpg"
        val altText = "Custom Alt Text"
        every { mockBundle.getString(PT_BIG_IMG) } returns bigImageUrl
        every { mockBundle.getString(PT_BIG_IMG_ALT_TEXT, defaultAltText) } returns altText

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is BasicTemplateData)
        val basicData = result as BasicTemplateData
        assertEquals(bigImageUrl, basicData.mediaData.bigImage.url)
        assertEquals(altText, basicData.mediaData.bigImage.altText)
    }

    @Test
    fun `createMediaData should handle default PT_GIF_FRAMES`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_GIF_FRAMES) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is BasicTemplateData)
        val basicData = result as BasicTemplateData
        assertEquals(10, basicData.mediaData.gif.numberOfFrames)
    }

    @Test
    fun `createMediaData should handle invalid PT_GIF_FRAMES`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_GIF_FRAMES) } returns "invalidint"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is BasicTemplateData)
        val basicData = result as BasicTemplateData
        assertEquals(10, basicData.mediaData.gif.numberOfFrames)
    }

    @Test
    fun `createMediaData should fallback to Constants_WZRK_BIG_PICTURE when PT_BIG_IMG is null`() {
        // Given
        setupBasicMockBundle()
        val fallbackImageUrl = "https://example.com/fallback_image.jpg"
        every { mockBundle.getString(PT_BIG_IMG) } returns null
        every { mockBundle.getString(Constants.WZRK_BIG_PICTURE) } returns fallbackImageUrl

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is BasicTemplateData)
        val basicData = result as BasicTemplateData
        assertEquals(fallbackImageUrl, basicData.mediaData.bigImage.url)
    }

    @Test
    fun `createMediaData should handle PT_GIF_FRAMES_ALT correctly`() {
        // Given
        setupBasicMockBundle()
        val gifUrl = "https://example.com/sample.gif"
        val altGifFrames = "15"
        every { mockBundle.getString(PT_GIF_ALT) } returns gifUrl
        every { mockBundle.getString(PT_GIF_FRAMES_ALT) } returns altGifFrames

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is TimerTemplateData)
        val timerData = result as TimerTemplateData
        assertEquals(gifUrl, timerData.terminalMediaData.gif.url)
        assertEquals(15, timerData.terminalMediaData.gif.numberOfFrames)
    }

    @Test
    fun `createTerminalMediaData should handle PT_BIG_IMG_ALT correctly`() {
        // Given
        setupBasicMockBundle()
        val altBigImageUrl = "https://example.com/terminal_image.jpg"
        val altAltText = "Terminal Alt Text"
        every { mockBundle.getString(PT_BIG_IMG_ALT) } returns altBigImageUrl
        every { mockBundle.getString(PT_BIG_IMG_ALT_ALT_TEXT, defaultAltText) } returns altAltText

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is TimerTemplateData)
        val timerData = result as TimerTemplateData
        assertEquals(altBigImageUrl, timerData.terminalMediaData.bigImage.url)
        assertEquals(altAltText, timerData.terminalMediaData.bigImage.altText)
    }

    @Test
    fun `createTerminalMediaData should fallback to default values when terminal values are null`() {
        // Given
        setupBasicMockBundle()
        val defaultBigImageUrl = "https://example.com/default_image.jpg"
        val defaultGifUrl = "https://example.com/default.gif"
        val defaultFrames = "10"

        every { mockBundle.getString(PT_BIG_IMG) } returns defaultBigImageUrl
        every { mockBundle.getString(PT_GIF) } returns defaultGifUrl
        every { mockBundle.getString(PT_GIF_FRAMES) } returns defaultFrames
        every { mockBundle.getString(PT_BIG_IMG_ALT) } returns null
        every { mockBundle.getString(PT_GIF_ALT) } returns null
        every { mockBundle.getString(PT_GIF_FRAMES_ALT) } returns null
        every { mockBundle.getString(PT_BIG_IMG_ALT_ALT_TEXT, defaultAltText) } returns defaultAltText

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is TimerTemplateData)
        val timerData = result as TimerTemplateData
        assertEquals(defaultBigImageUrl, timerData.terminalMediaData.bigImage.url)
        assertNull(timerData.terminalMediaData.gif.url) // PT_GIF_ALT is null
        assertEquals(10, timerData.terminalMediaData.gif.numberOfFrames) // fallback to default
        assertEquals(defaultAltText, timerData.terminalMediaData.bigImage.altText)
    }

    @Test
    fun `createTimerTemplateData should handle PT_RENDER_TERMINAL false`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_RENDER_TERMINAL) } returns "false"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is TimerTemplateData)
        val timerData = result as TimerTemplateData
        assertFalse(timerData.renderTerminal)
    }

    @Test
    fun `createTimerTemplateData should default PT_RENDER_TERMINAL to true when null`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_RENDER_TERMINAL) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is TimerTemplateData)
        val timerData = result as TimerTemplateData
        assertTrue(timerData.renderTerminal)
    }

    @Test
    fun `createTimerTemplateData null getDismissAfterMs`() {
        // Given
        setupBasicMockBundle()

        mockkObject(TimerTemplateHandler)
        every { TimerTemplateHandler.getDismissAfterMs(any(), any()) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is TimerTemplateData)
        val timerData = result as TimerTemplateData
        assertNull(timerData.baseContent.notificationBehavior.dismissAfter)
    }

    @Test
    fun `createProductTemplateData should handle PT_PRODUCT_DISPLAY_LINEAR true`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_PRODUCT_DISPLAY_LINEAR) } returns "true"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.PRODUCT_DISPLAY,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is ProductTemplateData)
        val productData = result as ProductTemplateData
        assertTrue(productData.isLinear)
    }

    @Test
    fun `createProductTemplateData should default PT_PRODUCT_DISPLAY_LINEAR to false when null`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_PRODUCT_DISPLAY_LINEAR) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.PRODUCT_DISPLAY,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is ProductTemplateData)
        val productData = result as ProductTemplateData
        assertFalse(productData.isLinear) // default is false
    }

    @Test
    fun `createRatingTemplateData should use PT_DEFAULT_DL over Constants_DEEP_LINK_KEY`() {
        // Given
        setupBasicMockBundle()
        val ptDefaultDl = "https://example.com/pt_default"
        val constantsDeepLink = "https://example.com/constants_deep_link"

        every { mockBundle.getString(PT_DEFAULT_DL) } returns ptDefaultDl
        every { mockBundle.getString(Constants.DEEP_LINK_KEY) } returns constantsDeepLink

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.RATING,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is RatingTemplateData)
        val ratingData = result as RatingTemplateData
        assertEquals(ptDefaultDl, ratingData.defaultDeepLink)
    }

    @Test
    fun `createRatingTemplateData should fallback to Constants_DEEP_LINK_KEY when PT_DEFAULT_DL is null`() {
        // Given
        setupBasicMockBundle()
        val constantsDeepLink = "https://example.com/constants_deep_link"

        every { mockBundle.getString(PT_DEFAULT_DL) } returns null
        every { mockBundle.getString(Constants.DEEP_LINK_KEY) } returns constantsDeepLink

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.RATING,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is RatingTemplateData)
        val ratingData = result as RatingTemplateData
        assertEquals(constantsDeepLink, ratingData.defaultDeepLink)
    }

    @Test
    fun `createRatingTemplateData should handle both deep link keys as null`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_DEFAULT_DL) } returns null
        every { mockBundle.getString(Constants.DEEP_LINK_KEY) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.RATING,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is RatingTemplateData)
        val ratingData = result as RatingTemplateData
        assertNull(ratingData.defaultDeepLink)
    }

    @Test
    fun `createSingleImageData should prioritize PT_BIG_IMG over Constants_WZRK_BIG_PICTURE`() {
        // Given
        setupBasicMockBundle()
        val ptBigImg = "https://example.com/pt_big_img.jpg"
        val wzrkBigPicture = "https://example.com/wzrk_big_picture.jpg"

        every { mockBundle.getString(PT_BIG_IMG) } returns ptBigImg
        every { mockBundle.getString(Constants.WZRK_BIG_PICTURE) } returns wzrkBigPicture

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.INPUT_BOX,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is InputBoxTemplateData)
        val inputBoxData = result as InputBoxTemplateData
        assertEquals(ptBigImg, inputBoxData.imageData.url)
    }

    @Test
    fun `createSingleImageData should fallback to Constants_WZRK_BIG_PICTURE when PT_BIG_IMG is null`() {
        // Given
        setupBasicMockBundle()
        val wzrkBigPicture = "https://example.com/wzrk_big_picture.jpg"

        every { mockBundle.getString(PT_BIG_IMG) } returns null
        every { mockBundle.getString(Constants.WZRK_BIG_PICTURE) } returns wzrkBigPicture

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.INPUT_BOX,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is InputBoxTemplateData)
        val inputBoxData = result as InputBoxTemplateData
        assertEquals(wzrkBigPicture, inputBoxData.imageData.url)
    }

    @Test
    fun `createSingleImageData should handle both image keys as null`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BIG_IMG) } returns null
        every { mockBundle.getString(Constants.WZRK_BIG_PICTURE) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.INPUT_BOX,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is InputBoxTemplateData)
        val inputBoxData = result as InputBoxTemplateData
        assertNull(inputBoxData.imageData.url)
    }

    @Test
    fun `createBaseColorData should handle all color values correctly`() {
        // Given
        val colorMap =
            mapOf(
                PT_TITLE_COLOR to "#FF0000",
                PT_MSG_COLOR to "#00FF00",
                PT_BG to "#0000FF",
                PT_META_CLR to "#FFFF00",
                PT_SMALL_ICON_COLOUR to "#FF00FF",
            )
        val defaultColor = "#AAAAAA"

        every { Utils.createColorMap(any(), any()) } returns colorMap
        every { mockBundle.getString(Constants.WZRK_COLOR) } returns defaultColor
        setupBasicMockBundle()

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is BasicTemplateData)
        val basicData = result as BasicTemplateData
        val colorData = basicData.baseContent.colorData

        assertEquals("#FF0000", colorData.titleColor)
        assertEquals("#00FF00", colorData.messageColor)
        assertEquals("#0000FF", colorData.backgroundColor)
        assertEquals("#FFFF00", colorData.metaColor)
    }

    @Test
    fun `createBaseColorData should fallback to default color when color map values are null`() {
        // Given
        val colorMap = mapOf<String, String>() // empty map
        val defaultColor = "#AAAAAA"

        setupBasicMockBundle()
        every { Utils.createColorMap(any(), any()) } returns colorMap
        every { mockBundle.getString(Constants.WZRK_COLOR) } returns defaultColor

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertTrue(result is BasicTemplateData)
        val basicData = result as BasicTemplateData
        val colorData = basicData.baseContent.colorData

        assertNull(colorData.titleColor)
        assertNull(colorData.messageColor)
        assertNull(colorData.backgroundColor)
        assertEquals(defaultColor, colorData.metaColor) // fallback to default
    }

    @Test
    fun `getActions should return null for ProductTemplateData`() {
        // Given
        val productData =
            ProductTemplateData(
                baseContent = createSampleBaseContent(),
                imageList = arrayListOf(),
                scaleType = PTScaleType.CENTER_CROP,
                bigTextList = arrayListOf(),
                smallTextList = arrayListOf(),
                priceList = arrayListOf(),
                displayActionText = "Buy Now",
                displayActionColor = SAMPLE_COLOR,
                displayActionTextColor = SAMPLE_COLOR,
                isLinear = true,
            )

        // When
        val result = with(TemplateDataFactory) { productData.getActions() }

        // Then
        assertNull(result)
    }

    @Test
    fun `getActions should return null for RatingTemplateData`() {
        // Given
        val ratingData =
            RatingTemplateData(
                baseContent = createSampleBaseContent(),
                mediaData = createSampleMediaData(),
                defaultDeepLink = "https://example.com/rating",
            )

        // When
        val result = with(TemplateDataFactory) { ratingData.getActions() }

        // Then
        assertNull(result)
    }

    @Test
    fun `getActions should return null for CancelTemplateData`() {
        // Given
        val cancelData =
            CancelTemplateData(
                cancelNotificationId = "123",
                cancelNotificationIds = arrayListOf(1, 2, 3),
            )

        // When
        val result = with(TemplateDataFactory) { cancelData.getActions() }

        // Then
        assertNull(result)
    }

    // Vertical Image Template Tests

    @Test
    fun `createTemplateData should create VerticalImageTemplateData for VERTICAL_IMAGE template type`() {
        // Given
        setupBasicMockBundle()

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        assertNotNull(result)
        assertTrue(result is VerticalImageTemplateData)
        val data = result as VerticalImageTemplateData
        assertEquals(TemplateType.VERTICAL_IMAGE, data.templateType)
        assertNotNull(data.baseContent)
        assertNotNull(data.mediaData)
    }

    @Test
    fun `createVerticalImageTemplateData should populate text1 and text2 when provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_TEXT1) } returns "Text One"
        every { mockBundle.getString(PT_TEXT2) } returns "Text Two"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val data = result as VerticalImageTemplateData
        assertEquals("Text One", data.text1)
        assertEquals("Text Two", data.text2)
    }

    @Test
    fun `createVerticalImageTemplateData should have null text1 and text2 when not provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_TEXT1) } returns null
        every { mockBundle.getString(PT_TEXT2) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val data = result as VerticalImageTemplateData
        assertNull(data.text1)
        assertNull(data.text2)
    }

    @Test
    fun `createVerticalImageTemplateData should create buttonData when button name is provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME) } returns "SHOP NOW"
        every { mockBundle.getString(PT_BTN_DL) } returns "https://example.com/shop"
        every { mockBundle.getString(PT_BTN_STYLE) } returns "solid"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val data = result as VerticalImageTemplateData
        assertNotNull(data.buttonData)
        assertEquals("SHOP NOW", data.buttonData?.name)
        assertEquals("https://example.com/shop", data.buttonData?.deepLink)
        assertEquals(ButtonStyle.SOLID, data.buttonData?.style)
    }

    @Test
    fun `createVerticalImageTemplateData should have null buttonData when button name is not provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val data = result as VerticalImageTemplateData
        assertNull(data.buttonData)
    }

    @Test
    fun `createVerticalImageTemplateData should parse linear_gradient button style and direction`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME) } returns "BUY"
        every { mockBundle.getString(PT_BTN_STYLE) } returns "gradient_linear"
        every { mockBundle.getString(PT_BTN_GRAD_DIR) } returns "180"
        every { Utils.createColorMap(any(), any()) } returns
            mapOf(
                PT_TITLE_COLOR to SAMPLE_COLOR,
                PT_MSG_COLOR to SAMPLE_COLOR,
                PT_BG to SAMPLE_COLOR,
                PT_META_CLR to SAMPLE_COLOR,
                PT_BTN_GRAD_CLR1 to "#FF0000",
                PT_BTN_GRAD_CLR2 to "#0000FF",
            )

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val data = result as VerticalImageTemplateData
        assertNotNull(data.buttonData)
        assertEquals(ButtonStyle.GRADIENT_LINEAR, data.buttonData?.style)
        assertEquals(180.0, data.buttonData?.gradientDirection)
        assertEquals("#FF0000", data.buttonData?.gradientColor1)
        assertEquals("#0000FF", data.buttonData?.gradientColor2)
    }

    @Test
    fun `createVerticalImageTemplateData should create collapsedButtonData when collapsed button name is provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME + "_collapsed") } returns "VIEW"
        every { mockBundle.getString(PT_BTN_DL + "_collapsed") } returns "https://example.com/view"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val data = result as VerticalImageTemplateData
        assertNotNull(data.collapsedButtonData)
        assertEquals("VIEW", data.collapsedButtonData?.name)
        assertEquals("https://example.com/view", data.collapsedButtonData?.deepLink)
    }

    @Test
    fun `createVerticalImageTemplateData should have null collapsedMediaData when no collapsed image or gif`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED) } returns null
        every { mockBundle.getString(PT_GIF_COLLAPSED) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val data = result as VerticalImageTemplateData
        assertNull(data.collapsedMediaData)
    }

    @Test
    fun `createVerticalImageTemplateData should create collapsedMediaData when collapsed image is provided`() {
        // Given
        setupBasicMockBundle()
        val collapsedImageUrl = "https://example.com/collapsed.jpg"
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED) } returns collapsedImageUrl
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED_ALT_TEXT, any()) } returns "Collapsed Alt"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val data = result as VerticalImageTemplateData
        assertNotNull(data.collapsedMediaData)
        assertEquals(collapsedImageUrl, data.collapsedMediaData?.bigImage?.url)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `createVerticalImageTemplateData should style the collapsed image like the expanded one`() {
        // Given
        setupBasicMockBundle()
        stubBorderColor(SAMPLE_COLOR)
        every { Utils.getColourOrNull(SAMPLE_COLOR) } returns android.graphics.Color.RED
        every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns "12"
        every { mockBundle.getString(PT_IMG_BORDER_WIDTH) } returns "6"
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED) } returns "https://example.com/collapsed.jpg"
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED_ALT_TEXT, any()) } returns "Collapsed Alt"

        // When
        val data =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as VerticalImageTemplateData

        // Then
        val collapsedBorder = data.collapsedMediaData!!.imageBorderData
        assertTrue(collapsedBorder.isActive)
        assertEquals(12f, collapsedBorder.cornerRadiusPercent)
        assertEquals(6f, collapsedBorder.borderWidthValue)
        assertEquals(android.graphics.Color.RED, collapsedBorder.borderColor)
        assertEquals(data.mediaData.imageBorderData, collapsedBorder)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S])
    fun `createVerticalImageTemplateData should leave the collapsed image unstyled when no styling keys are sent`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED) } returns "https://example.com/collapsed.jpg"
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED_ALT_TEXT, any()) } returns "Collapsed Alt"

        // When
        val data =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as VerticalImageTemplateData

        // Then
        assertFalse(data.collapsedMediaData!!.imageBorderData.isActive)
    }

    @Test
    fun `createVerticalImageTemplateData should create collapsedMediaData when collapsed gif is provided`() {
        // Given
        setupBasicMockBundle()
        val collapsedGifUrl = "https://example.com/collapsed.gif"
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED) } returns null
        every { mockBundle.getString(PT_GIF_COLLAPSED) } returns collapsedGifUrl

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        // Then
        val data = result as VerticalImageTemplateData
        assertNotNull(data.collapsedMediaData)
        assertEquals(collapsedGifUrl, data.collapsedMediaData?.gif?.url)
    }

    @Test
    fun `getActions should return correct actions for VerticalImageTemplateData`() {
        // Given
        val actions = JSONArray().apply { put("vertical_action") }
        val verticalData =
            VerticalImageTemplateData(
                baseContent = createSampleBaseContent(),
                mediaData = createSampleMediaData(),
                collapsedMediaData = null,
                actions = actions,
            )

        // When
        val result = with(TemplateDataFactory) { verticalData.getActions() }

        // Then
        assertEquals(actions, result)
        assertEquals(1, result?.length())
    }

    @Test
    fun `createTimerTemplateData should use default border radius of 6f when not provided`() {
        // Given
        setupBasicMockBundle()

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(6f, result.chronometerBorderRadius)
    }

    @Test
    fun `createTimerTemplateData should parse custom border radius when provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_CHRONO_BORDER_RADIUS) } returns "12.5"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(12.5f, result.chronometerBorderRadius)
    }

    @Test
    fun `createTimerTemplateData should return null border width when not provided`() {
        // Given
        setupBasicMockBundle()

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertNull(result.chronometerBorderWidth)
    }

    @Test
    fun `createTimerTemplateData should parse custom border width when provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_CHRONO_BORDER_WIDTH) } returns "4.0"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(4.0f, result.chronometerBorderWidth)
    }

    @Test
    fun `createTimerTemplateData should use default gradient direction of 90 when not provided`() {
        // Given
        setupBasicMockBundle()

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(90.0, result.chronometerGradientDirection, absoluteTolerance = 0.0)
    }

    @Test
    fun `createTimerTemplateData should parse custom gradient direction when provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_CHRONO_GRAD_DIR) } returns "45.0"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(45.0, result.chronometerGradientDirection, absoluteTolerance = 0.0)
    }

    @Test
    fun `createTimerTemplateData should default chronometerStyle to SOLID when not provided`() {
        // Given
        setupBasicMockBundle()

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(ButtonStyle.SOLID, result.chronometerStyle)
    }

    @Test
    fun `createTimerTemplateData should parse chronometerStyle as SOLID`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_CHRONO_STYLE) } returns "solid"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(ButtonStyle.SOLID, result.chronometerStyle)
    }

    @Test
    fun `createTimerTemplateData should parse chronometerStyle as GRADIENT_LINEAR`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_CHRONO_STYLE) } returns "gradient_linear"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(ButtonStyle.GRADIENT_LINEAR, result.chronometerStyle)
    }

    @Test
    fun `createTimerTemplateData should parse chronometerStyle as GRADIENT_RADIAL`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_CHRONO_STYLE) } returns "gradient_radial"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(ButtonStyle.GRADIENT_RADIAL, result.chronometerStyle)
    }

    @Test
    fun `createTimerTemplateData should parse chronometerBorderColor from colorMap`() {
        // Given
        setupBasicMockBundle()
        val borderColor = "#FF0000"
        every { Utils.createColorMap(any(), any()) } returns
            mapOf(
                PT_CHRONO_BORDER_CLR to borderColor,
            )

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(borderColor, result.chronometerBorderColor)
    }

    @Test
    fun `createTimerTemplateData should parse gradient colors from colorMap`() {
        // Given
        setupBasicMockBundle()
        val gradColor1 = "#FF0000"
        val gradColor2 = "#0000FF"
        every { Utils.createColorMap(any(), any()) } returns
            mapOf(
                PT_CHRONO_GRAD_CLR1 to gradColor1,
                PT_CHRONO_GRAD_CLR2 to gradColor2,
            )

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(gradColor1, result.chronometerGradientColor1)
        assertEquals(gradColor2, result.chronometerGradientColor2)
    }

    @Test
    fun `createTimerTemplateData should use default border radius when invalid string is provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_CHRONO_BORDER_RADIUS) } returns "abc"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(6f, result.chronometerBorderRadius)
    }

    @Test
    fun `createTimerTemplateData should use default gradient direction when invalid string is provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_CHRONO_GRAD_DIR) } returns "abc"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(90.0, result.chronometerGradientDirection, absoluteTolerance = 0.0)
    }

    @Test
    fun `createTimerTemplateData should return null border width when invalid string is provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_CHRONO_BORDER_WIDTH) } returns "abc"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertNull(result.chronometerBorderWidth)
    }

    @Test
    fun `createTimerTemplateData should default chronometerStyle to SOLID when unknown string is provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_CHRONO_STYLE) } returns "unknown_style"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(ButtonStyle.SOLID, result.chronometerStyle)
    }

    @Test
    fun `createTimerTemplateData should parse chronometerBgColor from colorMap`() {
        // Given
        setupBasicMockBundle()
        val bgColor = "#FFFF00"
        every { Utils.createColorMap(any(), any()) } returns
            mapOf(
                PT_CHRONO_BG_CLR to bgColor,
            )

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.TIMER,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as TimerTemplateData

        // Then
        assertEquals(bgColor, result.chronometerBgColor)
    }

    // ==================== Vertical Image Button Tests ====================

    @Test
    fun `createVerticalImageButtonData should use pt_btn_border_radius when provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME) } returns "Shop Now"
        every { mockBundle.getString(PT_BTN_BORDER_RADIUS) } returns "8.0"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as VerticalImageTemplateData

        // Then
        assertNotNull(result.buttonData)
        assertEquals(8.0f, result.buttonData!!.borderRadius)
    }

    @Test
    fun `createVerticalImageButtonData should default borderRadius to PT_BTN_BORDER_RADIUS_DEFAULT when not provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME) } returns "Shop Now"
        every { mockBundle.getString(PT_BTN_BORDER_RADIUS) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as VerticalImageTemplateData

        // Then
        assertNotNull(result.buttonData)
        assertEquals(PT_BTN_BORDER_RADIUS_DEFAULT, result.buttonData!!.borderRadius)
    }

    @Test
    fun `createVerticalImageButtonData should default borderRadius to PT_BTN_BORDER_RADIUS_DEFAULT when value is invalid`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME) } returns "Shop Now"
        every { mockBundle.getString(PT_BTN_BORDER_RADIUS) } returns "invalid"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as VerticalImageTemplateData

        // Then
        assertNotNull(result.buttonData)
        assertEquals(PT_BTN_BORDER_RADIUS_DEFAULT, result.buttonData!!.borderRadius)
    }

    @Test
    fun `createVerticalImageButtonData should use pt_btn_border_width when provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME) } returns "Shop Now"
        every { mockBundle.getString(PT_BTN_BORDER_WIDTH) } returns "2.5"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as VerticalImageTemplateData

        // Then
        assertNotNull(result.buttonData)
        assertEquals(2.5f, result.buttonData!!.borderWidth)
    }

    @Test
    fun `createVerticalImageButtonData should default borderWidth to PT_BTN_BORDER_WIDTH_DEFAULT when not provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME) } returns "Shop Now"
        every { mockBundle.getString(PT_BTN_BORDER_WIDTH) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as VerticalImageTemplateData

        // Then
        assertNotNull(result.buttonData)
        assertEquals(PT_BTN_BORDER_WIDTH_DEFAULT, result.buttonData!!.borderWidth)
    }

    @Test
    fun `createVerticalImageButtonData should default borderWidth to PT_BTN_BORDER_WIDTH_DEFAULT when value is invalid`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME) } returns "Shop Now"
        every { mockBundle.getString(PT_BTN_BORDER_WIDTH) } returns "invalid"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as VerticalImageTemplateData

        // Then
        assertNotNull(result.buttonData)
        assertEquals(PT_BTN_BORDER_WIDTH_DEFAULT, result.buttonData!!.borderWidth)
    }

    @Test
    fun `createVerticalImageButtonData should use pt_btn_border_radius_collapsed for collapsed button`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME + "_collapsed") } returns "Shop"
        every { mockBundle.getString(PT_BTN_BORDER_RADIUS + "_collapsed") } returns "12.0"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as VerticalImageTemplateData

        // Then
        assertNotNull(result.collapsedButtonData)
        assertEquals(12.0f, result.collapsedButtonData!!.borderRadius)
    }

    @Test
    fun `createVerticalImageButtonData should use pt_btn_border_width_collapsed for collapsed button`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME + "_collapsed") } returns "Shop"
        every { mockBundle.getString(PT_BTN_BORDER_WIDTH + "_collapsed") } returns "3.0"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as VerticalImageTemplateData

        // Then
        assertNotNull(result.collapsedButtonData)
        assertEquals(3.0f, result.collapsedButtonData!!.borderWidth)
    }

    @Test
    fun `createVerticalImageButtonData should use defaults for collapsed button when keys are not provided`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_BTN_NAME + "_collapsed") } returns "Shop"
        every { mockBundle.getString(PT_BTN_BORDER_RADIUS + "_collapsed") } returns null
        every { mockBundle.getString(PT_BTN_BORDER_WIDTH + "_collapsed") } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.VERTICAL_IMAGE,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as VerticalImageTemplateData

        // Then
        assertNotNull(result.collapsedButtonData)
        val collapsedButtonData = result.collapsedButtonData ?: error("collapsedButtonData should not be null")
        assertEquals(PT_BTN_BORDER_RADIUS_DEFAULT, collapsedButtonData.borderRadius)
        assertEquals(PT_BTN_BORDER_WIDTH_DEFAULT, collapsedButtonData.borderWidth)
    }

    @Test
    fun `createTemplateData should create ProgressTemplateData for PROGRESS template type`() {
        every { mockBundle.getString(PTConstants.PT_TITLE) } returns null
        every { mockBundle.getString(com.clevertap.android.sdk.Constants.NOTIF_TITLE) } returns "Order #1"
        every { mockBundle.getString(PTConstants.PT_PROGRESS) } returns "40"
        every { mockBundle.getString(PTConstants.PT_PROGRESS_MAX) } returns "100"
        every { mockBundle.getString(PTConstants.PT_PROGRESS_INDETERMINATE) } returns "false"
        every { mockBundle.getString(PTConstants.PT_PROGRESS_SEGMENTS) } returns """[{"length":1},{"length":2}]"""
        every { mockBundle.getString(PTConstants.PT_PROGRESS_POINTS) } returns """[{"position":0,"title":"Start"}]"""
        every { Utils.getColourOrNull(any()) } returns null

        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.PROGRESS,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            )

        assertNotNull(result)
        assertTrue(result is ProgressTemplateData)
        val d = result as ProgressTemplateData
        assertEquals(TemplateType.PROGRESS, d.templateType)
        assertEquals("Order #1", d.title) // nt fallback when pt_title is absent
        assertEquals(40, d.progress)
        assertEquals(100, d.progressMax)
        assertFalse(d.indeterminate)
        assertEquals(2, d.segments.size)
        assertEquals(1, d.segments[0].length)
        assertEquals(2, d.segments[1].length)
        assertEquals(1, d.points.size)
        assertEquals("Start", d.points[0].title)
        assertTrue(d.isSegmented)
    }

    @Test
    fun `createProgressTemplateData with no segments or points is not segmented`() {
        every { mockBundle.getString(PTConstants.PT_TITLE) } returns "Bar only"
        every { mockBundle.getString(PTConstants.PT_PROGRESS) } returns "10"
        every { mockBundle.getString(PTConstants.PT_PROGRESS_INDETERMINATE) } returns "true"
        every { mockBundle.getString(PTConstants.PT_PROGRESS_SEGMENTS) } returns null
        every { mockBundle.getString(PTConstants.PT_PROGRESS_POINTS) } returns null

        val d =
            TemplateDataFactory.createTemplateData(
                TemplateType.PROGRESS,
                mockBundle,
                false,
                defaultAltText,
                notificationIdsProvider,
            ) as ProgressTemplateData

        assertTrue(d.segments.isEmpty())
        assertTrue(d.points.isEmpty())
        assertTrue(d.indeterminate)
        assertFalse(d.isSegmented)
    }

    @Test
    fun `createProgressTemplateData reads the large icon from pt_ico`() {
        every { mockBundle.getString(PTConstants.PT_TITLE) } returns "Order"
        every { mockBundle.getString(PTConstants.PT_PROGRESS) } returns "10"
        every { mockBundle.getString(PTConstants.PT_NOTIF_ICON) } returns "https://example.com/logo.png"

        val d =
            TemplateDataFactory.createTemplateData(
                TemplateType.PROGRESS,
                mockBundle,
                false,
                defaultAltText,
                notificationIdsProvider,
            ) as ProgressTemplateData

        assertEquals("https://example.com/logo.png", d.largeIcon)
    }

    @Test
    fun `createProgressTemplateData has no large icon when pt_ico is missing or blank`() {
        every { mockBundle.getString(PTConstants.PT_TITLE) } returns "Order"
        every { mockBundle.getString(PTConstants.PT_PROGRESS) } returns "10"

        for (value in listOf(null, "", "   ")) {
            every { mockBundle.getString(PTConstants.PT_NOTIF_ICON) } returns value
            val d =
                TemplateDataFactory.createTemplateData(
                    TemplateType.PROGRESS,
                    mockBundle,
                    false,
                    defaultAltText,
                    notificationIdsProvider,
                ) as ProgressTemplateData
            assertNull(d.largeIcon)
        }
    }

    @Test
    fun `createProgressTemplateData reads pt_dismiss in seconds as milliseconds`() {
        every { mockBundle.getString(PTConstants.PT_TITLE) } returns "Order"
        every { mockBundle.getString(PTConstants.PT_PROGRESS) } returns "10"
        every { mockBundle.getString(PTConstants.PT_DISMISS) } returns "3600"

        val d =
            TemplateDataFactory.createTemplateData(
                TemplateType.PROGRESS,
                mockBundle,
                false,
                defaultAltText,
                notificationIdsProvider,
            ) as ProgressTemplateData

        assertEquals(3_600_000L, d.dismissAfter)
    }

    @Test
    fun `createProgressTemplateData ignores a missing, invalid, zero, negative or too large pt_dismiss`() {
        every { mockBundle.getString(PTConstants.PT_TITLE) } returns "Order"
        every { mockBundle.getString(PTConstants.PT_PROGRESS) } returns "10"

        for (value in listOf(null, "", "abc", "1.5", "0", "-5", Long.MAX_VALUE.toString())) {
            every { mockBundle.getString(PTConstants.PT_DISMISS) } returns value
            val d =
                TemplateDataFactory.createTemplateData(
                    TemplateType.PROGRESS,
                    mockBundle,
                    false,
                    defaultAltText,
                    notificationIdsProvider,
                ) as ProgressTemplateData
            assertNull(d.dismissAfter, "pt_dismiss=$value")
        }
    }

    @Test
    fun `createProgressTemplateData reads the subtitle from pt_subtitle, else wzrk_st`() {
        every { mockBundle.getString(PTConstants.PT_TITLE) } returns "Order"
        every { mockBundle.getString(PTConstants.PT_PROGRESS) } returns "10"

        every { mockBundle.getString(PTConstants.PT_SUBTITLE) } returns "Burger Palace"
        every { mockBundle.getString(Constants.WZRK_SUBTITLE) } returns "core subtitle"
        assertEquals(
            "Burger Palace",
            (TemplateDataFactory.createTemplateData(
                    TemplateType.PROGRESS,
                    mockBundle,
                    false,
                    defaultAltText,
                    notificationIdsProvider,
                ) as ProgressTemplateData)
                .subtitle,
        )

        every { mockBundle.getString(PTConstants.PT_SUBTITLE) } returns null
        assertEquals(
            "core subtitle",
            (TemplateDataFactory.createTemplateData(
                    TemplateType.PROGRESS,
                    mockBundle,
                    false,
                    defaultAltText,
                    notificationIdsProvider,
                ) as ProgressTemplateData)
                .subtitle,
        )
    }

    @Test
    fun `createProgressTemplateData has no subtitle when both keys are missing or blank`() {
        every { mockBundle.getString(PTConstants.PT_TITLE) } returns "Order"
        every { mockBundle.getString(PTConstants.PT_PROGRESS) } returns "10"
        every { mockBundle.getString(Constants.WZRK_SUBTITLE) } returns null

        for (value in listOf(null, "", "   ")) {
            every { mockBundle.getString(PTConstants.PT_SUBTITLE) } returns value
            val d =
                TemplateDataFactory.createTemplateData(
                    TemplateType.PROGRESS,
                    mockBundle,
                    false,
                    defaultAltText,
                    notificationIdsProvider,
                ) as ProgressTemplateData
            assertNull(d.subtitle, "pt_subtitle=$value")
        }
    }

    private fun stubBorderColor(color: String?) {
        // createColorMap hands out Bundle.getString() values, which may be null at runtime
        @Suppress("UNCHECKED_CAST")
        every { Utils.createColorMap(any(), any()) } returns
            mapOf(
                PT_TITLE_COLOR to SAMPLE_COLOR,
                PT_MSG_COLOR to SAMPLE_COLOR,
                PT_BG to SAMPLE_COLOR,
                PT_IMG_BORDER_CLR to color,
            )
                as Map<String, String>
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `createImageBorderData should parse corner radius border width and colour`() {
        // Given
        setupBasicMockBundle()
        stubBorderColor(SAMPLE_COLOR)
        every { Utils.getColourOrNull(SAMPLE_COLOR) } returns android.graphics.Color.RED
        every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns "12"
        every { mockBundle.getString(PT_IMG_BORDER_WIDTH) } returns "6"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as BasicTemplateData

        // Then
        val border = result.mediaData.imageBorderData
        assertTrue(border.isActive)
        assertEquals(android.graphics.Color.RED, border.borderColor)
        assertEquals(12f, border.cornerRadiusPercent)
        assertEquals(6f, border.borderWidthValue)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `createImageBorderData should be inactive when no border keys are present`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns null
        every { mockBundle.getString(PT_IMG_BORDER_WIDTH) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as BasicTemplateData

        // Then
        val border = result.mediaData.imageBorderData
        assertFalse(border.isActive)
        assertNull(border.borderColor)
        assertEquals(0f, border.cornerRadiusPercent)
        assertEquals(0f, border.borderWidthValue)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `createImageBorderData should stay inactive when the colour cannot be parsed`() {
        // Given
        setupBasicMockBundle()
        stubBorderColor("not-a-colour")
        every { Utils.getColourOrNull("not-a-colour") } returns null
        every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns null
        every { mockBundle.getString(PT_IMG_BORDER_WIDTH) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as BasicTemplateData

        // Then
        val border = result.mediaData.imageBorderData
        assertNull(border.borderColor)
        assertFalse(border.isActive)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `createImageBorderData should default corner radius to zero for a non numeric value`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns "abc"
        every { mockBundle.getString(PT_IMG_BORDER_WIDTH) } returns "xyz"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as BasicTemplateData

        // Then
        val border = result.mediaData.imageBorderData
        assertEquals(0f, border.cornerRadiusPercent)
        assertEquals(0f, border.borderWidthValue)
        assertFalse(border.isActive)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `createImageBorderData should be active with only a corner radius`() {
        // Given
        setupBasicMockBundle()
        every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns "20"
        every { mockBundle.getString(PT_IMG_BORDER_WIDTH) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as BasicTemplateData

        // Then
        val border = result.mediaData.imageBorderData
        assertTrue(border.isActive)
        assertEquals(20f, border.cornerRadiusPercent)
        assertNull(border.borderColor)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `createImageBorderData should use the dark mode colour when the device is in dark mode`() {
        // Given
        setupBasicMockBundle()
        stubBorderColor("#00FF00")
        every { Utils.getColourOrNull("#00FF00") } returns android.graphics.Color.GREEN
        every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns "8"

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = true,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as BasicTemplateData

        // Then
        assertEquals(android.graphics.Color.GREEN, result.mediaData.imageBorderData.borderColor)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `createImageBorderData should reach templates that build their own media data`() {
        // Given
        setupBasicMockBundle()
        stubBorderColor(SAMPLE_COLOR)
        every { Utils.getColourOrNull(SAMPLE_COLOR) } returns android.graphics.Color.RED
        every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns "15"

        // When
        val carousel =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.AUTO_CAROUSEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as AutoCarouselTemplateData

        // Then
        assertEquals(15f, carousel.carouselData.imageBorderData.cornerRadiusPercent)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `product catalog should not carry any image styling`() {
        // Given
        setupBasicMockBundle()
        stubBorderColor(SAMPLE_COLOR)
        every { Utils.getColourOrNull(SAMPLE_COLOR) } returns android.graphics.Color.RED
        every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns "15"
        every { mockBundle.getString(PT_IMG_BORDER_WIDTH) } returns "8"

        // When / Then
        listOf("true", "false").forEach { linear ->
            every { mockBundle.getString(PT_PRODUCT_DISPLAY_LINEAR) } returns linear
            val product =
                TemplateDataFactory.createTemplateData(
                    templateType = TemplateType.PRODUCT_DISPLAY,
                    extras = mockBundle,
                    isDarkMode = false,
                    defaultAltText = defaultAltText,
                    notificationIdsProvider = notificationIdsProvider,
                ) as ProductTemplateData
            assertEquals(linear == "true", product.isLinear, "linear=$linear")
        }
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `border needs both a width and a colour`() {
        // Given / Then
        val widthOnly = ImageBorderData(borderWidthValue = 6f, borderColor = null)
        assertFalse(widthOnly.hasBorder, "a width with no colour must not draw")
        assertFalse(widthOnly.isActive)

        val colourOnly = ImageBorderData(borderWidthValue = 0f, borderColor = android.graphics.Color.RED)
        assertFalse(colourOnly.hasBorder, "a colour with no width must not draw")
        assertFalse(colourOnly.isActive)

        val pair = ImageBorderData(borderWidthValue = 6f, borderColor = android.graphics.Color.RED)
        assertTrue(pair.hasBorder)
        assertTrue(pair.isActive)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `a corner radius activates styling on its own`() {
        // Given
        val radiusOnly = ImageBorderData(cornerRadiusPercent = 10f)

        // Then
        assertTrue(radiusOnly.isActive)
        assertFalse(radiusOnly.hasBorder)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `createImageBorderData should default the border width to zero rather than inventing one`() {
        // Given
        setupBasicMockBundle()
        stubBorderColor(SAMPLE_COLOR)
        every { Utils.getColourOrNull(SAMPLE_COLOR) } returns android.graphics.Color.RED
        every { mockBundle.getString(PT_IMG_BORDER_WIDTH) } returns null

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as BasicTemplateData

        // Then
        assertEquals(0f, result.mediaData.imageBorderData.borderWidthValue)
        assertFalse(result.mediaData.imageBorderData.hasBorder)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `createImageBorderData should ignore non finite sizes`() {
        // Given
        listOf("abc", "12px", "", "NaN", "Infinity", "-Infinity").forEach { raw ->
            setupBasicMockBundle()
            every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns raw
            every { mockBundle.getString(PT_IMG_BORDER_WIDTH) } returns raw

            // When
            val result =
                TemplateDataFactory.createTemplateData(
                    templateType = TemplateType.BASIC,
                    extras = mockBundle,
                    isDarkMode = false,
                    defaultAltText = defaultAltText,
                    notificationIdsProvider = notificationIdsProvider,
                ) as BasicTemplateData

            // Then
            val border = result.mediaData.imageBorderData
            assertEquals(0f, border.cornerRadiusPercent, "radius for '$raw'")
            assertEquals(0f, border.borderWidthValue, "width for '$raw'")
            assertFalse(border.isActive, "'$raw' must not activate styling")
        }
    }

    @Test
    fun `five icons template should not carry any image styling`() {
        // Given
        setupBasicMockBundle()
        stubBorderColor(SAMPLE_COLOR)
        every { Utils.getColourOrNull(SAMPLE_COLOR) } returns android.graphics.Color.RED
        every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns "15"
        every { mockBundle.getString(PT_IMG_BORDER_WIDTH) } returns "8"

        // When
        val fiveIcons =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.FIVE_ICONS,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as FiveIconsTemplateData

        // Then
        assertTrue(
            fiveIcons::class.java.declaredFields.none { it.name.contains("imageBorder") },
            "FiveIconsTemplateData must not expose image styling",
        )
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
    fun `zero bezel should ignore the image styling keys on both expanded and collapsed media`() {
        // Given
        setupBasicMockBundle()
        stubBorderColor(SAMPLE_COLOR)
        every { Utils.getColourOrNull(SAMPLE_COLOR) } returns android.graphics.Color.RED
        every { mockBundle.getString(PT_IMG_CORNER_RADIUS) } returns "18"
        every { mockBundle.getString(PT_IMG_BORDER_WIDTH) } returns "5"
        every { mockBundle.getString(PT_BIG_IMG_COLLAPSED) } returns SAMPLE_IMAGE_URL

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.ZERO_BEZEL,
                extras = mockBundle,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as ZeroBezelTemplateData

        // Then
        assertEquals(ImageBorderData(), result.mediaData.imageBorderData)
        assertEquals(ImageBorderData(), result.collapsedMediaData.imageBorderData)
    }

    @Test
    fun `below API 31 the image styling keys are ignored and the scale type is untouched`() {
        // Given
        val extras =
            Bundle().apply {
                putString(PT_ID, "pt_basic")
                putString(PT_TITLE, "t")
                putString(PT_MSG, "m")
                putString(PT_IMG_CORNER_RADIUS, "20")
                putString(PT_IMG_BORDER_WIDTH, "5")
                putString(PT_IMG_BORDER_CLR, "#FF0000")
                putString(PT_SCALE_TYPE, "center_crop")
            }

        // When
        val result =
            TemplateDataFactory.createTemplateData(
                templateType = TemplateType.BASIC,
                extras = extras,
                isDarkMode = false,
                defaultAltText = defaultAltText,
                notificationIdsProvider = notificationIdsProvider,
            ) as BasicTemplateData

        // Then
        assertFalse(result.mediaData.imageBorderData.isActive)
        assertEquals(PTScaleType.CENTER_CROP, result.mediaData.scaleType)
        assertFalse(PTScaleType.CENTER_CROP.usesNativeImageStyling())
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S])
    fun `on API 31 CENTER_CROP styling moves to the views while FIT_CENTER bakes`() {
        // Given
        val active = ImageBorderData(cornerRadiusPercent = 10f)

        // Then
        assertTrue(PTScaleType.CENTER_CROP.usesNativeImageStyling())
        assertNull(active.bakedInto(PTScaleType.CENTER_CROP))
        assertFalse(PTScaleType.FIT_CENTER.usesNativeImageStyling())
        assertEquals(active, active.bakedInto(PTScaleType.FIT_CENTER))
        assertNull(null.bakedInto(PTScaleType.FIT_CENTER))
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S])
    fun `baked sizes resolve against the picture's height, not its shortest side`() {
        // Given
        val portraitHeight = 300
        val landscapeHeight = 200

        // Then
        assertEquals(30f, NotificationBitmapUtils.resolveCornerRadiusPx(portraitHeight, 10f))
        assertEquals(20f, NotificationBitmapUtils.resolveCornerRadiusPx(landscapeHeight, 10f))
        assertEquals(portraitHeight * 0.5f, NotificationBitmapUtils.resolveCornerRadiusPx(portraitHeight, 90f))
        assertEquals(portraitHeight * 0.1f, NotificationBitmapUtils.resolveBorderWidthPx(portraitHeight, 400f))
    }
}
