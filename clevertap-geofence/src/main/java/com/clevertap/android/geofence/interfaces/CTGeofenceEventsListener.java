package com.clevertap.android.geofence.interfaces;

import org.json.JSONObject;

/**
 * Callback interface to get geofence enter/exit events from OS.
 * <p>
 * Kept in Java on purpose (SDK-6395) so the 8.x bytecode shape stays the same. The parameters are
 * unannotated on purpose, so a Kotlin override compiles whether it declares them as {@code T} or
 * {@code T?}, as 8.x code could. Each {@code @param} states whether the SDK can pass {@code null}.
 * Do not convert this file to Kotlin.
 */
public interface CTGeofenceEventsListener {

    /**
     * This method will be invoked when a user enters geofence. Given below is the JSON structure
     * for the event :
     * <pre>
     * {
     *    "id" : 500043 //geofenceUniqueID,
     *    "gcId" : 1 //geofenceClusterId,
     *    "gcName" : "geofenceClusterName",
     *    "lat" : 19.229493674459807 //geofence Latitude,
     *    "lng" : 72.82329440116882 //geofence Longitude,
     *    "r" : 200 //geofenceRadiusInMeters,
     *    "triggered_lat" : 19.229493674459807 //geofenceTriggeredLatitude,
     *    "triggered_lng" : 72.82329440116882 //geofenceTriggeredLongitude
     * }
     * </pre>
     *
     * @param geofenceEnteredEventProperties {@link JSONObject} containing geofence event details;
     *                                       never null
     */
    void onGeofenceEnteredEvent(JSONObject geofenceEnteredEventProperties);

    /**
     * This method will be invoked when a user exits geofence. Given below is the JSON structure
     * for the event :
     * <pre>
     * {
     *    "id" : 500043 //geofenceUniqueID,
     *    "gcId" : 1 //geofenceClusterId,
     *    "gcName" : "geofenceClusterName",
     *    "lat" : 19.229493674459807 //geofence Latitude,
     *    "lng" : 72.82329440116882 //geofence Longitude,
     *    "r" : 200 //geofenceRadiusInMeters,
     *    "triggered_lat" : 19.229493674459807 //geofenceTriggeredLatitude,
     *    "triggered_lng" : 72.82329440116882 //geofenceTriggeredLongitude
     * }
     * </pre>
     *
     * @param geofenceExitedEventProperties {@link JSONObject} containing geofence event details;
     *                                      never null
     */
    void onGeofenceExitedEvent(JSONObject geofenceExitedEventProperties);
}
