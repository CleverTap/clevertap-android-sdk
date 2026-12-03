package com.clevertap.demo.apisurface

import android.util.Log
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.variables.Var
import com.clevertap.android.sdk.variables.annotations.Variable
import com.clevertap.android.sdk.variables.callbacks.FetchVariablesCallback
import com.clevertap.android.sdk.variables.callbacks.VariableCallback
import com.clevertap.android.sdk.variables.callbacks.VariablesChangedCallback

/**
 * Compile-only coverage of the clevertap-core public API from Kotlin (SDK-6444): remote variables, the [Variable]
 * annotation and the variable callbacks. Not called by the app.
 */
@Suppress("unused")
internal object CoreSurfaceVariablesKotlin {

    private const val TAG = "CoreSurfaceVariablesKt"

    /** Variables declared with the annotation, parsed by instance. */
    class HomeVariables {
        @JvmField @Variable(group = "home", name = "welcome_text") var welcomeText: String = "Welcome!"

        @JvmField @Variable var maxItems: Int = 10
    }

    /** Variables declared with the annotation, parsed by class. */
    object StaticVariables {
        @JvmField @Variable(name = "promo_enabled") var promoEnabled: Boolean = false
    }

    fun annotated(cleverTap: CleverTapAPI) {
        cleverTap.parseVariables(HomeVariables())
        cleverTap.parseVariablesForClasses(StaticVariables::class.java)
    }

    fun defined(cleverTap: CleverTapAPI) {
        val level = cleverTap.defineVariable("game.level", 1) ?: return
        val onChanged =
            object : VariableCallback<Int>() {
                override fun onValueChanged(variable: Var<Int>) {
                    Log.d(TAG, "${variable.name()} = ${variable.value()}")
                }
            }
        level.addValueChangedCallback(onChanged)
        level.removeValueChangedHandler(onChanged)
        val description = level.toString()
        Log.d(
            TAG,
            "${level.name()} ${level.nameComponents().joinToString(".")} kind=${level.kind()} " +
                "default=${level.defaultValue()} value=${level.value()} number=${level.numberValue()} " +
                "string=${level.stringValue()} raw=${level.stringValue} $description",
        )

        cleverTap.defineFileVariable("home.banner")?.let { banner ->
            val onFileReady =
                object : VariableCallback<String>() {
                    override fun onValueChanged(variable: Var<String>) {
                        Log.d(TAG, "file ready at ${variable.stringValue()} from ${variable.stringValue}")
                    }
                }
            banner.addFileReadyHandler(onFileReady)
            banner.removeFileReadyHandler(onFileReady)
        }
    }

    fun callbacks(cleverTap: CleverTapAPI) {
        val changed =
            object : VariablesChangedCallback() {
                override fun variablesChanged() {
                    Log.d(TAG, "variables changed")
                }
            }
        with(cleverTap) {
            addVariablesChangedCallback(changed)
            addOneTimeVariablesChangedCallback(changed)
            onVariablesChangedAndNoDownloadsPending(changed)
            onceVariablesChangedAndNoDownloadsPending(changed)
            removeVariablesChangedCallback(changed)
            removeOneTimeVariablesChangedCallback(changed)
            fetchVariables(FetchVariablesCallback { isSuccess -> Log.d(TAG, "variables fetched $isSuccess") })
            syncVariables()
        }
    }
}
