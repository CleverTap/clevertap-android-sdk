package com.clevertap.android.sdk.inapp.store.preference

import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.cryption.CryptHandler
import com.clevertap.android.sdk.inapp.store.preference.InAppStore.Companion.PREFS_DELAYED_INAPP_KEY_CS
import com.clevertap.android.sdk.store.preference.ICTPreference
import com.clevertap.android.sdk.toList
import io.mockk.*
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*

class InAppStoreTest {

    private lateinit var ctPreference: ICTPreference
    private lateinit var cryptHandler: CryptHandler
    private lateinit var inAppStore: InAppStore

    @Before
    fun setUp() {
        ctPreference = mockk(relaxed = true)
        cryptHandler = mockk(relaxed = true)
        inAppStore = InAppStore(ctPreference, cryptHandler)
    }

    @Test
    fun `storeClientSideInApps writes encrypted JSONArray to ctPreference`() {
        // Arrange
        val clientSideInApps = JSONArray("[{\"id\":1},{\"id\":2}]").toList<JSONObject>()
        every { cryptHandler.encrypt(any()) } returns "encryptedString"
        every { ctPreference.writeString(any(), any()) } just Runs

        // Act
        inAppStore.storeClientSideInApps(clientSideInApps.toList())

        // Assert
        assertEquals(clientSideInApps.toString(), inAppStore.readClientSideInApps().toString())
        verify { ctPreference.writeString(Constants.PREFS_INAPP_KEY_CS, "encryptedString") }
    }

    @Test
    fun `readClientSideInApps returns decrypted JSONArray from ctPreference`() {
        // Arrange
        val csInAppsEncrypted = "encryptedString"
        val decryptedClientSideInApps = JSONArray("[{\"id\":3},{\"id\":4}]").toList<JSONObject>()
        every { ctPreference.readString(Constants.PREFS_INAPP_KEY_CS, any()) } returns csInAppsEncrypted
        every { cryptHandler.decrypt(csInAppsEncrypted) } returns decryptedClientSideInApps.toString()

        // Act
        val result = inAppStore.readClientSideInApps()

        // Assert
        assertEquals(decryptedClientSideInApps.toString(), result.toString())
    }

    @Test
    fun `readClientSideInApps returns empty JSONArray when ctPreference returns null encrypted string`() {
        // Arrange
        val csInAppsEncrypted = null
        every { ctPreference.readString(Constants.PREFS_INAPP_KEY_CS, any()) } returns csInAppsEncrypted

        // Act
        val result = inAppStore.readClientSideInApps()

        // Assert
        assertEquals(JSONArray().toList(), result)
    }

    @Test
    fun `readClientSideInApps returns empty JSONArray when ctPreference does not contain PREFS_INAPP_KEY_CS`() {
        // Arrange
        val csInAppsEncrypted = ""
        every { ctPreference.readString(Constants.PREFS_INAPP_KEY_CS, any()) } returns csInAppsEncrypted

        // Act
        val result = inAppStore.readClientSideInApps()

        // Assert
        assertEquals(JSONArray().toList(), result)
    }

    @Test
    fun `readClientSideInApps returns empty JSONArray when decryption fails`() {
        // Arrange
        val csInAppsEncrypted = "encryptedString"
        val csInAppsDecrypted = null
        every { ctPreference.readString(Constants.PREFS_INAPP_KEY_CS, any()) } returns csInAppsEncrypted
        every { cryptHandler.decrypt(csInAppsEncrypted) } returns csInAppsDecrypted

        // Act
        val result = inAppStore.readClientSideInApps()

        // Assert
        assertEquals(JSONArray().toList(), result)
    }

    @Test
    fun `storeServerSideInAppsMetaData writes JSONArray to ctPreference`() {
        // Arrange
        val serverSideInAppsMetaData = JSONArray("[{\"id\":5},{\"id\":6}]")
        every { ctPreference.writeString(any(), any()) } just Runs

        // Act
        inAppStore.storeServerSideInAppsMetaData(serverSideInAppsMetaData.toList())

        // Assert
        verify { ctPreference.writeString(Constants.PREFS_INAPP_KEY_SS, "[{\"id\":5},{\"id\":6}]") }
    }

    @Test
    fun `storeServerSideInAppsMetaData updates cache for immediate read without hitting preference`() {
        // Arrange
        val serverSideInAppsMetaData = JSONArray("[{\"id\":5},{\"id\":6}]").toList<JSONObject>()
        every { ctPreference.writeString(any(), any()) } just Runs

        // Act
        inAppStore.storeServerSideInAppsMetaData(serverSideInAppsMetaData)
        val result = inAppStore.readServerSideInAppsMetaData()

        // Assert - Should return cached data without reading from preference
        assertEquals(serverSideInAppsMetaData.toString(), result.toString())
        // Verify preference read is NOT called since cache is populated by store
        verify(exactly = 0) { ctPreference.readString(Constants.PREFS_INAPP_KEY_SS, any()) }
    }

    @Test
    fun `storeEvaluatedServerSideInAppIds writes JSONObject to ctPreference`() {
        // Arrange
        val evaluatedServerSideInAppIds =
            JSONArray().apply {
                put(100000)
                put(1000002)
                put(100000001)
            }
        every { ctPreference.writeString(any(), any()) } just Runs

        // Act
        inAppStore.storeEvaluatedServerSideInAppIds(evaluatedServerSideInAppIds)

        // Assert
        verify { ctPreference.writeString(Constants.PREFS_EVALUATED_INAPP_KEY_SS, "[100000,1000002,100000001]") }
    }

    @Test
    fun `storeSuppressedClientSideInAppIds writes JSONObject to ctPreference`() {

        val evaluatedServerSideInAppIds =
            JSONArray().apply {
                put(
                    JSONObject().apply { put(Constants.NOTIFICATION_ID_TAG, "id1") },
                )
                put(
                    JSONObject().apply { put(Constants.NOTIFICATION_ID_TAG, "id2") },
                )
            }
        every { ctPreference.writeString(any(), any()) } just Runs

        // Act
        inAppStore.storeSuppressedClientSideInAppIds(evaluatedServerSideInAppIds)

        // Assert
        verify {
            ctPreference.writeString(Constants.PREFS_SUPPRESSED_INAPP_KEY_CS, evaluatedServerSideInAppIds.toString())
        }
    }

