package com.clevertap.android.sdk.interfaces;

import android.content.Context;
import android.os.Bundle;

import androidx.annotation.Nullable;

import com.clevertap.android.sdk.pushnotification.PushType;

/**
 * Handles push messages and push tokens delivered by a messaging provider (FCM, HMS, ...).
 * <p>
 * The SDK's own implementation is {@link com.clevertap.android.sdk.pushnotification.PushNotificationHandler}.
 * A handler registered with {@code CleverTapAPI.setNotificationHandler} (for example
 * {@code PushTemplateNotificationHandler}) receives Push Template payloads, and one registered with
 * {@code CleverTapAPI.setSignedCallNotificationHandler} receives Signed Call payloads; core renders
 * everything else. Methods are called on the thread that delivers the message or token, for example
 * the messaging service's worker thread.
 * <p>
 * Kept in Java on purpose (SDK-6395) so the 8.x bytecode shape stays the same. Parameters the SDK
 * never passes as {@code null} are unannotated on purpose, so a Kotlin override compiles whether it
 * declares them as {@code T} or {@code T?}, as 8.x code could. Only {@code applicationContext}
 * and {@code pushType} of {@link #onMessageReceived}, which the SDK passes through from its caller
 * and can be {@code null}, are {@code @Nullable}, so a Kotlin override must declare them as
 * {@code Context?} and {@code String?}.
 * Each {@code @param} states the nullability contract. Do not convert this file to Kotlin.
 */
public interface NotificationHandler {

    /**
     * Handles a received push message.
     *
     * @param applicationContext - application context; can be null, because the SDK passes on the
     *                           context its caller gave it
     * @param message            - notification message from cloud messaging owners; never null
     * @param pushType           - a label naming the provider that delivered the message (used in
     *                           logs); can be null, because the SDK passes on its caller's value
     * @return {@code true} if the message was handled (it came from CleverTap), {@code false} otherwise
     */
    boolean onMessageReceived(@Nullable final Context applicationContext, Bundle message,
            @Nullable final String pushType);

    /**
     * Handles a new push token issued by the provider.
     * <p>
     * The SDK calls this only on its own handler, with the values the messaging service passes to
     * it. It is never called on a handler set with {@code CleverTapAPI.setNotificationHandler} or
     * {@code CleverTapAPI.setSignedCallNotificationHandler}.
     *
     * @param applicationContext - application context
     * @param token              - token received from cloud messaging owners
     * @param pushType           - the provider that issued the token
     * @return {@code true} if the token was handled
     */
    boolean onNewToken(Context applicationContext, String token, final PushType pushType);
}
