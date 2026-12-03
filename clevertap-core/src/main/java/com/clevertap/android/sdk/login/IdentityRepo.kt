package com.clevertap.android.sdk.login

import androidx.annotation.RestrictTo

/** Interface to provide Identities related functionality */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal interface IdentityRepo {

    val identitySet: IdentitySet

    /**
     * checks if a given key is an identity or not
     *
     * @param key - String value of key; a `null` key (possible in a Java profile map) is never an identity
     * @return - true , if the given key is an identity key else false.
     */
    fun hasIdentity(key: String?): Boolean
}