    @Test
    fun `readServerSideInAppsMetaData returns JSONArray from ctPreference`() {
        // Arrange
        val ssInAppsMetaData = JSONArray("[{\"id\":7},{\"id\":8}]").toList<JSONObject>()
        every { ctPreference.readString(Constants.PREFS_INAPP_KEY_SS, any()) } returns ssInAppsMetaData.toString()

        // Act
        val result = inAppStore.readServerSideInAppsMetaData()

        // Assert
        assertEquals(ssInAppsMetaData.toString(), result.toString())
    }

    @Test
    fun `readServerSideInAppsMetaData returns empty JSONArray when ctPreference returns null`() {
        // Arrange
        val ssInAppsMetaData = null
        every { ctPreference.readString(Constants.PREFS_INAPP_KEY_SS, any()) } returns ssInAppsMetaData

        // Act
        val result = inAppStore.readServerSideInAppsMetaData()

        // Assert
        assertEquals(JSONArray().toList(), result)
    }

    @Test
    fun `readServerSideInAppsMetaData returns empty JSONArray when ctPreference does not contain PREFS_INAPP_KEY_SS`() {
        // Arrange
        val ssInAppsMetaData = ""
        every { ctPreference.readString(Constants.PREFS_INAPP_KEY_SS, any()) } returns ssInAppsMetaData

        // Act
        val result = inAppStore.readServerSideInAppsMetaData()

        // Assert
        assertEquals(JSONArray().toList(), result)
    }

    @Test
    fun `readServerSideInAppsMetaData returns JSONArray from ctPreference when cache is empty`() {
        // Arrange
        val ssInAppsMetaData = JSONArray("[{\"id\":7},{\"id\":8}]").toList<JSONObject>()
        every { ctPreference.readString(Constants.PREFS_INAPP_KEY_SS, any()) } returns ssInAppsMetaData.toString()

        // Act
        val result = inAppStore.readServerSideInAppsMetaData()

        // Assert
        assertEquals(ssInAppsMetaData.toString(), result.toString())
        verify(exactly = 1) { ctPreference.readString(Constants.PREFS_INAPP_KEY_SS, any()) }
    }

    @Test
    fun `readServerSideInAppsMetaData uses cache on subsequent calls`() {
        // Arrange
        val ssInAppsMetaData = "[{\"id\":7},{\"id\":8}]"
        every { ctPreference.readString(Constants.PREFS_INAPP_KEY_SS, any()) } returns ssInAppsMetaData

        // Act - First call reads from preference and caches
        val result1 = inAppStore.readServerSideInAppsMetaData()
        // Second call should use cache
        val result2 = inAppStore.readServerSideInAppsMetaData()

        // Assert
        assertEquals(result1.toString(), result2.toString())
        // Verify preference is read only once (cache is used for second call)
        verify(exactly = 1) { ctPreference.readString(Constants.PREFS_INAPP_KEY_SS, any()) }
    }

    @Test
    fun `readServerSideInAppsMetaData returns empty list when JSON parsing fails`() {
        // Arrange
        every { ctPreference.readString(Constants.PREFS_INAPP_KEY_SS, any()) } returns "invalid json {"

        // Act
        val result = inAppStore.readServerSideInAppsMetaData()

        // Assert
        assertEquals(emptyList<JSONObject>(), result)
    }

    @Test
    fun `storeServerSideInApps writes encrypted JSONArray to ctPreference`() {
        // Arrange
        val serverSideInApps = JSONArray("[{\"id\":9},{\"id\":10}]").toList<JSONObject>()
        every { cryptHandler.encrypt(any()) } returns "encryptedString"
        every { ctPreference.writeString(any(), any()) } just Runs

        // Act
        inAppStore.storeServerSideInApps(serverSideInApps.toList())

        // Assert
        assertEquals(serverSideInApps.toString(), inAppStore.readServerSideInApps().toString())
        verify { ctPreference.writeString(Constants.INAPP_KEY, "encryptedString") }
    }

    @Test
    fun `readServerSideInApps returns decrypted JSONArray from ctPreference`() {
        // Arrange
        val ssEncryptedInApps = "encryptedString"
        val decryptedServerSideInApps = JSONArray("[{\"id\":11},{\"id\":12}]").toList<JSONObject>()
        every { ctPreference.readString(any(), any()) } returns ssEncryptedInApps
        every { cryptHandler.decrypt(any()) } returns decryptedServerSideInApps.toString()

        // Act
        val result = inAppStore.readServerSideInApps()

        // Assert
        assertEquals(decryptedServerSideInApps.toString(), result.toString())
    }

    @Test
    fun `readServerSideInApps returns empty JSONArray when ctPreference returns null encrypted string`() {
        // Arrange
        val ssEncryptedInApps = null
        every { ctPreference.readString(Constants.INAPP_KEY, any()) } returns ssEncryptedInApps

        // Act
        val result = inAppStore.readServerSideInApps()

        // Assert
        assertEquals(JSONArray().toList(), result)
    }

    @Test
    fun `readServerSideInApps returns empty JSONArray when ctPreference does not contain INAPP_KEY`() {
        // Arrange
        val ssEncryptedInApps = ""
        every { ctPreference.readString(Constants.INAPP_KEY, any()) } returns ssEncryptedInApps

        // Act
        val result = inAppStore.readServerSideInApps()

        // Assert
        assertEquals(JSONArray().toList(), result)
    }

    @Test
    fun `removeServerSideInApps removes the stored queue and empties the cache`() {
        every { cryptHandler.encrypt(any()) } returns "encryptedString"
        inAppStore.storeServerSideInApps(listOf(JSONObject().put("id", 1)))

        inAppStore.removeServerSideInApps()

        verify { ctPreference.remove(Constants.INAPP_KEY) }
        assertEquals(emptyList(), inAppStore.readServerSideInApps())
    }

    @Test
    fun `serverSideInAppsStoredLength returns the stored string length without decrypting`() {
        every { ctPreference.readString(Constants.INAPP_KEY, any()) } returns "encryptedString"

        assertEquals("encryptedString".length, inAppStore.serverSideInAppsStoredLength())
        verify(exactly = 0) { cryptHandler.decrypt(any()) }
    }

    @Test
    fun `serverSideInAppsStoredLength returns 0 when nothing is stored`() {
        every { ctPreference.readString(Constants.INAPP_KEY, any()) } returns null

        assertEquals(0, inAppStore.serverSideInAppsStoredLength())
    }

