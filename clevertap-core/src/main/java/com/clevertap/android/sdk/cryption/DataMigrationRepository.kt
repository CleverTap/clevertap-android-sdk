package com.clevertap.android.sdk.cryption

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.RestrictTo
import androidx.core.content.edit
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.Constants.CACHED_GUIDS_KEY
import com.clevertap.android.sdk.Constants.INAPP_KEY
import com.clevertap.android.sdk.StorageHelper
import com.clevertap.android.sdk.db.DBAdapter
import com.clevertap.android.sdk.utils.CTJsonConverter
import java.io.File
import org.json.JSONObject

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal interface IDataMigrationRepository {
    fun cachedGuidJsonObject(): JSONObject

    fun cachedGuidString(): String?

    fun saveCachedGuidJson(json: String?)

    fun removeCachedGuidJson()

    fun saveCachedGuidJsonLength(length: Int)

    fun userProfilesInAccount(): Map<String, JSONObject>

    fun saveUserProfile(deviceID: String, profile: JSONObject): Long

    fun inAppDataFiles(keysToMigrate: List<String>, migrate: (String) -> String?)
}

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class DataMigrationRepository(
    private val context: Context,
    private val config: CleverTapInstanceConfig,
    private val dbAdapter: DBAdapter,
) : IDataMigrationRepository {

    override fun cachedGuidString(): String? {
        return StorageHelper.getStringFromPrefs(
            context = context,
            accountId = config.accountId,
            rawKey = CACHED_GUIDS_KEY,
            defaultValue = null,
        )
    }

    override fun cachedGuidJsonObject(): JSONObject {
        val json = cachedGuidString()
        val cachedGuidJsonObj = CTJsonConverter.toJsonObject(json, config.logger, config.accountId)
        return cachedGuidJsonObj
    }

    override fun saveCachedGuidJson(json: String?) {
        StorageHelper.putString(
            context = context,
            accountId = config.accountId,
            key = CACHED_GUIDS_KEY,
            value = json,
        )
    }

    override fun removeCachedGuidJson() {
        StorageHelper.remove(
            context,
            config.accountId,
            CACHED_GUIDS_KEY,
        )
    }

    override fun saveCachedGuidJsonLength(length: Int) {
        StorageHelper.putInt(
            context = context,
            accountId = config.accountId,
            key = Constants.CACHED_GUIDS_LENGTH_KEY,
            value = length,
        )
    }

    override fun userProfilesInAccount(): Map<String, JSONObject> {
        return dbAdapter.fetchUserProfilesByAccountId(config.accountId)
    }

    override fun saveUserProfile(deviceID: String, profile: JSONObject): Long {
        return dbAdapter.storeUserProfile(config.accountId, deviceID, profile)
    }

    override fun inAppDataFiles(
        keysToMigrate: List<String>,
        migrate: (String) -> String?,
    ) {
        File(context.applicationInfo.dataDir, "shared_prefs")
            .listFiles { _, name ->
                // Check StoreProvider.constructStorePreferenceName() to check how the name is constructed
                name.startsWith(INAPP_KEY) && name.endsWith("${config.accountId}.xml")
            }
            ?.map { file ->
                val prefName = file.nameWithoutExtension
                context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
            }
            ?.forEach { sp -> migrateKeys(sp = sp, keysToMigrate = keysToMigrate, migrate = migrate) }
    }

    private fun migrateKeys(sp: SharedPreferences, keysToMigrate: List<String>, migrate: (String) -> String?) {
        keysToMigrate.forEach { key -> migrateKey(sp = sp, key = key, migrate = migrate) }
    }

    private fun migrateKey(sp: SharedPreferences, key: String, migrate: (String) -> String?) {
        sp.getString(key, null)?.let { data ->
            val encryptedData = migrate(data)
            sp.edit { putString(key, encryptedData) }
        }
    }
}
