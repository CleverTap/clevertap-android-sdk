package com.clevertap.android.sdk.variables.repo

import android.content.Context
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.StorageHelper.getStringFromPrefs
import com.clevertap.android.sdk.StorageHelper.putString
import com.clevertap.android.sdk.db.DBEncryptionHandler

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class VariablesRepo(
    val context: Context,
    val accountId: String,
    val dbEncryptionHandler: DBEncryptionHandler,
) {

    fun storeDataInCache(data: String) {
        Logger.d("storeDataInCache() called with: data = [$data]")
        try {
            val encryptedData: String = dbEncryptionHandler.wrapDbData(data)
            putString(
                context = context,
                accountId = accountId,
                key = Constants.CACHED_VARIABLES_KEY,
                value = encryptedData,
            )
        } catch (t: Throwable) {
            Logger.d("storeDataInCache failed", t)
        }
    }

    fun loadDataFromCache(): String? {
        var cache =
            getStringFromPrefs(
                context = context,
                accountId = accountId,
                rawKey = Constants.CACHED_VARIABLES_KEY,
                defaultValue = "{}",
            )
        cache = dbEncryptionHandler.unwrapDbData(cache)
        Logger.d("VarCache loaded cache data:\n$cache")
        return cache
    }

    fun storeVariantsInCache(data: String) {
        Logger.d("storeVariantsInCache() called with: data = [$data]")
        try {
            val encryptedData: String = dbEncryptionHandler.wrapDbData(data)
            putString(
                context = context,
                accountId = accountId,
                key = Constants.CACHED_VARIANTS_KEY,
                value = encryptedData,
            )
        } catch (t: Throwable) {
            Logger.d("storeVariantsInCache failed", t)
        }
    }

    fun loadVariantsFromCache(): String? {
        var cache =
            getStringFromPrefs(
                context = context,
                accountId = accountId,
                rawKey = Constants.CACHED_VARIANTS_KEY,
                defaultValue = "[]",
            )
        cache = dbEncryptionHandler.unwrapDbData(cache)
        Logger.d("VarCache loaded variants cache data:\n$cache")
        // getStringFromPrefs returns non null default.
        return cache
    }
}
