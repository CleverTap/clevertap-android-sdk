package com.clevertap.android.sdk.inapp.pipsdk.internal.view

import android.app.Activity
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.annotation.RestrictTo
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.clevertap.android.sdk.inapp.images.FileResourceProvider
import com.clevertap.android.sdk.inapp.pipsdk.PIPAnimation
import com.clevertap.android.sdk.inapp.pipsdk.PIPAnimationConfig
import com.clevertap.android.sdk.inapp.pipsdk.PIPMediaType
import com.clevertap.android.sdk.inapp.pipsdk.internal.engine.PIPAnimator
import com.clevertap.android.sdk.inapp.pipsdk.internal.engine.PIPPositionResolver
import com.clevertap.android.sdk.inapp.pipsdk.internal.engine.dpToPx
import com.clevertap.android.sdk.inapp.pipsdk.internal.engine.percentOf
import com.clevertap.android.sdk.inapp.pipsdk.internal.session.PIPSession
import java.util.concurrent.ExecutorService

/**
 * Full-screen transparent overlay added to [android.R.id.content].
 *
 * Hosts both [PIPCompactView] and [PIPExpandedView]. The shared [PIPMediaView] is physically moved between them during
 * expand/collapse transitions.
 *
 * Touch events pass through to the app in compact mode because [onInterceptTouchEvent] returns false and this
 * ViewGroup's [onTouchEvent] is not overridden (default returns false for ACTION_DOWN when no child consumed it,
 * letting siblings receive the event).
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class PIPRootContainer(context: Context) : FrameLayout(context) {

    /** Called by internal close/dismiss actions — wired to PIPManager.dismissInternal. */
    var onDismissRequested: (() -> Unit)? = null

    /**
     * Called specifically when the user taps the close (X) button, so the dismissal can be attributed as a close-button
     * click (distinct from a CTA-triggered or media-fail dismiss).
     */
    var onCloseButtonClicked: (() -> Unit)? = null

    /**
     * Called when media failed to load during fresh show — PIP was never visible. Wired to silent cleanup in PIPManager
     * (no animation, no onClose).
     */
    var onShowFailed: (() -> Unit)? = null

    var isExpanded = false
        private set

    private var session: PIPSession? = null
    private var compactView: PIPCompactView? = null
    private var expandedView: PIPExpandedView? = null
    private var mediaView: PIPMediaView? = null
    private var backCallback: OnBackPressedCallback? = null
    private var layoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
    private var safeInsets: Insets = Insets.NONE

    init {
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, windowInsets ->
            val newInsets =
                windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
                )
            if (newInsets != safeInsets) {
                safeInsets = newInsets
                repositionCompactIfNeeded()
            }
            windowInsets // pass through — do NOT consume
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
    }

    // ─── Public API called by PIPManager ─────────────────────────────────────────

    fun bindSession(
        s: PIPSession,
        isReattach: Boolean = false,
        resourceProvider: FileResourceProvider? = null,
        mediaExecutor: ExecutorService? = null,
    ) {
        session = s

        val actionHandler: () -> Unit = {
            reportShown(s) // a click is always reported after its Viewed
            s.config.callbacks?.onAction()
            // Dismiss PIP after action (same behavior as regular in-apps)
            onDismissRequested?.invoke()
        }

        // Expanded view — GONE until user expands
        val ev = createExpandedView(s, actionHandler)
        // Shared media view — created but not yet initialized
        val mv = PIPMediaView(context)
        mediaView = mv
        // Compact view — invisible until positioned by onMediaReady
        val cv = createCompactView(s, mv, actionHandler)

        // Wire callbacks BEFORE media init so synchronous signals (cached media) are caught
        mv.onVideoFallback = {
            cv.hideVideoControls()
            ev.hideVideoControls()
        }
        // Sync play/pause icon when ExoPlayer's playing state changes on its own
        // (e.g., buffering → playing after network recovery). Without this, the
        // button only updates on user tap.
        mv.onPlayStateChanged = { isPlaying ->
            cv.syncPlayPauseIcon(isPlaying)
            ev.syncPlayPauseIcon(isPlaying)
        }
        mv.onMediaReady = {
            post {
                if (width == 0 || height == 0) {
                    return@post
                }
                cv.bindVideoControls(mv)
                if (isReattach && s.isExpanded) {
                    positionAndShow(s, cv, isReattach = true)
                    expandToFull()
                } else {
                    positionAndShow(s, cv, isReattach)
                }
            }
        }
        mv.onAllMediaFailed = {
            post {
                if (isReattach) {
                    // PIP was visible before rotation — dismiss properly with onClose
                    onDismissRequested?.invoke()
                } else {
                    // PIP was never shown — silent cleanup, no animation, no onClose
                    onShowFailed?.invoke()
                }
            }
        }

        // Start media loading — onMediaReady or onAllMediaFailed will fire
        if (isReattach) {
            mv.rebindSurface(s, resourceProvider!!, mediaExecutor!!)
        } else {
            mv.initialize(
                config = s.config,
                session = s,
                resourceProvider = resourceProvider!!,
                mediaExecutor = mediaExecutor!!,
            )
        }
    }

    private fun createExpandedView(s: PIPSession, actionHandler: () -> Unit): PIPExpandedView {
        val ev =
            PIPExpandedView(
                context,
                showCloseButton = s.config.showCloseButton,
                hasAction = s.config.action != null,
                showExpandCollapseButton = s.config.showExpandCollapseButton,
                showPlayPauseButton = s.config.showPlayPauseButton,
                showMuteButton = s.config.showMuteButton,
                onTap = s.config.onTap,
                mediaDescription = s.config.mediaContentDescription,
                onCollapse = { collapseToCompact() },
                onClose = { closeButtonClicked(s) },
                onAction = actionHandler,
            )
        expandedView = ev
        ev.visibility = View.GONE
        addView(ev, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        return ev
    }

    private fun createCompactView(
        s: PIPSession,
        mv: PIPMediaView,
        actionHandler: () -> Unit,
    ): PIPCompactView {
        val cv =
            PIPCompactView(
                context = context,
                mediaView = mv,
                session = s,
                onExpand = { expandToFull() },
                onClose = { closeButtonClicked(s) },
                onAction = actionHandler,
                onTouchDown = { reportShown(s) },
            )
        cv.getSafeInsets = { safeInsets }
        compactView = cv
        cv.visibility = View.INVISIBLE
        addView(cv)
        return cv
    }

    /** Animate the active view out, then call [onDone] for final cleanup. */
    fun dismiss(onDone: () -> Unit) {
        val s =
            session
                ?: run {
                    onDone()
                    return
                }
        val activeView: View =
            if (isExpanded) {
                expandedView ?: this
            } else {
                compactView ?: this
            }
        PIPAnimator.animateOut(activeView, effectiveAnimConfig(s), onDone)
    }

    /**
     * Cancel timers and unregister back-press callback.
     *
     * @param releaseMedia true on final dismiss to release renderer resources (GIF bytes, image bitmaps). Must be false
     *   on rotation — video ExoPlayer lives in PIPSession and must survive for reattach.
     */
    fun detach(releaseMedia: Boolean = false) {
        // Safety net: remove layout listener if it hasn't fired yet (e.g., rapid dismiss before first layout)
        layoutListener?.let {
            compactView?.viewTreeObserver?.removeOnGlobalLayoutListener(it)
            layoutListener = null
        }
        compactView?.detach()
        expandedView?.detach()
        if (releaseMedia) {
            mediaView?.release()
        }
        backCallback?.remove()
    }

    fun setupBackPressCallback(activity: Activity) {
        val componentActivity = activity as? ComponentActivity ?: return
        val cb =
            object : OnBackPressedCallback(false) {
                override fun handleOnBackPressed() {
                    collapseToCompact()
                }
            }
        backCallback = cb
        componentActivity.onBackPressedDispatcher.addCallback(cb)
    }

    // ─── State transitions ────────────────────────────────────────────────────────

    private fun expandToFull() {
        val s = session ?: return
        val cv = compactView ?: return
        val ev = expandedView ?: return
        val mv = mediaView ?: return

        isExpanded = true
        s.isExpanded = true
        backCallback?.isEnabled = true
        cv.visibility = View.INVISIBLE

        // Make expanded visible first so its dimensions are valid in bindMedia
        ev.alpha = 0f
        ev.visibility = View.VISIBLE

        // Move shared media view from compact → expanded
        cv.removeView(mv)

        ev.bindMedia(mv) {
            // Restart GIF animation after reparenting (no-op for video/image)
            mv.onContainerChanged()
            // onReady fires from post{} after layout — media container is correctly sized
            PIPAnimator.animateExpand(ev, ev.mediaContainer) { s.config.callbacks?.onExpand() }
        }
    }

    private fun collapseToCompact() {
        val s = session ?: return
        val cv = compactView ?: return
        val ev = expandedView ?: return
        val mv = mediaView ?: return

        isExpanded = false
        s.isExpanded = false
        backCallback?.isEnabled = false

        PIPAnimator.animateCollapse(ev) {
            // Move shared media view back to compact (index 0 = beneath controls overlay)
            ev.mediaContainer.removeView(mv)
            cv.addView(mv, 0, LayoutParams(MATCH_PARENT, MATCH_PARENT))
            // Restart GIF animation after reparenting (no-op for video/image)
            mv.onContainerChanged()
            ev.visibility = View.GONE
            cv.visibility = View.VISIBLE
            cv.syncMuteIcon(mv.isMuted)
            cv.syncPlayPauseIcon(mv.isPlaying)
            // Same as iOS: back in the small window, show the controls again for the auto-hide delay. In redirect /
            // expand mode they are always visible already, so this does nothing there.
            cv.controlsOverlay.showControls()
            s.config.callbacks?.onCollapse()
        }
    }

    // ─── Touch pass-through ───────────────────────────────────────────────────────

    /**
     * Always return false: children handle their own areas; outside them the event falls through to the app's layout
     * sibling in the content FrameLayout.
     */
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = false

    // ─── Helpers ──────────────────────────────────────────────────────────────────

    private fun positionAndShow(s: PIPSession, cv: PIPCompactView, isReattach: Boolean) {
        var pipW = (width * s.config.widthPercent / 100f).toInt().coerceAtLeast(1)
        var pipH = (pipW * s.config.aspectRatioDenominator / s.config.aspectRatioNumerator).toInt().coerceAtLeast(1)

        val hMarginPx = s.config.horizontalEdgeMarginPercent.percentOf(width)
        val vMarginPx = s.config.verticalEdgeMarginPercent.percentOf(height)
        val bottomOffsetPx = PIPDimens.BOTTOM_NAV_OFFSET_DP.dpToPx(context)

        // Clamp height to MAX_HEIGHT_PERCENT of container to prevent overflow in landscape
        // with tall aspect ratios (e.g., 9:16 at 35% width). Using a percentage cap rather
        // than full height minus margins ensures the 9-point snap grid still has meaningful
        // vertical differentiation between TOP/CENTER/BOTTOM positions.
        val maxH = (height * MAX_HEIGHT_PERCENT / 100f).toInt()
        if (pipH > maxH) {
            pipH = maxH.coerceAtLeast(1)
            pipW = (pipH * s.config.aspectRatioNumerator / s.config.aspectRatioDenominator).toInt().coerceAtLeast(1)
        }

        // Add border padding AFTER clamping so media area keeps the correct aspect ratio
        val borderPx =
            if (s.config.borderEnabled && s.config.borderWidthDp > 0 && s.config.mediaType != PIPMediaType.VIDEO) {
                s.config.borderWidthDp.dpToPx(context)
            } else {
                0
            }
        if (borderPx > 0) {
            val totalPadding = borderPx * 2
            pipW += totalPadding
            pipH += totalPadding
        }

        cv.updateIconSizes(pipW)

        if (isReattach) {
            // Skip the layout listener: pipW/pipH are the target sizes and MOVE_IN is never
            // played on reattach, so measured dimensions are not needed.
            cv.layoutParams = LayoutParams(pipW, pipH)
            val anchors =
                PIPPositionResolver.resolveAnchors(
                    containerWidth = width,
                    containerHeight = height,
                    pipWidth = pipW,
                    pipHeight = pipH,
                    horizontalMarginPx = hMarginPx,
                    verticalMarginPx = vMarginPx,
                    safeInsets = safeInsets,
                    bottomOffsetPx = bottomOffsetPx,
                )
            val anchor = anchors[s.currentPosition] ?: return
            cv.x = anchor.x
            cv.y = anchor.y
            cv.visibility = View.VISIBLE // show immediately; scrim in PIPMediaView covers black flash
            return
        }

        // Fresh show: wait for layout pass so cv.width/height are valid for MOVE_IN animation.
        cv.layoutParams = LayoutParams(pipW, pipH)
        val listener =
            object : ViewTreeObserver.OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    cv.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    layoutListener = null
                    val anchors =
                        PIPPositionResolver.resolveAnchors(
                            containerWidth = width,
                            containerHeight = height,
                            pipWidth = cv.width,
                            pipHeight = cv.height,
                            horizontalMarginPx = hMarginPx,
                            verticalMarginPx = vMarginPx,
                            safeInsets = safeInsets,
                            bottomOffsetPx = bottomOffsetPx,
                        )
                    val anchor = anchors[s.currentPosition] ?: return
                    cv.visibility = View.VISIBLE
                    PIPAnimator.animateIn(
                        view = cv,
                        anchor = anchor,
                        animationConfig = effectiveAnimConfig(s),
                        containerWidth = width,
                        containerHeight = height,
                    ) {
                        // Closed while still appearing (instant dismiss): no Viewed for a PIP that is already gone
                        reportShown(s)
                    }
                }
            }
        layoutListener = listener
        cv.viewTreeObserver.addOnGlobalLayoutListener(listener)
    }

    /** The close (X) button: Viewed first if the PIP was still appearing, then the click and the dismiss. */
    private fun closeButtonClicked(s: PIPSession) {
        reportShown(s)
        onCloseButtonClicked?.invoke()
    }

    /**
     * Reports onShow (the Viewed event) once, at the first of: the entry animation ends, or the user touches or clicks
     * the PIP while it is still appearing. A user who taps the PIP has seen it, so its click must never arrive without
     * a Viewed. Example: a 1 s fade-in, X tapped at 0.4 s. The close cancels the fade, so without this the Viewed would
     * never be sent and the Clicked would have none. Never reports for a PIP that was already dismissed (a page switch
     * or a new PIP while it was appearing closes it silently).
     */
    private fun reportShown(s: PIPSession) {
        if (!s.isDismissed && s.markShown()) {
            s.config.callbacks?.onShow()
        }
    }

    private fun repositionCompactIfNeeded() {
        val s = session ?: return
        val cv = compactView ?: return
        if (cv.visibility != View.VISIBLE) {
            return
        }
        if (width == 0 || height == 0) {
            return
        }
        val hMarginPx = s.config.horizontalEdgeMarginPercent.percentOf(width)
        val vMarginPx = s.config.verticalEdgeMarginPercent.percentOf(height)
        val bottomOffsetPx = PIPDimens.BOTTOM_NAV_OFFSET_DP.dpToPx(context)
        val anchors =
            PIPPositionResolver.resolveAnchors(
                containerWidth = width,
                containerHeight = height,
                pipWidth = cv.width,
                pipHeight = cv.height,
                horizontalMarginPx = hMarginPx,
                verticalMarginPx = vMarginPx,
                safeInsets = safeInsets,
                bottomOffsetPx = bottomOffsetPx,
            )
        val anchor = anchors[s.currentPosition] ?: return
        cv.x = anchor.x
        cv.y = anchor.y
    }

    /**
     * Returns the animation config, overriding DISSOLVE → INSTANT for video (SurfaceView ignores parent alpha, so fade
     * animations don't work).
     */
    private fun effectiveAnimConfig(s: PIPSession): PIPAnimationConfig {
        val cfg = s.config.animationConfig
        return if (mediaView?.isVideoType == true && cfg.type == PIPAnimation.DISSOLVE) {
            cfg.copy(type = PIPAnimation.INSTANT)
        } else {
            cfg
        }
    }

    private companion object {
        /**
         * Max PIP height as percentage of container height. Prevents overflow in landscape with tall aspect ratios
         * while leaving room for vertical snap positioning.
         */
        const val MAX_HEIGHT_PERCENT = 40
    }
}
