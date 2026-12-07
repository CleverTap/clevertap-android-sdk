package com.clevertap.android.sdk

import android.os.Bundle
import androidx.annotation.RestrictTo
import org.json.JSONException
import org.json.JSONObject

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object AnalyticsManagerBundler {

    @Throws(JSONException::class)
    @JvmStatic
    fun wzrkBundleToJson(root: Bundle): JSONObject {
        val fields = JSONObject()
        for (s in root.keySet()) {
            val o = root[s]
            if (o is Bundle) {
                putAll(target = fields, source = wzrkBundleToJson(o))
            } else if (s.startsWith(Constants.WZRK_PREFIX)) {
                fields.put(s, root[s])
            }
        }

        return fields
    }

    @Throws(JSONException::class)
    private fun putAll(target: JSONObject, source: JSONObject) {
        val keys = source.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            target.put(k, source[k])
        }
    }

    @JvmStatic
    fun notificationViewedJson(root: JSONObject): JSONObject {
        val event = JSONObject()
        try {
            event.put("evtName", Constants.NOTIFICATION_VIEWED_EVENT_NAME)
            event.put("evtData", root)
        } catch (ignored: Throwable) {
            // no-op
        }
        return event
    }

    @JvmStatic
    fun notificationClickedJson(root: JSONObject): JSONObject {
        val event = JSONObject()
        try {
            event.put("evtName", Constants.NOTIFICATION_CLICKED_EVENT_NAME)
            event.put("evtData", root)
        } catch (ignored: Throwable) {
            // no-op
        }
        return event
    }

    /**
     * Builds the single "Live Activity" lifecycle event (mirrors iOS `recordLiveActivityEventNamed`). evtData is the
     * wzrk payload plus a `state` field ("Started"/"Updated"/"Ended"/"Dismissed").
     */
    @JvmStatic
    fun liveUpdateEventJson(root: JSONObject, state: String): JSONObject {
        val event = JSONObject()
        try {
            root.put(Constants.LIVE_UPDATE_STATE_KEY, state)
            event.put("evtName", Constants.LIVE_UPDATE_EVENT_NAME)
            event.put("evtData", root)
        } catch (ignored: Throwable) {
            // no-op
        }
        return event
    }
}