    @Test
    fun `readServerSideInApps returns empty JSONArray when decryption fails`() {
        // Arrange
        val ssEncryptedInApps = "encryptedString"
        val ssDecryptedInApps = null
        every { ctPreference.readString(Constants.INAPP_KEY, any()) } returns ssEncryptedInApps
        every { cryptHandler.decrypt(ssEncryptedInApps) } returns ssDecryptedInApps

        // Act
        val result = inAppStore.readServerSideInApps()

        // Assert
        assertEquals(JSONArray().toList(), result)
    }

    @Test
    fun `mode change to CLIENT_SIDE_MODE removes server-side In-App messages metadata`() {
        // Arrange
        inAppStore.mode = InAppStore.CLIENT_SIDE_MODE

        // Assert
        verify { ctPreference.remove(Constants.PREFS_INAPP_KEY_SS) }
        verify { ctPreference.remove(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS) }
        verify(exactly = 0) { ctPreference.remove(Constants.PREFS_INAPP_KEY_CS) }
        assertEquals(InAppStore.CLIENT_SIDE_MODE, inAppStore.mode)
    }

    @Test
    fun `mode change to SERVER_SIDE_MODE removes client-side In-App messages`() {
        // Arrange
        inAppStore.mode = InAppStore.SERVER_SIDE_MODE

        // Assert
        verify { ctPreference.remove(Constants.PREFS_INAPP_KEY_CS) }
        verify { ctPreference.remove(PREFS_DELAYED_INAPP_KEY_CS) }
        verify(exactly = 0) { ctPreference.remove(Constants.PREFS_INAPP_KEY_SS) }
        assertEquals(InAppStore.SERVER_SIDE_MODE, inAppStore.mode)
    }

    @Test
    fun `mode change to NO_MODE removes both client-side and server-side In-App messages`() {
        // Arrange
        inAppStore.mode = InAppStore.NO_MODE

        // Assert
        verify { ctPreference.remove(Constants.PREFS_INAPP_KEY_CS) }
        verify { ctPreference.remove(Constants.PREFS_INAPP_KEY_SS) }
        verify { ctPreference.remove(PREFS_DELAYED_INAPP_KEY_CS) }
        verify { ctPreference.remove(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS) }
        assertEquals(InAppStore.NO_MODE, inAppStore.mode)
    }

    @Test
    fun `when mode is same remove for client-side and server-side does not invoke`() {
        // Act
        // first time mode set
        inAppStore.mode = InAppStore.SERVER_SIDE_MODE

        // when same mode set second time
        inAppStore.mode = InAppStore.SERVER_SIDE_MODE

        // Assert
        // gets called when first time mode set
        verify(exactly = 1) { ctPreference.remove(Constants.PREFS_INAPP_KEY_CS) }
        // both times doesn't get invoked
        verify(exactly = 0) { ctPreference.remove(Constants.PREFS_INAPP_KEY_SS) }
        assertEquals(InAppStore.SERVER_SIDE_MODE, inAppStore.mode)
    }

    @Test
    fun `onChangeUser updates preference name in ctPreference`() {
        // Arrange
        val newPrefName = "${Constants.INAPP_KEY}:deviceId123:accountId456"
        every { ctPreference.changePreferenceName(any()) } just Runs

        // Act
        inAppStore.onChangeUser("deviceId123", "accountId456")

        // Assert
        verify { ctPreference.changePreferenceName(newPrefName) }
    }

    @Test
    fun `readEvaluatedServerSideInAppIds returns data correctly from current format`() {
        // Arrange
        val savedData = "[100000,1000002,100000001]"
        every { ctPreference.readString(any(), any()) } returns savedData
        val expectedData = JSONArray(savedData)

        // Act
        val data: JSONArray = inAppStore.readEvaluatedServerSideInAppIds()

        assertEquals(expectedData.toString(), data.toString())
    }

    @Test
    fun `readEvaluatedServerSideInAppIds returns data correctly from older format pre 70501 SDK version`() {
        // Arrange - legacy data
        val savedData =
            """
            {"profile": [100000, 1000002, 100000001],"raised": [200000, 2000002, 200000001]}
            """
                .trimIndent()
        every { ctPreference.readString(any(), any()) } returns savedData
        val expectedData =
            JSONArray().apply {
                put(200000)
                put(2000002)
                put(200000001)
                put(100000)
                put(1000002)
                put(100000001)
            }

        // Act
        val data: JSONArray = inAppStore.readEvaluatedServerSideInAppIds()

        assertEquals(expectedData.toString(), data.toString())
    }

    @Test
    fun `readSuppressedClientSideInAppIds returns data correctly from current format`() {
        // Arrange
        val savedData =
            """
            [{"wzrk_id":"id1"}, {"wzrk_id":"id2"}]
            """
                .trimIndent()
        every { ctPreference.readString(any(), any()) } returns savedData

        val expectedData =
            JSONArray().apply {
                put(
                    JSONObject().apply { put(Constants.NOTIFICATION_ID_TAG, "id1") },
                )
                put(
                    JSONObject().apply { put(Constants.NOTIFICATION_ID_TAG, "id2") },
                )
            }

        // Act
        val data: JSONArray = inAppStore.readSuppressedClientSideInAppIds()

        assertEquals(expectedData.toString(), data.toString())
    }

    @Test
    fun `readSuppressedClientSideInAppIds returns data correctly from older format pre 70501 SDK version`() {
        // Arrange
        val savedData =
            """
            {"profile":[{"wzrk_id":"id1"}, {"wzrk_id":"id2"}],"raised":[{"wzrk_id":"id3"}]}
            """
                .trimIndent()
        every { ctPreference.readString(any(), any()) } returns savedData

        val expectedData =
            JSONArray().apply {
                put(
                    JSONObject().apply { put(Constants.NOTIFICATION_ID_TAG, "id3") },
                )
                put(
                    JSONObject().apply { put(Constants.NOTIFICATION_ID_TAG, "id1") },
                )
                put(
                    JSONObject().apply { put(Constants.NOTIFICATION_ID_TAG, "id2") },
                )
            }

        // Act
        val data: JSONArray = inAppStore.readSuppressedClientSideInAppIds()

        assertEquals(expectedData.toString(), data.toString())
    }

    // ==================== EMPTY CLIENT SIDE LISTS ARE REMOVED FROM DISK ====================

