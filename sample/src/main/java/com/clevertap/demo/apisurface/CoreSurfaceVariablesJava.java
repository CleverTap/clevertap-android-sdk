package com.clevertap.demo.apisurface;

import android.util.Log;
import androidx.annotation.NonNull;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.variables.Var;
import com.clevertap.android.sdk.variables.annotations.Variable;
import com.clevertap.android.sdk.variables.callbacks.FetchVariablesCallback;
import com.clevertap.android.sdk.variables.callbacks.VariableCallback;
import com.clevertap.android.sdk.variables.callbacks.VariablesChangedCallback;
import java.util.Arrays;

/**
 * Compile-only coverage of the clevertap-core public API from Java (SDK-6444): remote variables, the
 * {@link Variable} annotation and the variable callbacks. Not called by the app.
 */
@SuppressWarnings("unused")
final class CoreSurfaceVariablesJava {

    private static final String TAG = "CoreSurfaceVariablesJava";

    private CoreSurfaceVariablesJava() {
    }

    /** Variables declared with the annotation, parsed by instance. */
    static final class HomeVariables {

        @Variable(group = "home", name = "welcome_text")
        public String welcomeText = "Welcome!";

        @Variable
        public int maxItems = 10;
    }

    /** Variables declared with the annotation, parsed by class. */
    static final class StaticVariables {

        @Variable(name = "promo_enabled")
        public static boolean promoEnabled = false;
    }

    static void annotated(@NonNull CleverTapAPI cleverTap) {
        cleverTap.parseVariables(new HomeVariables());
        cleverTap.parseVariablesForClasses(StaticVariables.class);
    }

    static void defined(@NonNull CleverTapAPI cleverTap) {
        Var<Integer> level = cleverTap.defineVariable("game.level", 1);
        if (level == null) {
            return;
        }
        VariableCallback<Integer> onChanged = new VariableCallback<Integer>() {
            @Override
            public void onValueChanged(Var<Integer> variable) {
                Log.d(TAG, variable.name() + " = " + variable.value());
            }
        };
        level.addValueChangedCallback(onChanged);
        level.removeValueChangedHandler(onChanged);
        Number number = level.numberValue();
        Log.d(TAG, level.name() + " " + Arrays.toString(level.nameComponents()) + " kind=" + level.kind()
                + " default=" + level.defaultValue() + " value=" + level.value() + " number=" + number
                + " string=" + level.stringValue() + " raw=" + level.stringValue + " " + level.toString());

        Var<String> banner = cleverTap.defineFileVariable("home.banner");
        if (banner != null) {
            VariableCallback<String> onFileReady = new VariableCallback<String>() {
                @Override
                public void onValueChanged(Var<String> variable) {
                    Log.d(TAG, "file ready at " + variable.stringValue() + " from " + variable.stringValue);
                }
            };
            banner.addFileReadyHandler(onFileReady);
            banner.removeFileReadyHandler(onFileReady);
        }
    }

    static void callbacks(@NonNull CleverTapAPI cleverTap) {
        VariablesChangedCallback changed = new VariablesChangedCallback() {
            @Override
            public void variablesChanged() {
                Log.d(TAG, "variables changed");
            }
        };
        cleverTap.addVariablesChangedCallback(changed);
        cleverTap.addOneTimeVariablesChangedCallback(changed);
        cleverTap.onVariablesChangedAndNoDownloadsPending(changed);
        cleverTap.onceVariablesChangedAndNoDownloadsPending(changed);
        cleverTap.removeVariablesChangedCallback(changed);
        cleverTap.removeOneTimeVariablesChangedCallback(changed);

        cleverTap.fetchVariables(new FetchVariablesCallback() {
            @Override
            public void onVariablesFetched(boolean isSuccess) {
                Log.d(TAG, "variables fetched " + isSuccess);
            }
        });
        cleverTap.syncVariables();
    }
}
