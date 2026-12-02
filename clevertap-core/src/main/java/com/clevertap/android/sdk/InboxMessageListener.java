package com.clevertap.android.sdk;

import com.clevertap.android.sdk.inbox.CTInboxMessage;

/**
 * Receives App Inbox item and CTA clicks. Register it with
 * {@link CleverTapAPI#setCTInboxMessageListener(InboxMessageListener)}.
 * <p>
 * Kept in Java on purpose (SDK-6395) so the 8.x bytecode shape stays the same. The parameters are
 * unannotated on purpose, so a Kotlin override compiles whether it declares them as {@code T} or
 * {@code T?}, as 8.x code could. Each {@code @param} states whether the SDK can pass {@code null}.
 * Do not convert this file to Kotlin.
 *
 * @see InboxMessageButtonListener
 */
public interface InboxMessageListener {
    /**
     * Called for every App Inbox item click and every CTA click. For a CTA with custom key-value
     * pairs, {@link InboxMessageButtonListener#onInboxButtonClick} is also called afterwards.
     * <p>
     * Called on the main thread.
     *
     * @param message          the instance of {@link CTInboxMessage}; never null
     * @param contentPageIndex the page index of the content. It makes sense for the carousel templates.
     *                         For non-carousel templates, it is 0 as they have only one page of content.
     * @param buttonIndex      the button index corresponds to the CTA button clicked (0, 1, or 2) in
     *                         the App Inbox, which supports up to three CTAs.
     *                         A value of -1 indicates an app inbox item click.
     */
    void onInboxItemClicked(CTInboxMessage message, int contentPageIndex, int buttonIndex);
}