    /**
     * A preference backed by a map, and a crypt handler that can be switched to fail. It shows what really reaches the
     * disk, and a second store on the same fixture stands for a process restart.
     */
    private class FakeDisk {
        val values = mutableMapOf<String, String>()
        var encryptionWorks = true
        val ctPreference: ICTPreference = mockk(relaxed = true)
        val cryptHandler: CryptHandler = mockk(relaxed = true)

        init {
            every { ctPreference.writeString(any(), any()) } answers
                {
                    values[firstArg<String>()] = secondArg<String>()
                }
            every { ctPreference.readString(any(), any()) } answers
                {
                    values[firstArg<String>()] ?: secondArg<String>()
                }
            every { ctPreference.remove(any()) } answers
                {
                    values.remove(firstArg<String>())
                    Unit
                }
            every { cryptHandler.encrypt(any()) } answers
                {
                    if (encryptionWorks) "enc(${firstArg<String>()})" else null
                }
            every { cryptHandler.decrypt(any()) } answers { firstArg<String>().removePrefix("enc(").removeSuffix(")") }
        }

        fun newStore() = InAppStore(ctPreference, cryptHandler)
    }

    private fun storedIds(list: List<JSONObject>) = list.map { it.optString("ti") }

    private val immediateKey = Constants.PREFS_INAPP_KEY_CS
    private val delayedKey = PREFS_DELAYED_INAPP_KEY_CS

    @Test
    fun `an empty immediate list removes the saved list and is not encrypted`() {
        val disk = FakeDisk()
        val store = disk.newStore()
        store.storeClientSideInApps(listOf(csInApp(1)))
        assertTrue(disk.values.containsKey(immediateKey))

        store.storeClientSideInApps(emptyList())

        assertFalse(disk.values.containsKey(immediateKey))
        // Only the first, non empty list was encrypted
        verify(exactly = 1) { disk.cryptHandler.encrypt(any()) }
        assertEquals(emptyList(), store.readClientSideInApps())
    }

    @Test
    fun `an empty delayed list removes the saved list and is not encrypted`() {
        val disk = FakeDisk()
        val store = disk.newStore()
        store.storeClientSideDelayedInApps(listOf(csInApp(1)))
        assertTrue(disk.values.containsKey(delayedKey))

        store.storeClientSideDelayedInApps(emptyList())

        assertFalse(disk.values.containsKey(delayedKey))
        verify(exactly = 1) { disk.cryptHandler.encrypt(any()) }
        assertEquals(emptyList(), store.readClientSideDelayedInApps())
    }

    @Test
    fun `an empty immediate list is cleared on disk even when encryption fails`() {
        val disk = FakeDisk()
        disk.newStore().storeClientSideInApps(listOf(csInApp(1)))
        disk.encryptionWorks = false

        disk.newStore().storeClientSideInApps(emptyList())

        // A restart reads the disk, and the ended campaign must not come back
        assertFalse(disk.values.containsKey(immediateKey))
        assertEquals(emptyList(), disk.newStore().readClientSideInApps())
    }

    @Test
    fun `an empty delayed list is cleared on disk even when encryption fails`() {
        val disk = FakeDisk()
        disk.newStore().storeClientSideDelayedInApps(listOf(csInApp(1)))
        disk.encryptionWorks = false

        disk.newStore().storeClientSideDelayedInApps(emptyList())

        assertFalse(disk.values.containsKey(delayedKey))
        assertEquals(emptyList(), disk.newStore().readClientSideDelayedInApps())
    }

    @Test
    fun `both lists empty at the same time remove both saved lists`() {
        val disk = FakeDisk()
        val store = disk.newStore()
        store.storeClientSideInApps(listOf(csInApp(1)))
        store.storeClientSideDelayedInApps(listOf(csInApp(2)))

        store.storeClientSideInApps(emptyList())
        store.storeClientSideDelayedInApps(emptyList())

        assertEquals(emptySet(), disk.values.keys)
        val reopened = disk.newStore()
        assertEquals(emptyList(), reopened.readClientSideInApps())
        assertEquals(emptyList(), reopened.readClientSideDelayedInApps())
    }

    @Test
    fun `emptying the immediate list leaves the delayed list on disk`() {
        val disk = FakeDisk()
        val store = disk.newStore()
        store.storeClientSideInApps(listOf(csInApp(1)))
        store.storeClientSideDelayedInApps(listOf(csInApp(2)))

        store.storeClientSideInApps(emptyList())

        assertFalse(disk.values.containsKey(immediateKey))
        assertTrue(disk.values.containsKey(delayedKey))
        val reopened = disk.newStore()
        assertEquals(emptyList(), reopened.readClientSideInApps())
        assertEquals(listOf("2"), storedIds(reopened.readClientSideDelayedInApps()))
    }

    @Test
    fun `emptying the delayed list leaves the immediate list on disk`() {
        val disk = FakeDisk()
        val store = disk.newStore()
        store.storeClientSideInApps(listOf(csInApp(1)))
        store.storeClientSideDelayedInApps(listOf(csInApp(2)))

        store.storeClientSideDelayedInApps(emptyList())

        assertTrue(disk.values.containsKey(immediateKey))
        assertFalse(disk.values.containsKey(delayedKey))
        val reopened = disk.newStore()
        assertEquals(listOf("1"), storedIds(reopened.readClientSideInApps()))
        assertEquals(emptyList(), reopened.readClientSideDelayedInApps())
    }

    @Test
    fun `emptying the client side lists does not touch other saved data`() {
        val disk = FakeDisk()
        disk.values[Constants.PREFS_INAPP_KEY_SS] = "server side meta"
        disk.values["some_other_key"] = "keep"
        val store = disk.newStore()
        store.storeClientSideInApps(listOf(csInApp(1)))
        store.storeClientSideDelayedInApps(listOf(csInApp(2)))

        store.storeClientSideInApps(emptyList())
        store.storeClientSideDelayedInApps(emptyList())

        assertEquals(setOf(Constants.PREFS_INAPP_KEY_SS, "some_other_key"), disk.values.keys)
        assertEquals("keep", disk.values["some_other_key"])
        verify(exactly = 0) { disk.ctPreference.remove(Constants.PREFS_INAPP_KEY_SS) }
    }

