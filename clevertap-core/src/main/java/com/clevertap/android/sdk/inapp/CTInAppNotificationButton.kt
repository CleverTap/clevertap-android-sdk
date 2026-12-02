package com.clevertap.android.sdk.inapp

import android.os.Parcel
import android.os.Parcelable
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.inapp.CTInAppAction.CREATOR.createFromJson
import org.json.JSONObject

/** A button of an in-app notification, as listed in [CTInAppNotification.buttons]. */
public class CTInAppNotificationButton : Parcelable {

    /** The button label; an empty string if none was set. */
    public val text: String

    internal val backgroundColor: String

    internal val borderColor: String

    internal val borderRadius: String

    internal val textColor: String

    @JvmField() internal val action: CTInAppAction?

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal constructor(jsonObject: JSONObject) {
        text = jsonObject.optString(Constants.KEY_TEXT)
        textColor = jsonObject.optString(Constants.KEY_COLOR, Constants.BLUE)
        backgroundColor = jsonObject.optString(Constants.KEY_BG, Constants.WHITE)
        borderColor = jsonObject.optString(Constants.KEY_BORDER, Constants.WHITE)
        borderRadius = jsonObject.optString(Constants.KEY_RADIUS)
        action = createFromJson(jsonObject.optJSONObject(Constants.KEY_ACTIONS))
    }

    private constructor(parcel: Parcel) {
        text = parcel.readString().orEmpty()
        textColor = parcel.readString() ?: Constants.BLUE
        backgroundColor = parcel.readString() ?: Constants.WHITE
        borderColor = parcel.readString() ?: Constants.WHITE
        borderRadius = parcel.readString().orEmpty()
        action = parcel.readParcelable<CTInAppAction?>(CTInAppAction::class.java.getClassLoader())
    }

    /**
     * Returns the custom key-value pairs of the button's action.
     *
     * @return the key-value pairs, or `null` if the button has no action or its action carries none. May be empty when
     *   the payload's pairs all have empty values.
     */
    public fun getKeyValues(): Map<String, String>? {
        return action?.keyValues
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeString(text)
        dest.writeString(textColor)
        dest.writeString(backgroundColor)
        dest.writeString(borderColor)
        dest.writeString(borderRadius)
        dest.writeParcelable(action, flags)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (javaClass != other?.javaClass) {
            return false
        }

        other as CTInAppNotificationButton

        if (backgroundColor != other.backgroundColor) {
            return false
        }
        if (borderColor != other.borderColor) {
            return false
        }
        if (borderRadius != other.borderRadius) {
            return false
        }
        if (text != other.text) {
            return false
        }
        if (textColor != other.textColor) {
            return false
        }
        if (action != other.action) {
            return false
        }

        return true
    }

    override fun hashCode(): Int {
        var result = backgroundColor.hashCode()
        result = 31 * result + borderColor.hashCode()
        result = 31 * result + borderRadius.hashCode()
        result = 31 * result + text.hashCode()
        result = 31 * result + textColor.hashCode()
        result = 31 * result + (action?.hashCode() ?: 0)
        return result
    }

    public companion object {

        /** [Parcelable.Creator] that restores a [CTInAppNotificationButton] from a [Parcel]. */
        @JvmField
        public val CREATOR: Parcelable.Creator<CTInAppNotificationButton> =
            object : Parcelable.Creator<CTInAppNotificationButton> {
                override fun createFromParcel(parcel: Parcel): CTInAppNotificationButton {
                    return CTInAppNotificationButton(parcel)
                }

                override fun newArray(size: Int): Array<CTInAppNotificationButton?> {
                    return arrayOfNulls<CTInAppNotificationButton>(size)
                }
            }
    }
}
