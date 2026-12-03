package com.clevertap.android.pushtemplates.validators

import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.AutoCarouselTemplateData
import com.clevertap.android.pushtemplates.BaseTextData
import com.clevertap.android.pushtemplates.BasicTemplateData
import com.clevertap.android.pushtemplates.CancelTemplateData
import com.clevertap.android.pushtemplates.CarouselData
import com.clevertap.android.pushtemplates.FiveIconsTemplateData
import com.clevertap.android.pushtemplates.IconsTemplateData
import com.clevertap.android.pushtemplates.ImageData
import com.clevertap.android.pushtemplates.InputBoxTemplateData
import com.clevertap.android.pushtemplates.ManualCarouselTemplateData
import com.clevertap.android.pushtemplates.MediaData
import com.clevertap.android.pushtemplates.ProductTemplateData
import com.clevertap.android.pushtemplates.ProgressTemplateData
import com.clevertap.android.pushtemplates.RatingTemplateData
import com.clevertap.android.pushtemplates.TemplateData
import com.clevertap.android.pushtemplates.TemplateType
import com.clevertap.android.pushtemplates.TimerTemplateData
import com.clevertap.android.pushtemplates.VerticalImageTemplateData
import com.clevertap.android.pushtemplates.ZeroBezelTemplateData
import com.clevertap.android.pushtemplates.checkers.Checker
import com.clevertap.android.pushtemplates.checkers.IntSizeChecker
import com.clevertap.android.pushtemplates.checkers.JsonArraySizeChecker
import com.clevertap.android.pushtemplates.checkers.ListEqualSizeChecker
import com.clevertap.android.pushtemplates.checkers.ListSizeChecker
import com.clevertap.android.pushtemplates.checkers.LongSizeChecker
import com.clevertap.android.pushtemplates.checkers.StringSizeChecker
import org.json.JSONArray

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_TITLE = "PT_TITLE"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_MSG = "PT_MSG"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_DEEPLINK_LIST = "PT_DEEPLINK_LIST"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_THREE_IMAGE_LIST = "PT_IMAGE_LIST"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal const val PT_PRODUCT_THREE_IMAGE_LIST = "PT_PRODUCT_THREE_IMAGE_LIST"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_RATING_DEFAULT_DL = "PT_RATING_DEFAULT_DL"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_FIVE_DEEPLINK_LIST = "PT_FIVE_DEEPLINK_LIST"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_FIVE_IMAGE_LIST = "PT_FIVE_IMAGE_LIST"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_THREE_DEEPLINK_LIST = "PT_THREE_DEEPLINK_LIST"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_BIG_TEXT_LIST = "PT_BIG_TEXT_LIST"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_SMALL_TEXT_LIST = "PT_SMALL_TEXT_LIST"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_PRODUCT_DISPLAY_ACTION = "PT_PRODUCT_DISPLAY_ACTION"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_BIG_IMG = "PT_BIG_IMG"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_INPUT_FEEDBACK = "PT_INPUT_FEEDBACK"
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PT_ACTIONS = "PT_ACTIONS"

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun Iterable<Checker<out Any>>.and(): Boolean {
    var and = true
    for (element in this) {
        // checking first will allow us to execute all checks(for printing errors) instead of short circuiting
        and = element.check() && and
    }
    return and
}

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun Iterable<Checker<out Any>>.or(): Boolean {
    for (element in this) {
        if (element.check()) {
            return true
        }
    }
    return false
}