    @Test
    fun `a non empty list is still encrypted and written and nothing is removed`() {
        val disk = FakeDisk()
        val store = disk.newStore()

        store.storeClientSideInApps(listOf(csInApp(1), csInApp(2)))
        store.storeClientSideDelayedInApps(listOf(csInApp(3)))

        verify(exactly = 1) { disk.ctPreference.writeString(immediateKey, any()) }
        verify(exactly = 1) { disk.ctPreference.writeString(delayedKey, any()) }
        verify(exactly = 0) { disk.ctPreference.remove(any()) }
        assertTrue(disk.values.getValue(immediateKey).startsWith("enc("))
        val reopened = disk.newStore()
        assertEquals(listOf("1", "2"), storedIds(reopened.readClientSideInApps()))
        assertEquals(listOf("3"), storedIds(reopened.readClientSideDelayedInApps()))
    }

    @Test
    fun `a list that follows an empty list is saved again`() {
        val disk = FakeDisk()
        val store = disk.newStore()
        store.storeClientSideInApps(listOf(csInApp(1)))
        store.storeClientSideInApps(emptyList())
        assertFalse(disk.values.containsKey(immediateKey))

        store.storeClientSideInApps(listOf(csInApp(2)))

        assertTrue(disk.values.containsKey(immediateKey))
        assertEquals(listOf("2"), storedIds(disk.newStore().readClientSideInApps()))
    }

    @Test
    fun `a list that follows an empty list is saved when encryption works again`() {
        val disk = FakeDisk()
        disk.newStore().storeClientSideInApps(listOf(csInApp(1)))
        disk.encryptionWorks = false
        disk.newStore().storeClientSideInApps(emptyList())
        disk.encryptionWorks = true

        disk.newStore().storeClientSideInApps(listOf(csInApp(2)))

        assertEquals(listOf("2"), storedIds(disk.newStore().readClientSideInApps()))
    }

    @Test
    fun `storing an empty list when nothing is saved is harmless`() {
        val disk = FakeDisk()
        val store = disk.newStore()

        store.storeClientSideInApps(emptyList())
        store.storeClientSideDelayedInApps(emptyList())
        store.storeClientSideInApps(emptyList())

        assertEquals(emptyMap(), disk.values)
        assertEquals(emptyList(), store.readClientSideInApps())
        assertEquals(emptyList(), store.readClientSideDelayedInApps())
        verify(exactly = 0) { disk.cryptHandler.encrypt(any()) }
    }

    @Test
    fun `an empty list is read from memory without reading the disk`() {
        val disk = FakeDisk()
        val store = disk.newStore()

        store.storeClientSideInApps(emptyList())
        store.readClientSideInApps()

        verify(exactly = 0) { disk.ctPreference.readString(immediateKey, any()) }
    }

    @Test
    fun `a fresh store reads an empty list when the key is missing on disk`() {
        val disk = FakeDisk()

        val store = disk.newStore()

        assertEquals(emptyList(), store.readClientSideInApps())
        assertEquals(emptyList(), store.readClientSideDelayedInApps())
    }

    @Test
    fun `removing every campaign by id removes the saved lists from disk`() {
        val disk = FakeDisk()
        val store = disk.newStore()
        store.storeClientSideInApps(listOf(csInApp(1), csInApp(2)))
        store.storeClientSideDelayedInApps(listOf(csInApp(3)))

        store.removeClientSideInAppsByIds(setOf("1", "2", "3"))

        assertEquals(emptySet(), disk.values.keys)
        val reopened = disk.newStore()
        assertEquals(emptyList(), reopened.readClientSideInApps())
        assertEquals(emptyList(), reopened.readClientSideDelayedInApps())
    }

    @Test
    fun `removing every campaign by id is persisted even when encryption fails`() {
        val disk = FakeDisk()
        val store = disk.newStore()
        store.storeClientSideInApps(listOf(csInApp(1)))
        store.storeClientSideDelayedInApps(listOf(csInApp(2)))
        disk.encryptionWorks = false

        store.removeClientSideInAppsByIds(setOf("1", "2"))

        assertEquals(emptySet(), disk.values.keys)
        val reopened = disk.newStore()
        assertEquals(emptyList(), reopened.readClientSideInApps())
        assertEquals(emptyList(), reopened.readClientSideDelayedInApps())
    }

    @Test
    fun `removing some campaigns by id saves the remaining campaigns encrypted`() {
        val disk = FakeDisk()
        val store = disk.newStore()
        store.storeClientSideInApps(listOf(csInApp(1), csInApp(2)))

        store.removeClientSideInAppsByIds(setOf("1"))

        assertTrue(disk.values.containsKey(immediateKey))
        assertEquals(listOf("2"), storedIds(disk.newStore().readClientSideInApps()))
    }

    @Test
    fun `removing ids that are not saved leaves the disk as it was`() {
        val disk = FakeDisk()
        val store = disk.newStore()
        store.storeClientSideInApps(listOf(csInApp(1)))
        store.storeClientSideDelayedInApps(listOf(csInApp(2)))
        val before = disk.values.toMap()

        store.removeClientSideInAppsByIds(setOf("999"))

        assertEquals(before, disk.values)
    }

    // ==================== REMOVE CLIENT SIDE IN-APPS BY ID TESTS ====================

    private fun csInApp(id: Any) = JSONObject("{\"ti\":$id}")

    @Test
    fun `removeClientSideInAppsByIds removes only the given campaigns from the immediate list`() {
        every { cryptHandler.encrypt(any()) } returns "encryptedString"
        inAppStore.storeClientSideInApps(listOf(csInApp(1), csInApp(2), csInApp(3)))
        inAppStore.storeClientSideDelayedInApps(emptyList())

        inAppStore.removeClientSideInAppsByIds(setOf("2"))

        assertEquals(listOf("1", "3"), inAppStore.readClientSideInApps().map { it.optString("ti") })
    }

    @Test
    fun `removeClientSideInAppsByIds removes the given campaigns from the delayed list too`() {
        every { cryptHandler.encrypt(any()) } returns "encryptedString"
        inAppStore.storeClientSideInApps(emptyList())
        inAppStore.storeClientSideDelayedInApps(listOf(csInApp(10), csInApp(11)))

        inAppStore.removeClientSideInAppsByIds(setOf("10"))

        assertEquals(listOf("11"), inAppStore.readClientSideDelayedInApps().map { it.optString("ti") })
    }

