package com.clevertap.android.sdk.variables.callbacks

/**
 * Variables changed callback.
 *
 * @author Ansh Sachdeva
 */
public abstract class VariablesChangedCallback : Runnable {
    override fun run() {
        variablesChanged()
    }

    /**
     * Called when variable values have been updated from the server, or loaded from the stored values when the fetch
     * failed. Runs on the main thread, except when the callback is registered after the first fetch request has already
     * completed (successfully or not): then it is called immediately on the thread that registered it.
     *
     * For callbacks registered with `onVariablesChangedAndNoDownloadsPending` or
     * `onceVariablesChangedAndNoDownloadsPending`, the immediate call happens only after the first fetch and all file
     * downloads have finished. A callback registered between those two moments runs later, on the main thread. If the
     * app defines no variables, these callbacks are not called.
     */
    public abstract fun variablesChanged()
}
