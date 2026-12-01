package com.clevertap.android.sdk.interfaces;

import androidx.annotation.RestrictTo;

/**
 * Notifies about the availability of SC domain
 * <p>
 * Kept in Java on purpose (SDK-6395) so the 8.x bytecode shape stays the same for the Signed Call
 * SDK, which implements it. The parameter is unannotated on purpose, so a Kotlin override compiles
 * whether it declares it as {@code T} or {@code T?}. The {@code @param} states whether the SDK can
 * pass {@code null}. Do not convert this file to Kotlin.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
public interface SCDomainListener {

    /**
     * Callback to hand over the SC-domain once it's available
     *
     * @param domain the domain to be used by SC SDK; never null
     */
    void onSCDomainAvailable(String domain);

    /**
     * Callback to notify the unavailability of domain
     */
    void onSCDomainUnavailable();
}