    @Test
    fun `removeClientSideInAppsByIds matches a numeric ti with a string id`() {
        // The server sends ti as a number, and the stale ids are read as strings by the SDK.
        every { cryptHandler.encrypt(any()) } returns "encryptedString"
        inAppStore.storeClientSideInApps(listOf(csInApp(1796024206)))
        inAppStore.storeClientSideDelayedInApps(emptyList())

        inAppStore.removeClientSideInAppsByIds(setOf("1796024206"))

        assertEquals(emptyList(), inAppStore.readClientSideInApps())
    }

    @Test
    fun `removeClientSideInAppsByIds does not write when no stored campaign matches`() {
        every { cryptHandler.encrypt(any()) } returns "encryptedString"
        inAppStore.storeClientSideInApps(listOf(csInApp(1)))
        inAppStore.storeClientSideDelayedInApps(listOf(csInApp(2)))

        inAppStore.removeClientSideInAppsByIds(setOf("999"))

        // Only the two initial writes, nothing after the removal
        verify(exactly = 1) { ctPreference.writeString(Constants.PREFS_INAPP_KEY_CS, any()) }
        verify(exactly = 1) { ctPreference.writeString(PREFS_DELAYED_INAPP_KEY_CS, any()) }
    }

    @Test
    fun `removeClientSideInAppsByIds with no ids does nothing`() {
        inAppStore.removeClientSideInAppsByIds(emptySet())

        verify(exactly = 0) { ctPreference.readString(any(), any()) }
        verify(exactly = 0) { ctPreference.writeString(any(), any()) }
    }

    // ==================== DELAYED CLIENT SIDE IN-APPS TESTS ====================

    @Test
    fun `storeClientSideDelayedInApps writes encrypted JSONArray to ctPreference`() {
        // Arrange
        val clientSideDelayedInApps = JSONArray("[{\"id\":1},{\"id\":2}]").toList<JSONObject>()
        every { cryptHandler.encrypt(any()) } returns "encryptedString"
        every { ctPreference.writeString(any(), any()) } just Runs

        // Act
        inAppStore.storeClientSideDelayedInApps(clientSideDelayedInApps.toList())

        // Assert
        assertEquals(clientSideDelayedInApps.toString(), inAppStore.readClientSideDelayedInApps().toString())
        verify { ctPreference.writeString(PREFS_DELAYED_INAPP_KEY_CS, "encryptedString") }
    }

    @Test
    fun `readClientSideDelayedInApps returns decrypted JSONArray from ctPreference`() {
        // Arrange
        val csDelayedInAppsEncrypted = "encryptedString"
        val decryptedClientSideDelayedInApps = JSONArray("[{\"id\":3},{\"id\":4}]").toList<JSONObject>()
        every { ctPreference.readString(PREFS_DELAYED_INAPP_KEY_CS, any()) } returns csDelayedInAppsEncrypted
        every { cryptHandler.decrypt(csDelayedInAppsEncrypted) } returns decryptedClientSideDelayedInApps.toString()

        // Act
        val result = inAppStore.readClientSideDelayedInApps()

        // Assert
        assertEquals(decryptedClientSideDelayedInApps.toString(), result.toString())
    }

    @Test
    fun `readClientSideDelayedInApps returns empty JSONArray when ctPreference returns null encrypted string`() {
        // Arrange
        val csDelayedInAppsEncrypted = null
        every { ctPreference.readString(PREFS_DELAYED_INAPP_KEY_CS, any()) } returns csDelayedInAppsEncrypted

        // Act
        val result = inAppStore.readClientSideDelayedInApps()

        // Assert
        assertEquals(JSONArray().toString(), result.toString())
    }

    @Test
    fun `readClientSideDelayedInApps returns empty JSONArray when ctPreference does not contain PREFS_DELAYED_INAPP_KEY_CS`() {
        // Arrange
        val csDelayedInAppsEncrypted = ""
        every { ctPreference.readString(PREFS_DELAYED_INAPP_KEY_CS, any()) } returns csDelayedInAppsEncrypted

        // Act
        val result = inAppStore.readClientSideDelayedInApps()

        // Assert
        assertEquals(JSONArray().toString(), result.toString())
    }

    @Test
    fun `readClientSideDelayedInApps returns empty JSONArray when decryption fails`() {
        // Arrange
        val csDelayedInAppsEncrypted = "encryptedString"
        val csDelayedInAppsDecrypted = null
        every { ctPreference.readString(PREFS_DELAYED_INAPP_KEY_CS, any()) } returns csDelayedInAppsEncrypted
        every { cryptHandler.decrypt(csDelayedInAppsEncrypted) } returns csDelayedInAppsDecrypted

        // Act
        val result = inAppStore.readClientSideDelayedInApps()

        // Assert
        assertEquals(JSONArray().toString(), result.toString())
    }

    @Test
    fun `mode change to SERVER_SIDE_MODE also removes delayed client-side in-apps`() {
        // Arrange - Store delayed in-apps first
        val delayedInApps = JSONArray().put(JSONObject().put("ti", "delayed1"))
        every { cryptHandler.encrypt(any()) } returns "encrypted"
        every { ctPreference.writeString(any(), any()) } just Runs
        inAppStore.storeClientSideDelayedInApps(delayedInApps.toList())

        // Act
        inAppStore.mode = InAppStore.SERVER_SIDE_MODE

        // Assert
        verify { ctPreference.remove(Constants.PREFS_INAPP_KEY_CS) }
        verify { ctPreference.remove(PREFS_DELAYED_INAPP_KEY_CS) }
    }

    @Test
    fun `mode change to NO_MODE also removes delayed client-side in-apps`() {
        // Arrange - Store delayed in-apps first
        val delayedInApps = JSONArray().put(JSONObject().put("ti", "delayed1"))
        every { cryptHandler.encrypt(any()) } returns "encrypted"
        every { ctPreference.writeString(any(), any()) } just Runs
        inAppStore.storeClientSideDelayedInApps(delayedInApps.toList())

        // Act
        inAppStore.mode = InAppStore.NO_MODE

        // Assert
        verify { ctPreference.remove(Constants.PREFS_INAPP_KEY_CS) }
        verify { ctPreference.remove(Constants.PREFS_INAPP_KEY_SS) }
        verify { ctPreference.remove(PREFS_DELAYED_INAPP_KEY_CS) }
    }

    // ==================== SERVER-SIDE IN-ACTION METADATA TESTS ====================

