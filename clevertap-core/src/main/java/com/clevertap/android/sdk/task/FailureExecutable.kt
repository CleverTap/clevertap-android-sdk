package com.clevertap.android.sdk.task

import androidx.annotation.RestrictTo
import java.util.concurrent.Executor

/**
 * Wrapper class to execute runnable after a task is failed. Ref[OnFailureListener]
 *
 * @param TResult
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class FailureExecutable<TResult>(
    executor: Executor,
    val failureListener: OnFailureListener<TResult>,
) : Executable<TResult>(executor) {

    override fun execute(input: TResult) {
        executor.execute { failureListener.onFailure(input) }
    }
}
