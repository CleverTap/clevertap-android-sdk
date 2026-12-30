package com.clevertap.android.sdk.inapp.pipsdk

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.RestrictTo
import androidx.lifecycle.LifecycleOwner
import com.clevertap.android.sdk.inapp.images.FileResourceProvider
import com.clevertap.android.sdk.inapp.pipsdk.internal.lifecycle.PIPLifecycleObserver
import com.clevertap.android.sdk.inapp.pipsdk.internal.lifecycle.PIPScreenArea
import com.clevertap.android.sdk.inapp.pipsdk.internal.lifecycle.coversHost
import com.clevertap.android.sdk.inapp.pipsdk.internal.session.PIPSession
import com.clevertap.android.sdk.inapp.pipsdk.internal.view.PIPRootContainer
import java.lang.ref.WeakReference
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Entry point for the PIP SDK.
 *
 * All public methods are safe to call from any thread — they dispatch to the main thread internally. Only one PIP
 * session can be active at a time; calling [show] while a session is already visible replaces it.
 *
 * **Typical usage:**
 *
 * ```kotlin
 * pipManager.show(activity, PIPConfig(mediaUrl = url, mediaType = PIPMediaType.IMAGE))
 * ```
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class PIPManager(
    fileResourceProvider: () -> FileResourceProvider,
) {

    private val resourceProvider: FileResourceProvider by lazy(fileResourceProvider)

    @Volatile private var session: PIPSession? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var callbacksRegistered = false
    private var applicationRef: Application? = null

    // Rotation re-attach state
    @Volatile private var pendingRotationReattach = false
    @Volatile private var pendingReattachClassName: String? = null

    private var mediaExecutor: ExecutorService? = null

    // ─── Public API ───────────────────────────────────────────────────────────────

    /**
     * Shows PIP. Replaces any existing PIP session. Safe to call from any thread.
     *
     * @param activity The host Activity. Should be an [androidx.appcompat.app.AppCompatActivity] for back-press
     *   handling to work correctly.
     * @param config Immutable session configuration.
     * @param lifecycleOwner Pass [androidx.fragment.app.Fragment.viewLifecycleOwner] for single- activity apps to
     *   auto-dismiss when the Fragment's view is destroyed. Pass null to manage lifetime via Activity lifecycle
     *   (dismiss on Activity stop).
     */
    fun show(activity: Activity, config: PIPConfig, lifecycleOwner: LifecycleOwner? = null) {
        runOnMain { showInternal(activity, config, lifecycleOwner) }
    }

    /**
     * Dismisses PIP with the configured exit animation. No-op if not visible. Silent teardown — no click event. Used by
     * the discard-hide path.
     */
    fun dismiss() = runOnMain { dismissInternal() }

    /**
     * Dismisses PIP on behalf of the public dismiss API (CleverTapAPI.dismissPipInApp()). Raises the API-dismiss click
     * before the dismiss callback, unlike [dismiss].
     */
    fun dismissFromApi() = runOnMain { dismissInternal(DismissReason.ApiDismiss) }

    /**
     * Returns true if PIP is currently visible (compact or expanded).
     *
     * Safe to call from any thread. Note: this is a point-in-time snapshot — the session may be dismissed between the
     * check and a subsequent operation.
     */
    fun isVisible(): Boolean = session != null

    /** The last snapped [PIPPosition]. Null when PIP is hidden. Persists across rotation. */
    val currentPosition: PIPPosition?
        get() = session?.currentPosition

    // ─── Internal implementation ──────────────────────────────────────────────────

    private fun showInternal(activity: Activity, config: PIPConfig, lifecycleOwner: LifecycleOwner?) {
        // Silently replace any existing session
        dismissInternal(DismissReason.Replaced, animate = false)

        // Clear stale rotation state from a previous session. Scenario: PIP is showing,
        // user rotates (pendingRotationReattach = true), then PIP is dismissed before the
        // new Activity starts. Without this reset, the stale flag would cause a spurious
        // reattach when the next Activity of the same class starts.
        pendingRotationReattach = false
        pendingReattachClassName = null

        val newSession =
            PIPSession(
                config = config,
                initialPosition = config.initialPosition,
                activity = activity,
            )
        session = newSession

        // Register ActivityLifecycleCallbacks once on the Application process
        if (!callbacksRegistered) {
            activity.application.registerActivityLifecycleCallbacks(lifecycleCallbacks)
            applicationRef = activity.application
            callbacksRegistered = true
        }

        // SAA: observe Fragment's viewLifecycleOwner to auto-dismiss on view destruction.
        // Note: ON_STOP fires both on fragment view destroy and app background. For SAA,
        // dismissing on background is acceptable since the fragment view may not survive.
        if (lifecycleOwner != null) {
            val observer = PIPLifecycleObserver { runOnMain { cleanupSession() } }
            newSession.lifecycleOwner = lifecycleOwner
            newSession.lifecycleObserver = observer
            lifecycleOwner.lifecycle.addObserver(observer)
        }

        // Attach PIPRootContainer to the Activity's content view
        val container = PIPRootContainer(activity)
        container.onDismissRequested = { runOnMain { dismissInternal() } }
        container.onCloseButtonClicked = { runOnMain { dismissInternal(DismissReason.UserClose) } }
        container.onShowFailed = { runOnMain { dismissInternal(DismissReason.ShowFailed, animate = false) } }
        newSession.pipRootContainer = container
        container.setupBackPressCallback(activity)

        activity.contentView.addView(
            container,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        container.bindSession(
            s = newSession,
            isReattach = false,
            resourceProvider = resourceProvider,
            mediaExecutor = ensureMediaExecutor(),
        )
    }

    private sealed interface DismissReason {
        /** User tapped the close (X) button. Surfaces as a close-button click AND a dismiss. */
        data object UserClose : DismissReason

        /**
         * Dismissed without a close-button tap — after a CTA action or a post-show media failure. Surfaces as a dismiss
         * only (the CTA already reports its own click via onAction).
         */
        data object Dismiss : DismissReason

        /**
         * App-initiated dismiss via the public dismiss API (dismissPipInApp()). Surfaces as an API-dismiss click AND a
         * dismiss.
         */
        data object ApiDismiss : DismissReason

        /** All media URLs failed — PIP was never visible. */
        data object ShowFailed : DismissReason

        /** Activity destroyed (non-config) or Fragment view stopped (SAA). */
        data object SessionCleanup : DismissReason

        /** A new show() call is replacing the current session. */
        data object Replaced : DismissReason

        /**
         * The user left the PIP's screen and the campaign asked to close on that (`closeOnPageSwitch`). Surfaces as a
         * page-switch click AND a dismiss when the PIP was shown, or as a dismiss only while it was still loading.
         */
        data object PageSwitch : DismissReason
    }

    private fun dismissInternal(
        reason: DismissReason = DismissReason.Dismiss,
        animate: Boolean = true,
    ) {
        val s = session ?: return
        session = null // Mark not visible immediately; prevents re-entry
        s.isDismissed = true // a still-running entry animation must not report onShow (Viewed) after this
        removeLifecycleObserver(s)

        val cleanup: () -> Unit = {
            performCleanup(s)
            reportDismiss(s, reason)
        }

        val container = s.pipRootContainer
        if (animate && container != null) {
            container.dismiss(cleanup)
        } else {
            cleanup()
        }

        shutdownMediaExecutor()
        unregisterCallbacks()
    }

    /** Tells the callbacks why the PIP closed: a click event first where the reason has one, then the dismiss. */
    private fun reportDismiss(s: PIPSession, reason: DismissReason) {
        when (reason) {
            DismissReason.UserClose -> {
                // Close (X) button: report the click first, then the dismiss.
                s.config.callbacks?.onCloseButtonClick()
                s.config.callbacks?.onClose()
            }
            DismissReason.ApiDismiss -> {
                // App-initiated dismiss: report the API-dismiss click first, then the dismiss.
                // Fires even if the PIP had not yet become visible (media still loading):
                // the event records "the app invoked the dismiss API on a live session",
                // not an impression interaction.
                s.config.callbacks?.onApiDismiss()
                s.config.callbacks?.onClose()
            }
            DismissReason.Dismiss,
            DismissReason.SessionCleanup -> s.config.callbacks?.onClose()
            DismissReason.PageSwitch -> {
                // Click only after a Viewed: a PIP the user never saw closes silently (onClose still frees the
                // in-app slot).
                if (s.isShown) {
                    s.config.callbacks?.onPageSwitchDismiss()
                }
                s.config.callbacks?.onClose()
            }
            DismissReason.ShowFailed -> s.config.callbacks?.onShowFailed(s.config.mediaType)
            DismissReason.Replaced -> {}
        }
    }

    private fun performCleanup(s: PIPSession) {
        val container = s.pipRootContainer
        if (container != null) {
            // Normal path: release player through the view/renderer chain
            container.detach(releaseMedia = true)
            (container.parent as? ViewGroup)?.removeView(container)
        } else {
            // Edge case: dismiss during rotation (container already detached).
            // Release player directly since there's no view chain to do it.
            s.videoPlayerWrapper?.release()
        }
        s.videoPlayerWrapper = null
    }

    // ─── ActivityLifecycleCallbacks ───────────────────────────────────────────────

    private val lifecycleCallbacks =
        object : Application.ActivityLifecycleCallbacks {

            override fun onActivityStarted(activity: Activity) {
                val s = session ?: return
                if (pendingRotationReattach && activity.javaClass.name == pendingReattachClassName) {
                    pendingRotationReattach = false
                    pendingReattachClassName = null
                    reattachTo(activity, s)
                }
                // Resume video if we auto-paused it on background
                if (s.activityRef.get() == activity && s.pausedByBackground) {
                    s.videoPlayerWrapper?.play()
                    s.pausedByBackground = false
                }
                // After the rotation re-attach above, so a re-created host counts as the host
                s.pageSwitchDetector?.onStarted(activity, isHost = s.activityRef.get() === activity)
            }

            override fun onActivityResumed(activity: Activity) {
                val s = session ?: return
                val detector = s.pageSwitchDetector ?: return
                val host = s.activityRef.get()
                if (detector.onResumed(isHost = host === activity, hostInMultiWindow = host.isInMultiWindow())) {
                    dismissForPageSwitch()
                }
            }

            override fun onActivityPaused(activity: Activity) {
                session?.let { s -> s.pageSwitchDetector?.onPaused(isHost = s.activityRef.get() === activity) }
            }

            override fun onActivityStopped(activity: Activity) {
                val s = session ?: return
                val isHost = s.activityRef.get() === activity
                val switched =
                    s.pageSwitchDetector?.onStopped(
                        activity = activity,
                        isHost = isHost,
                        isChangingConfigurations = activity.isChangingConfigurations,
                        covers = { other -> (other as? Activity)?.covers(host = activity) == true },
                    )
                if (switched == true) {
                    dismissForPageSwitch()
                    return
                }
                if (!isHost) {
                    return
                }
                if (activity.isChangingConfigurations) {
                    return
                }
                // Pause video playback while backgrounded (saves battery, stops audio).
                // PIP view stays attached — consistent with how regular in-apps survive background.
                if (s.isPlaying && s.videoPlayerWrapper != null) {
                    s.videoPlayerWrapper?.softPause()
                    s.pausedByBackground = true
                }
            }

            override fun onActivityDestroyed(activity: Activity) {
                val s = session ?: return
                if (s.activityRef.get() != activity) {
                    return
                }
                if (activity.isChangingConfigurations) {
                    detachForRotation(s, activity)
                } else {
                    // Activity is being destroyed (finish() or system kill) — clean up PIP
                    if (session != null) {
                        cleanupSession()
                    }
                }
            }

            override fun onActivityCreated(a: Activity, b: Bundle?) {
                // No-op: PIP reacts to started/resumed/paused/stopped/destroyed only
            }

            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {
                // No-op: PIP reacts to started/resumed/paused/stopped/destroyed only
            }
        }

    // ─── Rotation support ─────────────────────────────────────────────────────────

    private fun detachForRotation(s: PIPSession, activity: Activity) {
        // Save playback state; detach Surface (keeps decode buffer for seamless resume)
        s.videoPlayerWrapper?.detachSurface()
        // Remove view hierarchy; video player wrapper stays alive in session
        s.pipRootContainer?.let { container ->
            container.detach()
            (container.parent as? ViewGroup)?.removeView(container)
        }
        s.pipRootContainer = null

        // Schedule re-attach when the next Activity instance of the same class starts
        pendingRotationReattach = true
        pendingReattachClassName = activity.javaClass.name
    }

    private fun reattachTo(activity: Activity, s: PIPSession) {
        s.activityRef = WeakReference(activity)
        val container = PIPRootContainer(activity)
        container.onDismissRequested = { runOnMain { dismissInternal() } }
        container.onCloseButtonClicked = { runOnMain { dismissInternal(DismissReason.UserClose) } }
        container.onShowFailed = { runOnMain { dismissInternal(DismissReason.ShowFailed, animate = false) } }
        container.setupBackPressCallback(activity)
        s.pipRootContainer = container
        activity.contentView.addView(
            container,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        container.bindSession(
            s,
            isReattach = true,
            resourceProvider = resourceProvider,
            mediaExecutor = ensureMediaExecutor(),
        )
    }

    /**
     * Closes at once, without the exit animation: the user is already on another screen, so nobody would see it, and an
     * animation on a covered or stopped screen may never finish, which would keep the in-app slot busy.
     */
    private fun dismissForPageSwitch() = dismissInternal(DismissReason.PageSwitch, animate = false)

    private fun cleanupSession() {
        // Called from ActivityLifecycleCallbacks when Activity is destroyed (non-config).
        // No animation, no onClose callback — just tear down immediately.
        dismissInternal(DismissReason.SessionCleanup, animate = false)
    }

    private fun removeLifecycleObserver(s: PIPSession) {
        val observer = s.lifecycleObserver ?: return
        s.lifecycleOwner?.lifecycle?.removeObserver(observer)
        s.lifecycleObserver = null
        s.lifecycleOwner = null
    }

    private fun unregisterCallbacks() {
        applicationRef?.unregisterActivityLifecycleCallbacks(lifecycleCallbacks)
        applicationRef = null
        callbacksRegistered = false
    }

    // ─── Threading ────────────────────────────────────────────────────────────────

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun ensureMediaExecutor(): ExecutorService {
        return mediaExecutor ?: Executors.newSingleThreadExecutor().also { mediaExecutor = it }
    }

    private fun shutdownMediaExecutor() {
        mediaExecutor?.shutdown()
        mediaExecutor = null
    }
}

// ─── Extension ────────────────────────────────────────────────────────────────────

private val Activity.contentView: FrameLayout
    get() = findViewById(android.R.id.content)

/**
 * Rule 2 of the page-switch detector: does this Activity cover [host]? See [coversHost]. The window areas come from
 * each Activity's root view; the task id (a call to the system process) is read only when the areas cannot decide.
 */
private fun Activity.covers(host: Activity): Boolean =
    coversHost(screenArea(), host.screenArea()) { taskId == host.taskId }

/**
 * This Activity's window in screen pixels, from its root view: plain field reads, no call to the system process. Null
 * before the window's first layout.
 */
private fun Activity.screenArea(): PIPScreenArea? {
    val root = window?.peekDecorView() ?: return null
    if (!root.isAttachedToWindow || root.width == 0 || root.height == 0) {
        return null
    }
    val xy = IntArray(2)
    root.getLocationOnScreen(xy)
    val displayId = root.display?.displayId ?: Display.INVALID_DISPLAY
    return PIPScreenArea(
        left = xy[0],
        top = xy[1],
        right = xy[0] + root.width,
        bottom = xy[1] + root.height,
        displayId = displayId,
    )
}

/** Split screen or freeform window (Android 7+, API 24). Android 6 has no multi-window. */
private fun Activity?.isInMultiWindow(): Boolean =
    this != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInMultiWindowMode
