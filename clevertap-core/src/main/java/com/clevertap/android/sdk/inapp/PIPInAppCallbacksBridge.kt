package com.clevertap.android.sdk.inapp

import android.os.Bundle
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.inapp.pipsdk.PIPCallbacks
import com.clevertap.android.sdk.inapp.pipsdk.PIPMediaType

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class PIPInAppCallbacksBridge(
    private val inAppNotification: CTInAppNotification,
    private val inAppListener: InAppListener,
    private val showFailureHandler: PIPShowFailureHandler,
    private val logger: ILogger,
) : PIPCallbacks {

    private companion object {
        const val LOG_TAG = "PIPInAppCallbacksBridge"
    }

    override fun onShow() {
        logger.debug(LOG_TAG, "PIP onShow for campaign: ${inAppNotification.campaignId}")
        inAppListener.inAppNotificationDidShow(inAppNotification, null)
    }

    override fun onClose() {
        logger.debug(LOG_TAG, "PIP onClose for campaign: ${inAppNotification.campaignId}")
        inAppListener.inAppNotificationDidDismiss(inAppNotification, null)
    }

    /**
     * Close (X) button tap. Raises a "Notification Clicked" event with close descriptors (`wzrk_element_id =
     * closeButton`, `wzrk_c2a = Dismiss Button`, `wzrk_action = close`, `wzrk_data = close`), matching every other
     * in-app type's close button. The dismiss itself is reported separately via the [onClose] that follows.
     */
    override fun onCloseButtonClick() {
        logger.debug(LOG_TAG, "PIP onCloseButtonClick for campaign: ${inAppNotification.campaignId}")
        val extras = Bundle().apply { putString(Constants.KEY_WZRK_ELEMENT_ID, Constants.INAPP_ELEMENT_ID_CLOSE) }
        inAppListener.inAppNotificationActionTriggered(
            inAppNotification = inAppNotification,
            action = CTInAppAction.createCloseAction(),
            callToAction = Constants.INAPP_CTA_DISMISS_BUTTON,
            additionalData = extras,
            activityContext = null,
        )
    }

    /**
     * Programmatic dismiss via the public dismissPipInApp() API. Raises a "Notification Clicked" event with the
     * API-dismiss descriptors (`wzrk_element_id = dismissApi`, `wzrk_c2a = Dismiss PiP API`, `wzrk_action = close`,
     * `wzrk_data = close`). The event records the API call itself and fires even when the PIP was still loading (never
     * visible) — it may therefore precede or lack a Viewed event. The dismiss itself is reported separately via the
     * [onClose] that follows.
     */
    override fun onApiDismiss() {
        logger.debug(LOG_TAG, "PIP onApiDismiss for campaign: ${inAppNotification.campaignId}")
        val extras = Bundle().apply { putString(Constants.KEY_WZRK_ELEMENT_ID, Constants.INAPP_ELEMENT_ID_DISMISS_API) }
        inAppListener.inAppNotificationActionTriggered(
            inAppNotification = inAppNotification,
            action = CTInAppAction.createCloseAction(),
            callToAction = Constants.INAPP_CTA_DISMISS_PIP_API,
            additionalData = extras,
            activityContext = null,
        )
    }

    /**
     * PIP closed because the user left its screen (campaign option `closeOnPageSwitch`). Raises a "Notification
     * Clicked" event with the page-switch descriptors (`wzrk_element_id = pageSwitch`, `wzrk_c2a = Dismiss PiP on Page
     * Switch`, `wzrk_action = close`), the same values as iOS. Only for a PIP that was shown, so it always follows a
     * Viewed. The dismiss itself is reported separately via the [onClose] that follows.
     */
    override fun onPageSwitchDismiss() {
        logger.debug(LOG_TAG, "PIP onPageSwitchDismiss for campaign: ${inAppNotification.campaignId}")
        val extras = Bundle().apply { putString(Constants.KEY_WZRK_ELEMENT_ID, Constants.INAPP_ELEMENT_ID_PAGE_SWITCH) }
        inAppListener.inAppNotificationActionTriggered(
            inAppNotification = inAppNotification,
            action = CTInAppAction.createCloseAction(),
            callToAction = Constants.INAPP_CTA_DISMISS_PIP_PAGE_SWITCH,
            additionalData = extras,
            activityContext = null,
        )
    }

    override fun onAction() {
        val onClick = inAppNotification.pipConfigJson?.optJSONObject("onClick")
        val action = CTInAppAction.createFromJson(onClick) ?: return
        val callToAction = onClick?.optString("c2a", "").orEmpty()
        logger.debug(LOG_TAG, "PIP onAction for campaign: ${inAppNotification.campaignId}, type: ${action.type}")
        // Last parameter (activityContext) is null — here's why:
        //
        // Regular in-apps pass Activity context because they live inside
        // InAppNotificationActivity (a transparent Activity). When the user taps a URL:
        //   Task: [MainActivity → InAppNotificationActivity]
        //   → InAppNotificationActivity FINISHES → task is now just [MainActivity]
        //   → Browser opens in a separate task → [Chrome]
        //   → Android might KILL [MainActivity] task (low memory, it's in background)
        //   → Back from Chrome → launcher ❌ (app task was killed)
        // Passing Activity context keeps Chrome in the app's task, avoiding this.
        //
        // PIP doesn't have this problem because PIP is a View overlay, NOT an Activity.
        // When PIP dismisses, it just removes a View — the user's Activity stays running:
        //   Task: [MainActivity]  ← PIP is a View on top, not in the task stack
        //   → PIP dismisses (removes View, Activity stays alive)
        //   → Browser opens in a separate task → [Chrome]
        //   → [MainActivity] task is still alive (it was foreground just before Chrome)
        //   → Back from Chrome → MainActivity ✓
        //
        // No Activity finishes, so the app's task is never at risk of being killed
        // because it was never reduced to an empty/background state.
        //
        // PIP exposes a single CTA surface, so its element id is the fixed literal "button-cta"
        val extras = Bundle().apply { putString(Constants.KEY_WZRK_ELEMENT_ID, Constants.INAPP_ELEMENT_ID_PIP_CTA) }
        inAppListener.inAppNotificationActionTriggered(
            inAppNotification = inAppNotification,
            action = action,
            callToAction = callToAction,
            additionalData = extras,
            activityContext = null,
        )
    }

    // The callbacks below are PIP-specific events with no corresponding InAppListener method.
    // They are intentionally log-only for diagnostics. If SDK-level forwarding is needed in the
    // future, add new methods to InAppListener and wire them here.

    override fun onExpand() {
        logger.debug(LOG_TAG, "PIP onExpand for campaign: ${inAppNotification.campaignId}")
    }

    override fun onCollapse() {
        logger.debug(LOG_TAG, "PIP onCollapse for campaign: ${inAppNotification.campaignId}")
    }

    override fun onPlaybackStarted() {
        logger.debug(LOG_TAG, "PIP onPlaybackStarted for campaign: ${inAppNotification.campaignId}")
    }

    override fun onPlaybackPaused() {
        logger.debug(LOG_TAG, "PIP onPlaybackPaused for campaign: ${inAppNotification.campaignId}")
    }

    override fun onMediaError(url: String, error: String) {
        logger.debug(
            LOG_TAG,
            "PIP onMediaError for campaign: ${inAppNotification.campaignId}, url: $url, error: $error",
        )
    }

    override fun onShowFailed(mediaType: PIPMediaType) {
        logger.debug(LOG_TAG, "PIP onShowFailed for campaign: ${inAppNotification.campaignId}, mediaType: $mediaType")
        showFailureHandler.onPIPShowFailed(inAppNotification, mediaType)
    }
}
