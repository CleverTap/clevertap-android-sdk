package com.clevertap.demo.apisurface

import android.app.Activity
import android.util.Log
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplate
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplateContext
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplateContext.FunctionContext
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplateContext.TemplateContext
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplateException
import com.clevertap.android.sdk.inapp.customtemplates.FunctionPresenter
import com.clevertap.android.sdk.inapp.customtemplates.TemplatePresenter
import com.clevertap.android.sdk.inapp.customtemplates.TemplateProducer
import com.clevertap.android.sdk.inapp.customtemplates.function
import com.clevertap.android.sdk.inapp.customtemplates.template
import com.clevertap.android.sdk.inapp.customtemplates.templatesSet

/**
 * Compile-only coverage of the clevertap-core public API from Kotlin (SDK-6444): custom in-app templates and app
 * functions (builders, presenters, producers and the template context). Not called by the app.
 */
@Suppress("unused")
internal object CoreSurfaceTemplatesKotlin {

    private const val TAG = "CoreSurfaceTemplatesKt"

    /** Presents the "Spin the wheel" template. */
    object WheelPresenter : TemplatePresenter {

        override fun onPresent(context: TemplateContext) {
            with(context) {
                Log.d(
                    TAG,
                    "$templateName ${getString("title")} ${getBoolean("showConfetti")} ${getByte("segments")} " +
                        "${getShort("spins")} ${getInt("prizeCount")} ${getLong("durationMs")} ${getFloat("speed")} " +
                        "${getDouble("odds")} ${getMap("theme").orEmpty()} ${getFile("background")}",
                )
                val description = toString()
                Log.d(TAG, description)
                setPresented()
            }
        }

        override fun onClose(context: TemplateContext) {
            context.triggerActionArgument("onClose")
            context.setDismissed()
        }
    }

    /** Runs the "Open settings" app function. */
    object OpenSettingsPresenter : FunctionPresenter {

        override fun onPresent(context: FunctionContext) {
            Log.d(TAG, "running ${context.templateName}")
            context.setPresented()
            context.setDismissed()
        }
    }

    /** Defines the app's templates for every CleverTap instance. */
    object AppTemplateProducer : TemplateProducer {

        override fun defineTemplates(ctConfig: CleverTapInstanceConfig): Set<CustomTemplate> =
            templatesSet(wheelTemplate(), openSettingsFunction(), *extensionTemplates().toTypedArray())
    }

    fun wheelTemplate(): CustomTemplate =
        CustomTemplate.TemplateBuilder()
            .name("Spin the wheel")
            .stringArgument("title", "Spin to win")
            .booleanArgument("showConfetti", true)
            .byteArgument("segments", 8)
            .shortArgument("spins", 3)
            .intArgument("prizeCount", 5)
            .longArgument("durationMs", 4_000L)
            .floatArgument("speed", 1.5f)
            .doubleArgument("odds", 0.25)
            .mapArgument("theme", mapOf("color" to "#FF0000", "rounded" to true))
            .fileArgument("background")
            .actionArgument("onClose")
            .presenter(WheelPresenter)
            .build()

    fun openSettingsFunction(): CustomTemplate =
        CustomTemplate.FunctionBuilder(isVisual = false)
            .name("Open settings")
            .stringArgument("screen", "notifications")
            .presenter(OpenSettingsPresenter)
            .build()

    fun extensionTemplates(): List<CustomTemplate> =
        listOf(
            template {
                name("Rate us")
                presenter(WheelPresenter)
            },
            function(isVisual = true) {
                name("Show toast")
                presenter(OpenSettingsPresenter)
            },
        )

    fun register(cleverTap: CleverTapAPI) {
        CleverTapAPI.registerCustomInAppTemplates(AppTemplateProducer)
        cleverTap.syncRegisteredInAppTemplates()
    }

    fun inspect(template: CustomTemplate, other: CustomTemplate) {
        val description = template.toString()
        with(template) {
            Log.d(TAG, "$name visual=$isVisual presenter=$presenter equal=${equals(other)} hash=${hashCode()}")
        }
        Log.d(TAG, description)
    }

    fun activeContext(cleverTap: CleverTapAPI, activity: Activity) {
        when (val context: CustomTemplateContext? = cleverTap.getActiveContextForTemplate("Spin the wheel")) {
            is TemplateContext -> context.triggerActionArgument("onClose", activity)
            is FunctionContext -> context.setDismissed()
            null -> Log.d(TAG, "no active template")
        }
    }

    fun invalidTemplate(cause: Throwable): List<CustomTemplateException> =
        listOf(
            CustomTemplateException("Template \"Spin the wheel\" is invalid"),
            CustomTemplateException("Template \"Spin the wheel\" is invalid", cause),
        )
}
