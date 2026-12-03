package com.clevertap.demo.apisurface

import android.os.Parcel
import android.util.Log
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.displayunits.CTDisplayUnitType
import com.clevertap.android.sdk.displayunits.DisplayUnitCache
import com.clevertap.android.sdk.displayunits.DisplayUnitListener
import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnit
import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnitContent

/**
 * Compile-only coverage of the clevertap-core public API from Kotlin (SDK-6444): Native Display units, their contents
 * and types, the display unit listener and a custom display unit cache. Not called by the app.
 */
@Suppress("unused")
internal object CoreSurfaceDisplayUnitKotlin {

    private const val TAG = "CoreSurfaceDisplayUnitKt"

    /** An in-memory display unit cache, as an app that wants to own Native Display storage would provide. */
    class InMemoryDisplayUnitCache : DisplayUnitCache {

        private val units = linkedMapOf<String, CleverTapDisplayUnit>()

        override fun getAllDisplayUnits(): ArrayList<CleverTapDisplayUnit>? =
            units.values.takeIf { it.isNotEmpty() }?.let(::ArrayList)

        override fun getDisplayUnitForID(unitID: String?): CleverTapDisplayUnit? = unitID?.let(units::get)

        override fun updateDisplayUnits(displayUnits: List<CleverTapDisplayUnit>) {
            units.clear()
            displayUnits.forEach { unit -> unit.unitID?.let { units[it] = unit } }
        }

        override fun reset() = units.clear()
    }

    fun register(cleverTap: CleverTapAPI) {
        cleverTap.setDisplayUnitCache(InMemoryDisplayUnitCache())
        cleverTap.setDisplayUnitListener(
            DisplayUnitListener { units -> units.forEach { render(cleverTap, it) } },
        )
    }

    fun query(cleverTap: CleverTapAPI) {
        Log.d(TAG, "${cleverTap.getAllDisplayUnits().orEmpty().size} display units")
        cleverTap.getDisplayUnitForId("unit-1")?.let { render(cleverTap, it) }
    }

    fun render(cleverTap: CleverTapAPI, unit: CleverTapDisplayUnit) {
        val description = unit.toString()
        with(unit) {
            Log.d(
                TAG,
                "$unitID ${type?.toString() ?: "unknown"} bg=$bgColor extras=${customExtras.orEmpty()} " +
                    "json=$jsonObject wzrk=$wzrkFields error=$error $description",
            )
        }
        val unitId = unit.unitID ?: return
        cleverTap.pushDisplayUnitViewedEventForID(unitId)
        unit.contents.orEmpty().forEachIndexed { index, content ->
            readContent(content)
            val metaData = unit.getMetaDataForContent(index)
            cleverTap.pushDisplayUnitElementViewedEventForID(unitId, metaData)
            cleverTap.pushDisplayUnitElementClickedEventForID(unitId, metaData)
        }
        cleverTap.pushDisplayUnitClickedEventForID(unitId)
    }

    fun readContent(content: CleverTapDisplayUnitContent) {
        val description = content.toString()
        with(content) {
            Log.d(
                TAG,
                "$title $titleColor $message $messageColor $icon $media $posterUrl $actionUrl $contentType " +
                    "error=$error meta=${metaData.orEmpty()} $description",
            )
            when {
                mediaIsImage() || mediaIsGIF() -> Log.d(TAG, "image")
                mediaIsVideo() || mediaIsAudio() -> Log.d(TAG, "streamable")
            }
        }
    }

    fun parcels(unit: CleverTapDisplayUnit, content: CleverTapDisplayUnitContent) {
        val parcel = Parcel.obtain()
        try {
            unit.writeToParcel(parcel, unit.describeContents())
            content.writeToParcel(parcel, content.describeContents())
            parcel.setDataPosition(0)
            val unitCopy = CleverTapDisplayUnit.CREATOR.createFromParcel(parcel)
            val contentCopy = CleverTapDisplayUnitContent.CREATOR.createFromParcel(parcel)
            Log.d(TAG, "${unitCopy.unitID} ${contentCopy.title}")
        } finally {
            parcel.recycle()
        }
    }

    fun types() {
        CTDisplayUnitType.entries.forEach { type ->
            val wireName = type.toString()
            Log.d(TAG, "${type.name} -> $wireName")
        }
        val all =
            listOf(
                CTDisplayUnitType.SIMPLE,
                CTDisplayUnitType.SIMPLE_WITH_IMAGE,
                CTDisplayUnitType.CAROUSEL,
                CTDisplayUnitType.CAROUSEL_WITH_IMAGE,
                CTDisplayUnitType.MESSAGE_WITH_ICON,
                CTDisplayUnitType.CUSTOM_KEY_VALUE,
            )
        Log.d(TAG, "${CTDisplayUnitType.values().size} ${CTDisplayUnitType.valueOf("CAROUSEL")} ${all.size}")
    }
}