    @Test
    fun `storeServerSideInActionMetaData writes JSONArray to ctPreference`() {
        // Arrange
        val serverSideInActionMetaData =
            JSONArray("[{\"id\":100,\"inactionDuration\":60},{\"id\":101,\"inactionDuration\":120}]")
        every { ctPreference.writeString(any(), any()) } just Runs

        // Act
        inAppStore.storeServerSideInActionMetaData(serverSideInActionMetaData.toList<JSONObject>())

        // Assert
        verify {
            ctPreference.writeString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, serverSideInActionMetaData.toString())
        }
    }

    @Test
    fun `storeServerSideInActionMetaData writes empty JSONArray to ctPreference`() {
        // Arrange
        val serverSideInActionMetaData = emptyList<JSONObject>()
        every { ctPreference.writeString(any(), any()) } just Runs

        // Act
        inAppStore.storeServerSideInActionMetaData(serverSideInActionMetaData)

        // Assert
        verify { ctPreference.writeString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, "[]") }
    }

    @Test
    fun `readServerSideInActionMetaData returns JSONArray from ctPreference`() {
        // Arrange
        val ssInActionMetaData =
            JSONArray("[{\"id\":200,\"inactionDuration\":60},{\"id\":201,\"inactionDuration\":120}]")
                .toList<JSONObject>()
        every { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) } returns
            ssInActionMetaData.toString()

        // Act
        val result = inAppStore.readServerSideInActionMetaData()

        // Assert
        assertEquals(ssInActionMetaData.toString(), result.toString())
    }

    @Test
    fun `readServerSideInActionMetaData returns empty list when ctPreference returns null`() {
        // Arrange
        every { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) } returns null

        // Act
        val result = inAppStore.readServerSideInActionMetaData()

        // Assert
        assertEquals(emptyList(), result)
    }

    @Test
    fun `readServerSideInActionMetaData returns empty list when ctPreference returns empty string`() {
        // Arrange
        every { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) } returns ""

        // Act
        val result = inAppStore.readServerSideInActionMetaData()

        // Assert
        assertEquals(emptyList(), result)
    }

    @Test
    fun `readServerSideInActionMetaData returns empty list when ctPreference returns blank string`() {
        // Arrange
        every { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) } returns "   "

        // Act
        val result = inAppStore.readServerSideInActionMetaData()

        // Assert
        assertEquals(emptyList(), result)
    }

    @Test
    fun `readServerSideInActionMetaData returns empty list when JSON parsing fails`() {
        // Arrange
        every { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) } returns "invalid json {"

        // Act
        val result = inAppStore.readServerSideInActionMetaData()

        // Assert
        assertEquals(emptyList(), result)
    }

    @Test
    fun `readServerSideInActionMetaData uses cache on subsequent calls`() {
        // Arrange
        val ssInActionMetaData = "[{\"id\":300,\"inactionDuration\":60}]"
        every { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) } returns ssInActionMetaData

        // Act - First call reads from preference
        val result1 = inAppStore.readServerSideInActionMetaData()
        // Second call should use cache
        val result2 = inAppStore.readServerSideInActionMetaData()

        // Assert
        assertEquals(result1.toString(), result2.toString())
        // Verify preference is read only once (cache is used)
        verify(exactly = 1) { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) }
    }

    @Test
    fun `storeServerSideInActionMetaData updates cache for immediate read`() {
        // Arrange
        val serverSideInActionMetaData = JSONArray("[{\"id\":400,\"inactionDuration\":60}]").toList<JSONObject>()
        every { ctPreference.writeString(any(), any()) } just Runs

        // Act
        inAppStore.storeServerSideInActionMetaData(serverSideInActionMetaData)
        val result = inAppStore.readServerSideInActionMetaData()

        // Assert - Should return cached data without reading from preference
        assertEquals(serverSideInActionMetaData.toString(), result.toString())
        // Verify preference read is not called since cache is populated by store
        verify(exactly = 0) { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) }
    }

    @Test
    fun `mode change to CLIENT_SIDE_MODE removes server-side in-action metadata`() {
        // Arrange & Act
        inAppStore.mode = InAppStore.CLIENT_SIDE_MODE

        // Assert
        verify { ctPreference.remove(Constants.PREFS_INAPP_KEY_SS) }
        verify { ctPreference.remove(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS) }
        verify(exactly = 0) { ctPreference.remove(Constants.PREFS_INAPP_KEY_CS) }
        verify(exactly = 0) { ctPreference.remove(PREFS_DELAYED_INAPP_KEY_CS) }
    }

    @Test
    fun `mode change to SERVER_SIDE_MODE does not remove server-side in-action metadata`() {
        // Arrange & Act
        inAppStore.mode = InAppStore.SERVER_SIDE_MODE

        // Assert
        verify { ctPreference.remove(Constants.PREFS_INAPP_KEY_CS) }
        verify { ctPreference.remove(PREFS_DELAYED_INAPP_KEY_CS) }
        verify(exactly = 0) { ctPreference.remove(Constants.PREFS_INAPP_KEY_SS) }
        verify(exactly = 0) { ctPreference.remove(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS) }
    }

    @Test
    fun `mode change to NO_MODE removes server-side in-action metadata`() {
        // Arrange & Act
        inAppStore.mode = InAppStore.NO_MODE

        // Assert
        verify { ctPreference.remove(Constants.PREFS_INAPP_KEY_CS) }
        verify { ctPreference.remove(Constants.PREFS_INAPP_KEY_SS) }
        verify { ctPreference.remove(PREFS_DELAYED_INAPP_KEY_CS) }
        verify { ctPreference.remove(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS) }
    }

    @Test
    fun `mode change to CLIENT_SIDE_MODE clears in-action cache`() {
        // Arrange - Store in-action data first
        val inActionData = JSONArray("[{\"id\":500,\"inactionDuration\":60}]").toList<JSONObject>()
        every { ctPreference.writeString(any(), any()) } just Runs
        inAppStore.storeServerSideInActionMetaData(inActionData)

        // Verify cache is populated
        assertEquals(inActionData.toString(), inAppStore.readServerSideInActionMetaData().toString())

        // Act - Change mode to CS
        inAppStore.mode = InAppStore.CLIENT_SIDE_MODE

        // Now read should go to preference (cache cleared)
        every { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) } returns "[]"
        val result = inAppStore.readServerSideInActionMetaData()

        // Assert - Cache was cleared, so it should read from preference
        verify { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) }
        assertEquals(emptyList<JSONObject>(), result)
    }

    @Test
    fun `mode change to NO_MODE clears in-action cache`() {
        // Arrange - Store in-action data first
        val inActionData = JSONArray("[{\"id\":600,\"inactionDuration\":60}]").toList<JSONObject>()
        every { ctPreference.writeString(any(), any()) } just Runs
        inAppStore.storeServerSideInActionMetaData(inActionData)

        // Verify cache is populated
        assertEquals(inActionData.toString(), inAppStore.readServerSideInActionMetaData().toString())

        // Act - Change mode to NO_MODE
        inAppStore.mode = InAppStore.NO_MODE

        // Now read should go to preference (cache cleared)
        every { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) } returns "[]"
        val result = inAppStore.readServerSideInActionMetaData()

        // Assert - Cache was cleared, so it should read from preference
        verify { ctPreference.readString(InAppStore.PREFS_INACTION_INAPP_META_KEY_SS, any()) }
        assertEquals(emptyList<JSONObject>(), result)
    }

    @Test
    fun `a stale removal waits for a client side save in progress so memory and disk match`() {
        // A fake disk in a map. The first write of the saved list is held back, like a slow disk.
        val disk = java.util.concurrent.ConcurrentHashMap<String, String>()
        val firstWriteStarted = java.util.concurrent.CountDownLatch(1)
        val releaseFirstWrite = java.util.concurrent.CountDownLatch(1)
        val firstWrite = java.util.concurrent.atomic.AtomicBoolean(true)
        val pref = mockk<ICTPreference>(relaxed = true)
        every { pref.writeString(any(), any()) } answers
            {
                if (firstArg<String>() == Constants.PREFS_INAPP_KEY_CS && firstWrite.getAndSet(false)) {
                    firstWriteStarted.countDown()
                    releaseFirstWrite.await()
                }
                disk[firstArg()] = secondArg()
            }
        every { pref.readString(any(), any()) } answers { disk[firstArg()] ?: secondArg() }
        every { pref.remove(any()) } answers { disk.remove(firstArg<String>()) }
        val crypt = mockk<CryptHandler>(relaxed = true)
        every { crypt.encrypt(any()) } answers { firstArg() }
        every { crypt.decrypt(any()) } answers { firstArg() }
        val store = InAppStore(pref, crypt)

        val saver = Thread { store.storeClientSideInApps(listOf(JSONObject("""{"ti":222}"""))) }
        saver.start()
        assertTrue(firstWriteStarted.await(5, java.util.concurrent.TimeUnit.SECONDS))
        // The save has set the memory and is still writing the disk. A stale removal arrives now.
        val remover = Thread { store.removeClientSideInAppsByIds(setOf("222")) }
        remover.start()
        Thread.sleep(300)
        releaseFirstWrite.countDown()
        saver.join(5000)
        remover.join(5000)

        val afterRestart = InAppStore(pref, crypt).readClientSideInApps().map { it.optString("ti") }
        assertEquals(
            store.readClientSideInApps().map { it.optString("ti") },
            afterRestart,
            "memory and disk must agree",
        )
        assertEquals(emptyList<String>(), afterRestart, "the stale campaign must not come back after a restart")
    }

    @Test
    fun `a failed encryption on a non empty client side save removes the old saved list`() {
        val disk = java.util.concurrent.ConcurrentHashMap<String, String>()
        val pref = mockk<ICTPreference>(relaxed = true)
        every { pref.writeString(any(), any()) } answers { disk[firstArg()] = secondArg() }
        every { pref.readString(any(), any()) } answers { disk[firstArg()] ?: secondArg() }
        every { pref.remove(any()) } answers { disk.remove(firstArg<String>()) }
        val crypt = mockk<CryptHandler>(relaxed = true)
        every { crypt.decrypt(any()) } answers { firstArg() }
        // The first save works, the second one fails once.
        val calls = java.util.concurrent.atomic.AtomicInteger()
        every { crypt.encrypt(any()) } answers { if (calls.getAndIncrement() == 1) null else firstArg<String>() }
        val store = InAppStore(pref, crypt)

        store.storeClientSideInApps(listOf(JSONObject("""{"ti":111}"""), JSONObject("""{"ti":222}""")))
        assertTrue(disk.containsKey(Constants.PREFS_INAPP_KEY_CS))

        // 222 ends, the list is saved again without it, and the encryption fails.
        store.storeClientSideInApps(listOf(JSONObject("""{"ti":111}""")))

        assertFalse(disk.containsKey(Constants.PREFS_INAPP_KEY_CS), "the old list must not stay on disk")
        assertEquals(listOf("111"), store.readClientSideInApps().map { it.optString("ti") })
        val afterRestart = InAppStore(pref, crypt).readClientSideInApps().map { it.optString("ti") }
        assertEquals(emptyList<String>(), afterRestart, "the ended campaign must not come back after a restart")
    }

    @Test
    fun `a failed encryption on a non empty delayed save removes the old saved list`() {
        val disk = java.util.concurrent.ConcurrentHashMap<String, String>()
        val pref = mockk<ICTPreference>(relaxed = true)
        every { pref.writeString(any(), any()) } answers { disk[firstArg()] = secondArg() }
        every { pref.readString(any(), any()) } answers { disk[firstArg()] ?: secondArg() }
        every { pref.remove(any()) } answers { disk.remove(firstArg<String>()) }
        val crypt = mockk<CryptHandler>(relaxed = true)
        every { crypt.decrypt(any()) } answers { firstArg() }
        val calls = java.util.concurrent.atomic.AtomicInteger()
        every { crypt.encrypt(any()) } answers { if (calls.getAndIncrement() == 1) null else firstArg<String>() }
        val store = InAppStore(pref, crypt)

        store.storeClientSideDelayedInApps(listOf(JSONObject("""{"ti":111}"""), JSONObject("""{"ti":222}""")))
        store.storeClientSideDelayedInApps(listOf(JSONObject("""{"ti":111}""")))

        assertFalse(disk.containsKey(PREFS_DELAYED_INAPP_KEY_CS), "the old list must not stay on disk")
        val afterRestart = InAppStore(pref, crypt).readClientSideDelayedInApps().map { it.optString("ti") }
        assertEquals(emptyList<String>(), afterRestart, "the ended campaign must not come back after a restart")
    }
}
