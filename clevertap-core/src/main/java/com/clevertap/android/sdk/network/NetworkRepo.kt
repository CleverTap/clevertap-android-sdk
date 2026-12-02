package com.clevertap.android.sdk.network

import android.content.Context
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.StorageHelper
import com.clevertap.android.sdk.utils.Clock
import java.security.SecureRandom

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class NetworkRepo(
    val context: Context,
    val config: CleverTapInstanceConfig,
    val generateRandomDelay: () -> Int = {
        val randomGen = SecureRandom()
        (randomGen.nextInt(MAX_RANDOM_DELAY_SECONDS) + 1) * 1000
    },
    val clock: Clock = Clock.SYSTEM,
) {

    companion object {
        const val KEY_DOMAIN_NAME: String = "comms_dmn"
        const val SPIKY_KEY_DOMAIN_NAME: String = "comms_dmn_spiky"
        const val KEY_LAST_TS: String = "comms_last_ts"
        const val KEY_FIRST_TS: String = "comms_first_ts"
        const val PUSH_DELAY_MS: Int = 1000
        const val MAX_DELAY_FREQUENCY: Int = 1000 * 60 * 10

        /** Upper bound (exclusive) of the random 1–10 s delay. */
        private const val MAX_RANDOM_DELAY_SECONDS = 10

        /** Retries that use the fixed 1 s delay before backing off. */
        private const val FAST_RETRY_COUNT = 10

        /** Lifetime of a mute stored under the legacy (seconds) key. */
        private const val LEGACY_MUTE_DURATION_SECONDS = 24 * 60 * 60
    }

    fun getFirstRequestTs(): Int {
        return StorageHelper.getIntFromPrefs(
            context = context,
            accountId = config.accountId,
            rawKey = KEY_FIRST_TS,
            defaultValue = 0,
        )
    }

    fun setFirstRequestTs(firstRequestTs: Int) {
        StorageHelper.putInt(
            context = context,
            accountId = config.accountId,
            key = KEY_FIRST_TS,
            value = firstRequestTs,
        )
    }

    fun clearFirstRequestTs() {
        StorageHelper.putInt(
            context = context,
            accountId = config.accountId,
            key = KEY_FIRST_TS,
            value = 0,
        )
    }

    fun setLastRequestTs(lastRequestTs: Int) {
        StorageHelper.putInt(
            context = context,
            accountId = config.accountId,
            key = KEY_LAST_TS,
            value = lastRequestTs,
        )
    }

    fun clearLastRequestTs() {
        StorageHelper.putInt(
            context = context,
            accountId = config.accountId,
            key = KEY_LAST_TS,
            value = 0,
        )
    }

    fun getLastRequestTs(): Int {
        return StorageHelper.getIntFromPrefs(
            context = context,
            accountId = config.accountId,
            rawKey = KEY_LAST_TS,
            defaultValue = 0,
        )
    }

    /**
     * @return true if the current time is before the mute expiry timestamp. Also handles migration from the old SDK's
     *   comms_mtd key (epoch seconds) to the new comms_mute_expiry_ts key (absolute epoch milliseconds).
     */
    fun isMuted(): Boolean {
        val now = clock.currentTimeMillis()
        val muteExpiryMs = getMuteExpiry()
        if (muteExpiryMs > 0) {
            return now < muteExpiryMs
        }
        // Migration: check old key for an active mute from a previous SDK version
        @Suppress("DEPRECATION") val legacyMuteTs = getMuted()
        if (legacyMuteTs > 0) {
            val legacyExpiryMs = (legacyMuteTs + LEGACY_MUTE_DURATION_SECONDS) * 1000L
            if (now < legacyExpiryMs) {
                // Migrate to new format so this path is only hit once
                setMuteExpiry(legacyExpiryMs)
                return true
            }
        }
        return false
    }

    /** @return the mute expiry timestamp in epoch milliseconds, or 0 if not muted. */
    fun getMuteExpiry(): Long {
        return StorageHelper.getLongFromPrefs(
            context = context,
            accountId = config.accountId,
            rawKey = Constants.KEY_MUTE_EXPIRY,
            defaultValue = 0L,
            nameSpace = null,
        )
    }

    /**
     * @return timestamp from epoch since SDK was muted in seconds.
     * @deprecated Use [getMuteExpiry] instead. Retained for migration from older SDK versions.
     */
    @Deprecated("Use getMuteExpiry() instead")
    fun getMuted(): Int {
        return StorageHelper.getIntFromPrefs(
            context = context,
            accountId = config.accountId,
            rawKey = Constants.KEY_MUTED,
            defaultValue = 0,
        )
    }

    /**
     * Sets the mute state with the default 24-hour duration. When muted, stores an absolute expiry timestamp (now +
     * 24h) in milliseconds.
     */
    fun setMuted(mute: Boolean) {
        if (mute) {
            val expiryMs = clock.currentTimeMillis() + Constants.DEFAULT_MUTE_DURATION_MS
            setMuteExpiry(expiryMs)
        } else {
            setMuteExpiry(0L)
        }
    }

    /**
     * Sets the mute expiry to a specific absolute epoch timestamp in milliseconds. The backend sends this value via the
     * X-WZRK-MUTE-DURATION header.
     */
    fun setMuteExpiry(expiryMs: Long) {
        StorageHelper.putLong(
            context,
            StorageHelper.storageKeyWithSuffix(config.accountId, Constants.KEY_MUTE_EXPIRY),
            expiryMs,
        )
    }

    /**
     * Clears any active mute state, allowing the SDK to resume normal event tracking and network operations
     * immediately.
     */
    fun unmute() {
        setMuteExpiry(0L)
    }

    fun setDomain(domainName: String?) {
        StorageHelper.putString(
            context = context,
            accountId = config.accountId,
            key = KEY_DOMAIN_NAME,
            value = domainName,
        )
    }

    fun getDomain(): String? {
        return StorageHelper.getStringFromPrefs(
            context = context,
            accountId = config.accountId,
            rawKey = KEY_DOMAIN_NAME,
            defaultValue = null,
        )
    }

    fun getSpikyDomain(): String? {
        return StorageHelper.getStringFromPrefs(
            context = context,
            accountId = config.accountId,
            rawKey = SPIKY_KEY_DOMAIN_NAME,
            defaultValue = null,
        )
    }

    fun setSpikyDomain(spikyDomainName: String) {
        StorageHelper.putString(
            context = context,
            accountId = config.accountId,
            key = SPIKY_KEY_DOMAIN_NAME,
            value = spikyDomainName,
        )
    }

    fun getMinDelayFrequency(
        currentDelay: Int,
        networkRetryCount: Int,
    ): Int {
        config.logger.debug(config.accountId, "Network retry #$networkRetryCount")

        // Retry with delay as 1s for first 10 retries
        if (networkRetryCount < FAST_RETRY_COUNT) {
            config.logger.debug(
                config.accountId,
                "Failure count is $networkRetryCount. Setting delay frequency to 1s",
            )
            return PUSH_DELAY_MS
        }

        if (config.accountRegion == null) {
            // Retry with delay as 1s if region is null in case of eu1
            config.logger.debug(config.accountId, "Setting delay frequency to 1s")
            return PUSH_DELAY_MS
        }

        // Retry with delay as minimum delay frequency and add random number of seconds to scatter traffic
        val delayBy = currentDelay + generateRandomDelay()
        return if (delayBy < MAX_DELAY_FREQUENCY) {
            config.logger.debug(
                config.accountId,
                "Setting delay frequency to $currentDelay",
            )
            delayBy
        } else {
            PUSH_DELAY_MS
        }
    }
}
