package com.clevertap.android.sdk.pushnotification

import androidx.annotation.RestrictTo
import java.util.Objects
import org.json.JSONException
import org.json.JSONObject

/**
 * Describes a push delivery channel: its [type], the preference key its token is stored under, the CleverTap provider
 * class and the messaging SDK class whose presence enables it.
 *
 * The two class names are nullable: wrapper SDKs build a [PushType] from maps where they may be absent.
 */
public class PushType(
    type: String,
    prefKey: String,
    className: String?,
    messagingSDKClassName: String?,
) {

    private val _ctProviderClassName: String? = className

    /** The fully qualified name of the CleverTap push provider class for this channel; `null` if not supplied. */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal val ctProviderClassName: String?
        get() = _ctProviderClassName

    private val _messagingSDKClassName: String? = messagingSDKClassName

    /**
     * The fully qualified name of a messaging SDK class whose presence on the classpath enables this channel; `null` if
     * not supplied.
     */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal val messagingSDKClassName: String?
        get() = _messagingSDKClassName

    private val _tokenPrefKey: String = prefKey

    /** The preference key under which the SDK stores this channel's push token. */
    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal val tokenPrefKey: String
        get() = _tokenPrefKey

    private val _type: String = type

    /**
     * Returns the identifier of this push channel, for example `fcm`.
     *
     * @return the push type identifier
     */
    public fun getType(): String = _type

    /** Kotlin property syntax, equivalent to [getType]. */
    public val type: String
        @JvmSynthetic @JvmName("ktGetType") inline get() = getType()

    override fun toString(): String = " [PushType:$_type] "

    // Method to convert PushType to JSONObject
    /**
     * Serialises this push type to JSON with the keys `type`, `tokenPrefKey`, `ctProviderClassName` and
     * `messagingSDKClassName` (a `null` class name leaves its key out).
     *
     * @return the JSON form, or `null` if it could not be built
     * @see fromJSONObject
     */
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal fun toJSONObject(): JSONObject? =
        try {
            JSONObject().apply {
                put("ctProviderClassName", _ctProviderClassName)
                put("messagingSDKClassName", _messagingSDKClassName)
                put("tokenPrefKey", _tokenPrefKey)
                put("type", _type)
            }
        } catch (e: JSONException) {
            null
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        return other is PushType &&
            _ctProviderClassName == other._ctProviderClassName &&
            _messagingSDKClassName == other._messagingSDKClassName &&
            _tokenPrefKey == other._tokenPrefKey &&
            _type == other._type
    }

    override fun hashCode(): Int = Objects.hash(_ctProviderClassName, _messagingSDKClassName, _tokenPrefKey, _type)

    public companion object {

        // Static method to convert JSONObject to PushType
        /**
         * Parses a push type from JSON in the form produced by [toJSONObject]. A push type with a `null` class name
         * does not round-trip, because [toJSONObject] leaves that key out.
         *
         * @param jsonObject the JSON to parse
         * @return the push type, or `null` if [jsonObject] is `null` or any of the four keys is missing
         */
        @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @JvmStatic
        internal fun fromJSONObject(jsonObject: JSONObject?): PushType? {
            jsonObject ?: return null
            return try {
                PushType(
                    type = jsonObject.getString("type"),
                    prefKey = jsonObject.getString("tokenPrefKey"),
                    className = jsonObject.getString("ctProviderClassName"),
                    messagingSDKClassName = jsonObject.getString("messagingSDKClassName"),
                )
            } catch (e: JSONException) {
                null
            }
        }
    }
}
