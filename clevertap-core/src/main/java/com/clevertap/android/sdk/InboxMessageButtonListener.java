package com.clevertap.android.sdk;

import java.util.HashMap;

/**
 * Receives the custom key-value pairs of an App Inbox button. Register it with
 * {@link CleverTapAPI#setInboxMessageButtonListener(InboxMessageButtonListener)}.
 * <p>
 * Kept in Java on purpose (SDK-6395) so the 8.x bytecode shape stays the same. The parameter is
 * unannotated on purpose, so a Kotlin override compiles whether it declares it as {@code T} or
 * {@code T?}, as 8.x code could. The {@code @param} states whether the SDK can pass {@code null}.
 * Do not convert this file to Kotlin.
 *
 * @see InboxMessageListener
 */
public interface InboxMessageButtonListener {

    /**
     * callback to transfer payload when inbox button is clicked
     * <p>
     * Called on the main thread, only for buttons that carry key-value pairs, and after
     * {@link InboxMessageListener#onInboxItemClicked}.
     *
     * @param payload the key-value pairs configured on the clicked button; never null or empty
     */
    void onInboxButtonClick(HashMap<String, String> payload);
}
