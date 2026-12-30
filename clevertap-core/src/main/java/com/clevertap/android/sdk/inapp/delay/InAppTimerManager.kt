package com.clevertap.android.sdk.inapp.delay

import android.annotation.SuppressLint
import androidx.annotation.RestrictTo
import androidx.annotation.WorkerThread
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.debugtime.SdkClockChangeListener
import com.clevertap.android.sdk.debugtime.SdkTimeSource
import com.clevertap.android.sdk.utils.Clock
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Core timer manager that handles scheduling, lifecycle, and callback management This is the reusable component for
 * both delay and in-action features
 */
// repeatOnLifecycle below uses the process lifecycle, not a Fragment, so lint's warning does not apply
@SuppressLint("RepeatOnLifecycleWrongUsage")
@OptIn(ExperimentalCoroutinesApi::class)
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class InAppTimerManager(
    private val accountId: String,
    private val logger: ILogger,
    private val clock: Clock = Clock.SYSTEM,
    private val scope: CoroutineScope =
        ProcessLifecycleOwner.get().lifecycleScope + Dispatchers.Default.limitedParallelism(PARALLEL_SCHEDULERS),
    private val lifecycleOwner: LifecycleOwner = ProcessLifecycleOwner.get(),
    tagSuffix: String = "",
) : SdkClockChangeListener {
    companion object {
        private const val PARALLEL_SCHEDULERS = 20
    }

    private val logTag = "[InAppTimerManager:$tagSuffix]:"

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeTimers = ConcurrentHashMap<String, ActiveTimer>()
    private val cancelledJobs = ConcurrentHashMap<String, CancelledJobData>()
    private val scheduleLock = Any()

    // Keeps a clock-change restart from overlapping the background cancel / foreground reschedule.
    private val lifecycleMutex = Mutex()

    init {
        // Debug builds can move the SDK clock; release builds never call back.
        SdkTimeSource.addClockChangeListener(this)
        scope.launch {
            logCoroutineInfo("lifeCycleOwner scope launch, $coroutineContext, ${coroutineContext[Job]?.parent}}")
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                logCoroutineInfo(
                    "process lifeCycleOwner: started, $coroutineContext, ${coroutineContext[Job]?.parent}}",
                )
                try {
                    lifecycleMutex.withLock { onAppForeground() }
                    awaitCancellation()
                } catch (c: CancellationException) {
                    logCoroutineInfo(
                        "process lifeCycleOwner: Stopped, $coroutineContext, ${coroutineContext[Job]?.parent}}",
                    )
                    withContext(NonCancellable) {
                        logCoroutineInfo(
                            "process lifeCycleOwner: withContext block, $coroutineContext, ${coroutineContext[Job]?.parent}}",
                        )
                        onAppBackground()
                    }
                    ensureActive()
                }
            }
        }
    }

    /**
     * Schedule a timer with callback after specified delay
     *
     * @param id Unique identifier for the timer
     * @param delayInMs Delay in milliseconds
     * @param callback Lambda invoked after delay completes
     * @return Job handle
     */
    @WorkerThread
    fun scheduleTimer(
        id: String,
        delayInMs: Long,
        callback: (TimerResult) -> Unit,
    ): Job = startTimer(id = id, delayInMs = delayInMs, waitMs = delayInMs, scheduledAt = null, callback = callback)

    /**
     * Starts a timer that waits [waitMs] and reports [delayInMs] / [scheduledAt] as its own. They differ only for a
     * timer restarted after an SDK clock change, which keeps its original start and delay so its deadline never moves.
     * A null [scheduledAt] means "now".
     */
    private fun startTimer(
        id: String,
        delayInMs: Long,
        waitMs: Long,
        scheduledAt: Long?,
        callback: (TimerResult) -> Unit,
    ): Job =
        synchronized(scheduleLock) {
            // Keep existing active job if present
            activeJobs[id]
                ?.takeIf { it.isActive }
                ?.let {
                    logger.verbose(accountId, "$logTag Timer with id'$id' already scheduled, keeping existing")
                    return it
                }

            val timer =
                ActiveTimer(
                    delayInMs = delayInMs,
                    scheduledAt = scheduledAt ?: clock.currentTimeMillis(),
                    callback = callback,
                )
            // Started only after both maps hold it, so even a zero delay can't finish before it is tracked.
            scope
                .launch(start = CoroutineStart.LAZY) {
                    val self = coroutineContext.job
                    try {
                        delay(waitMs)

                        // Mark before the callback: a cancel can still land while the callback runs (it has no
                        // suspension point), and the job then ends as cancelled even though the timer did fire.
                        timer.fired = true
                        callback(TimerResult.Completed(id, timer.scheduledAt))
                        cancelledJobs.remove(id)
                    } catch (e: CancellationException) {
                        if (timer.restartingForClockChange) {
                            // Not a background cancel: onSdkClockChanged() decides what happens next.
                            logger.verbose(accountId, "$logTag Stopped timer with id: $id after an SDK clock change")
                        } else {
                            logger.verbose(accountId, "$logTag Cancelled timer with id: $id")
                            cancelledJobs.putIfAbsent(
                                id,
                                CancelledJobData(delayInMs, timer.scheduledAt, callback),
                            )
                        }
                        ensureActive() // rethrow cancellation
                    } catch (e: Exception) {
                        logger.verbose(accountId, "$logTag Error in timer with id: $id", e)
                        callback(TimerResult.Error(id, e))
                        cancelledJobs.remove(id)
                    } finally {
                        // Remove only this run's entries; a restarted timer with the same id may already be in.
                        activeJobs.remove(id, self)
                        activeTimers.remove(id, timer)
                    }
                }
                .also { job ->
                    timer.job = job
                    activeJobs[id] = job
                    activeTimers[id] = timer
                    job.start()
                    logger.verbose(
                        accountId,
                        "$logTag Scheduled timer with id '$id' for ${waitMs}ms delay",
                    )
                }
        }

    /**
     * The SDK clock moved (debug builds only). Timers wait on real elapsed time, so each running timer is stopped and
     * checked against the new clock: one that is already due fires now as completed (the app is in the foreground, so
     * it is not discarded); the rest restart for the time they have left. Example: a 10 min timer started 1 min ago
     * fires at once after a 9 min forward shift, and gets 11 min instead of 9 after a 2 min backward shift.
     */
    override fun onSdkClockChanged() {
        scope.launch { restartTimersForClockChange() }
    }

    internal suspend fun restartTimersForClockChange() {
        lifecycleMutex.withLock {
            var fired = 0
            var restarted = 0
            activeTimers.toMap().forEach { (id, timer) ->
                // The timer's own job, never activeJobs[id]: a newer timer with the same id may have replaced it.
                if (!timer.job.isActive) {
                    // Already fired, failed or cancelled since the snapshot; nothing to restart.
                    return@forEach
                }
                timer.restartingForClockChange = true
                timer.job.cancelAndJoin()
                if (timer.fired) {
                    // Its delay ended before the clock moved and its callback has run; never fire it again.
                    return@forEach
                }
                // Read the clock only after the old job stopped, and measure from the timer's original start, so the
                // deadline (scheduledAt + delayInMs) holds even if the clock moved again in between.
                val remainingMs = timer.delayInMs - (clock.currentTimeMillis() - timer.scheduledAt)
                if (remainingMs > 0) {
                    startTimer(
                        id = id,
                        delayInMs = timer.delayInMs,
                        waitMs = remainingMs,
                        scheduledAt = timer.scheduledAt,
                        callback = timer.callback,
                    )
                    restarted++
                } else {
                    cancelledJobs.remove(id)
                    timer.callback(TimerResult.Completed(id, timer.scheduledAt))
                    fired++
                }
            }
            logger.verbose(
                accountId,
                "$logTag SDK clock changed - fired: $fired, restarted with remaining time: $restarted",
            )
        }
    }

    /** Cancel a specific timer by ID */
    fun cancelTimer(id: String): Boolean {
        return activeJobs[id]?.let { job ->
            job.cancel()
            activeJobs.remove(id)
            logger.verbose(accountId, "$logTag Cancelled timer with id: $id")
            true
        } ?: false
    }

    /** Cancel all active timers */
    private suspend fun cancelAllTimers() {
        val cancelledCount = activeJobs.size
        val jobsToCancel = activeJobs.values.toList()
        jobsToCancel.forEach { it.cancelAndJoin() }
        logger.verbose(accountId, "$logTag Cancelled $cancelledCount timers")
    }

    internal suspend fun cleanup() {
        logger.verbose(accountId, "$logTag cleaning up timer state")

        cancelAllTimers()

        activeJobs.clear()
        activeTimers.clear()
        cancelledJobs.clear()

        logger.verbose(accountId, "$logTag cleanup complete")
    }

    /** Get count of active timers */
    fun getActiveTimerCount(): Int = activeJobs.size

    /** Check if a timer is scheduled and active */
    fun isTimerScheduled(id: String): Boolean {
        return activeJobs[id]?.isActive ?: false
    }

    /** App went to background - cancel all timers */
    suspend fun onAppBackground() {
        lifecycleMutex.withLock { cancelAllTimers() }
    }

    /** App came to foreground - reschedule cancelled timers with remaining time */
    fun onAppForeground() {
        logger.verbose(accountId, "$logTag Handling foreground - rescheduling cancelled timers")

        val currentTime = clock.currentTimeMillis()
        val toReschedule = mutableListOf<RescheduleData>()
        val toDiscard = mutableListOf<String>()

        cancelledJobs.forEach { (id, cancelledData) ->
            val originalDelayInMs = cancelledData.originalDelayInMs
            val scheduledAt = cancelledData.scheduledAt

            val elapsedTime = currentTime - scheduledAt
            val remainingTime = originalDelayInMs - elapsedTime

            logger.verbose(
                accountId,
                "$logTag Id $id - Original delay: ${originalDelayInMs}ms, Elapsed: ${elapsedTime}ms, Remaining: ${remainingTime}ms",
            )

            if (remainingTime > 0) {
                toReschedule.add(RescheduleData(id, remainingTime, cancelledData.callback))
            } else {
                toDiscard.add(id)
            }
        }

        // Reschedule timers
        var rescheduledCount = 0
        toReschedule.forEach { data ->
            scheduleTimer(data.id, data.remainingTimeInMs, data.callback)
            rescheduledCount++
            logger.verbose(
                accountId,
                "$logTag Rescheduled ${data.id} with ${data.remainingTimeInMs}ms remaining",
            )
        }

        // Discard expired timers
        var discardedCount = 0
        toDiscard.forEach { id ->
            val cancelledData = cancelledJobs.remove(id)
            discardedCount++
            cancelledData?.callback?.invoke(TimerResult.Discarded(id))
            logger.verbose(accountId, "$logTag Discarded expired timer: $id")
        }

        logger.verbose(
            accountId,
            "$logTag Foreground handling complete - Rescheduled: $rescheduledCount, Discarded: $discardedCount",
        )
    }

    private fun logCoroutineInfo(msg: String) {
        logger.verbose(accountId, "$logTag Running on: [${Thread.currentThread().name}] | $msg")
    }

    /** Result sealed class for timer completion */
    sealed class TimerResult {
        data class Completed(val id: String, val scheduledAt: Long) : TimerResult()

        data class Error(val id: String, val exception: Exception) : TimerResult()

        data class Discarded(val id: String) : TimerResult()
    }

    private data class RescheduleData(
        val id: String,
        val remainingTimeInMs: Long,
        val callback: (TimerResult) -> Unit,
    )

    private class ActiveTimer(
        val delayInMs: Long,
        val scheduledAt: Long,
        val callback: (TimerResult) -> Unit,
    ) {
        @Volatile var restartingForClockChange: Boolean = false

        @Volatile var fired: Boolean = false

        // Set before the job starts and before the timer is put in activeTimers.
        lateinit var job: Job
    }

    private data class CancelledJobData(
        val originalDelayInMs: Long,
        val scheduledAt: Long,
        val callback: (TimerResult) -> Unit,
    )
}
