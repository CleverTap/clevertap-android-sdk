package com.clevertap.android.sdk.variables.callbacks;

import androidx.annotation.RestrictTo;

import com.clevertap.android.sdk.variables.Var;

/**
 * Callback registered individually to a Var object.
 * <p>
 * Kept in Java on purpose (SDK-6395) so the 8.x bytecode shape stays the same. The parameter of
 * {@link #onValueChanged(Var)} is unannotated on purpose, so a Kotlin override compiles whether it
 * declares it as {@code Var<T>} or {@code Var<T>?}, as 8.x code could. The {@code @param} states
 * whether the SDK can pass {@code null}. Do not convert this file to Kotlin.
 *
 * @param <T> the variable's value type
 */
public abstract class VariableCallback<T> implements Runnable {

    private Var<T> variable;

    /**
     * Sets the variable passed to {@link #onValueChanged(Var)} when this callback runs. The SDK calls
     * it before posting the callback. SDK-internal: {@link Var} is in another package, so this stays
     * public (a Java class has no module-internal visibility).
     *
     * @param variable the variable
     */
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    public void setVariable(Var<T> variable) {
        this.variable = variable;
    }

    @Override
    public void run() {
        // The SDK always sets the variable before posting this callback.
        synchronized (variable) {
            this.onValueChanged(variable);
        }
    }

    /**
     * Called with the variable when its value changed (or, for a file ready handler, when its file is
     * ready). It is also called once after the first fetch, even if the server value equals the
     * default. Runs on the main thread, except the immediate call made by
     * {@link Var#addValueChangedCallback(VariableCallback)} when the first fetch request had already
     * completed (successfully or not), which runs on the thread that registered the callback.
     *
     * @param variable the variable; never null
     */
    public abstract void onValueChanged(Var<T> variable);
}