/**
 * Builder class for creating validation checkers based on template data. Uses a fluent interface to build only the
 * necessary checkers for each template type.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class ValidationCheckersBuilder {
    private val checkers = mutableMapOf<String, Checker<out Any>>()

    /** Adds basic text validation (title and message) from BaseTextData */
    fun addBasicTextValidation(textData: BaseTextData): ValidationCheckersBuilder {
        addTitleValidation(textData.title)
        addMessageValidation(textData.message)
        return this
    }

    /** Adds title validation for templates that have standalone title fields */
    fun addTitleValidation(title: String?): ValidationCheckersBuilder {
        checkers[PT_TITLE] = StringSizeChecker(title, 0, "Title is missing or empty")
        return this
    }

    /** Adds message validation for templates that have standalone title fields */
    fun addMessageValidation(message: String?): ValidationCheckersBuilder {
        checkers[PT_MSG] = StringSizeChecker(message, 0, "Message is missing or empty")
        return this
    }

    /** Adds deeplink list validation with configurable minimum size */
    fun addDeepLinkValidation(
        deepLinkList: ArrayList<String>?,
        minSize: Int = 1,
        key: String = PT_DEEPLINK_LIST,
    ): ValidationCheckersBuilder {
        checkers[key] =
            ListSizeChecker(
                deepLinkList,
                minSize,
                if (minSize == 1) {
                    "Deeplink is missing or empty"
                } else {
                    "$minSize required deeplinks not present"
                },
            )
        return this
    }

    /** Adds image list validation with support for exact or minimum size requirements */
    fun addImageListValidation(
        imageList: ArrayList<ImageData>?,
        requiredSize: Int,
        exact: Boolean = false,
        key: String,
    ): ValidationCheckersBuilder {
        val errorMessage =
            if (exact) {
                "Only $requiredSize images are required"
            } else {
                "$requiredSize required images not present"
            }

        val checker =
            if (exact) {
                ListEqualSizeChecker(imageList, requiredSize, errorMessage)
            } else {
                ListSizeChecker(imageList, requiredSize, errorMessage)
            }
        checkers[key] = checker
        return this
    }

    /** Adds string list validation with support for exact or minimum size requirements */
    fun addStringListValidation(
        stringList: ArrayList<String>?,
        requiredSize: Int,
        key: String,
        errorMessage: String,
        exact: Boolean = false,
    ): ValidationCheckersBuilder {
        val checker =
            if (exact) {
                ListEqualSizeChecker(stringList, requiredSize, errorMessage)
            } else {
                ListSizeChecker(stringList, requiredSize, errorMessage)
            }
        checkers[key] = checker
        return this
    }

    /** Adds string field validation */
    fun addStringValidation(value: String?, key: String, errorMessage: String): ValidationCheckersBuilder {
        checkers[key] = StringSizeChecker(value, 0, errorMessage)
        return this
    }

    /** Adds integer field validation with minimum value check */
    @Suppress("unused")
    fun addIntValidation(value: Int?, minValue: Int, key: String, errorMessage: String): ValidationCheckersBuilder {
        checkers[key] = IntSizeChecker(value, minValue, errorMessage)
        return this
    }

    /** Adds integer field validation with minimum value check */
    @Suppress("unused")
    fun addLongValidation(value: Long?, minValue: Int, key: String, errorMessage: String): ValidationCheckersBuilder {
        checkers[key] = LongSizeChecker(value, minValue, errorMessage)
        return this
    }

    /** Adds JSON array validation */
    fun addJsonArrayValidation(jsonArray: JSONArray?, key: String, errorMessage: String): ValidationCheckersBuilder {
        checkers[key] = JsonArraySizeChecker(jsonArray, 0, errorMessage)
        return this
    }

    /** Builds and returns the final map of validation checkers */
    fun build(): Map<String, Checker<out Any>> = checkers.toMap()
}

/**
 * Factory for creating validators based on TemplateData objects. Uses the builder pattern to create only the necessary
 * validation checkers for each template type.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class ValidatorFactory private constructor() {
    companion object {
        /** Minimum images for the auto and manual carousel templates. */
        private const val CAROUSEL_MIN_IMAGES = 3

        /** Minimum deep links and images for the five-icons and icons templates. */
        private const val ICONS_MIN_ITEMS = 3

        /** Exact number of images, deep links, titles and descriptions for the product display template. */
        private const val PRODUCT_ITEM_COUNT = 3

        /**
         * Creates a validator for the given template data. Only instantiates the validation checkers required for the
         * specific template type.
         */
        fun getValidator(templateData: TemplateData): Validator? {
            // Progress validation is field-based (title + a progress indicator), so it needs the data
            // itself rather than the Checker-map framework used by the RemoteViews templates.
            if (templateData is ProgressTemplateData) {
                return ProgressTemplateValidator(templateData)
            }
            val keys = buildCheckersForTemplateData(templateData)
            return createValidatorFromKeys(templateData.templateType, keys)
        }

        /** Builds validation checkers specific to the template data type using the builder pattern */
        private fun buildCheckersForTemplateData(templateData: TemplateData): Map<String, Checker<out Any>> {
            val builder = ValidationCheckersBuilder()

            return when (templateData) {
                is BasicTemplateData -> {
                    builder.addBasicTextValidation(templateData.baseContent.textData).build()
                }

                is AutoCarouselTemplateData -> buildCarouselCheckers(builder, templateData.carouselData)

                is ManualCarouselTemplateData -> buildCarouselCheckers(builder, templateData.carouselData)

                is RatingTemplateData -> {
                    builder
                        .addBasicTextValidation(templateData.baseContent.textData)
                        .addDeepLinkValidation(templateData.baseContent.deepLinkList)
                        .addStringValidation(
                            templateData.defaultDeepLink,
                            PT_RATING_DEFAULT_DL,
                            "Default deeplink is missing or empty",
                        )
                        .build()
                }

                is FiveIconsTemplateData ->
                    buildIconsCheckers(builder, templateData.baseContent.deepLinkList, templateData.imageList)

                is IconsTemplateData ->
                    buildIconsCheckers(builder, templateData.baseContent.deepLinkList, templateData.imageList)

                is ProductTemplateData -> buildProductCheckers(builder, templateData)

                is ZeroBezelTemplateData ->
                    buildBigImageCheckers(builder, templateData.baseContent.textData, templateData.mediaData)

                is TimerTemplateData -> {
                    builder.addBasicTextValidation(templateData.baseContent.textData).build()
                }

                is InputBoxTemplateData -> buildInputBoxCheckers(builder, templateData)

                is VerticalImageTemplateData ->
                    buildBigImageCheckers(builder, templateData.baseContent.textData, templateData.mediaData)

                is CancelTemplateData -> {
                    // No validation needed for cancel template
                    emptyMap()
                }

                is ProgressTemplateData -> {
                    // Unused: PROGRESS is handled in getValidator() (field-based ProgressTemplateValidator).
                    emptyMap()
                }
            }
        }

        /** Auto and manual carousel: text, a deep link and at least [CAROUSEL_MIN_IMAGES] images. */
        private fun buildCarouselCheckers(
            builder: ValidationCheckersBuilder,
            carouselData: CarouselData,
        ): Map<String, Checker<out Any>> =
            builder
                .addBasicTextValidation(carouselData.baseContent.textData)
                .addDeepLinkValidation(carouselData.baseContent.deepLinkList)
                .addImageListValidation(
                    carouselData.imageList,
                    CAROUSEL_MIN_IMAGES,
                    key = PT_THREE_IMAGE_LIST,
                )
                .build()

        /** Five icons and icons: at least [ICONS_MIN_ITEMS] deep links and images. */
        private fun buildIconsCheckers(
            builder: ValidationCheckersBuilder,
            deepLinkList: ArrayList<String>,
            imageList: ArrayList<ImageData>,
        ): Map<String, Checker<out Any>> =
            builder
                .addDeepLinkValidation(
                    deepLinkList,
                    ICONS_MIN_ITEMS,
                    PT_FIVE_DEEPLINK_LIST,
                )
                .addImageListValidation(imageList, ICONS_MIN_ITEMS, key = PT_FIVE_IMAGE_LIST)
                .build()

        /** Product display: text, an action label and exactly [PRODUCT_ITEM_COUNT] of each product list. */
        private fun buildProductCheckers(
            builder: ValidationCheckersBuilder,
            templateData: ProductTemplateData,
        ): Map<String, Checker<out Any>> {
            val productBuilder =
                builder
                    .addBasicTextValidation(templateData.baseContent.textData)
                    .addImageListValidation(
                        imageList = templateData.imageList,
                        requiredSize = PRODUCT_ITEM_COUNT,
                        exact = true,
                        key = PT_PRODUCT_THREE_IMAGE_LIST,
                    )
                    .addStringListValidation(
                        stringList = templateData.baseContent.deepLinkList,
                        requiredSize = PRODUCT_ITEM_COUNT,
                        key = PT_THREE_DEEPLINK_LIST,
                        errorMessage = "Three required deeplinks not present",
                        exact = true,
                    )
                    .addStringValidation(
                        templateData.displayActionText,
                        PT_PRODUCT_DISPLAY_ACTION,
                        "Button label is missing or empty",
                    )

            productBuilder.addStringListValidation(
                stringList = templateData.bigTextList,
                requiredSize = PRODUCT_ITEM_COUNT,
                key = PT_BIG_TEXT_LIST,
                errorMessage = "Three required product titles not present",
                exact = true,
            )

            productBuilder.addStringListValidation(
                stringList = templateData.smallTextList,
                requiredSize = PRODUCT_ITEM_COUNT,
                key = PT_SMALL_TEXT_LIST,
                errorMessage = "Three required product descriptions not present",
                exact = true,
            )

            return productBuilder.build()
        }

        /** Zero bezel and vertical image: text and a display image. */
        private fun buildBigImageCheckers(
            builder: ValidationCheckersBuilder,
            textData: BaseTextData,
            mediaData: MediaData,
        ): Map<String, Checker<out Any>> =
            builder
                .addBasicTextValidation(textData)
                .addStringValidation(
                    mediaData.bigImage.url,
                    PT_BIG_IMG,
                    "Display Image is missing or empty",
                )
                .build()

        /** Input box: text, the feedback text and the actions. */
        private fun buildInputBoxCheckers(
            builder: ValidationCheckersBuilder,
            templateData: InputBoxTemplateData,
        ): Map<String, Checker<out Any>> =
            builder
                .addBasicTextValidation(templateData.textData)
                .addStringValidation(
                    templateData.inputFeedback,
                    PT_INPUT_FEEDBACK,
                    "Feedback Text is missing",
                )
                .addJsonArrayValidation(
                    templateData.actions,
                    PT_ACTIONS,
                    "Actions is missing or empty",
                )
                .build()

        /** Creates the appropriate validator instance based on template type and validation checkers */
        private fun createValidatorFromKeys(
            templateType: TemplateType,
            keys: Map<String, Checker<out Any>>,
        ): Validator? {
            return when (templateType) {
                TemplateType.BASIC -> ContentValidator(keys)
                TemplateType.AUTO_CAROUSEL,
                TemplateType.MANUAL_CAROUSEL ->
                    CarouselTemplateValidator(
                        ContentValidator(keys),
                    )
                TemplateType.RATING -> RatingTemplateValidator(ContentValidator(keys))
                // Shared with Five Icons: both templates need the same icon and deep link rules.
                TemplateType.FIVE_ICONS,
                TemplateType.ICONS -> FiveIconsTemplateValidator(keys)
                TemplateType.PRODUCT_DISPLAY ->
                    ProductDisplayTemplateValidator(
                        ContentValidator(keys),
                    )
                TemplateType.ZERO_BEZEL -> ZeroBezelTemplateValidator(ContentValidator(keys))
                TemplateType.TIMER -> ContentValidator(keys)
                TemplateType.INPUT_BOX -> InputBoxTemplateValidator(ContentValidator(keys))
                TemplateType.VERTICAL_IMAGE -> VerticalImageTemplateValidator(ContentValidator(keys))
                // PROGRESS is handled in getValidator() (field-based ProgressTemplateValidator).
                else -> null
            }
        }
    }
}
