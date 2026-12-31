## CleverTap Geofence SDK CHANGE LOG

### Version X.Y.Z (Date to be set by the release owner)
* Consumer rules now keep only the classes the SDK looks up by name, without their members.
* Removes the ProGuard section from the Geofence guide.

### Version 1.5.0 (December 3, 2026)
* Adds support for Android 17, making it compliant with Android 17 requirements. Details [here](https://developer.android.com/about/versions/17/summary)
* Updates Minimum Android SDK version to API 23 (Android 6.0)
* Removes `printStackTrace` calls and logs errors through the SDK logger.
* `CTGeofenceAPI.GEOFENCE_LOG_TAG` is now SDK-internal. It was never documented. Kotlin code that uses it no longer compiles; Java code still compiles (the constant is inlined) but lint reports `RestrictedApi`.
* `CTGeofenceAPI` and `CTGeofenceSettings` are now final. Nothing changes at runtime; tests that mock them need Mockito 5+ or the `mockito-inline` mock maker.
* Reports its version to the CleverTap Android SDK through manifest meta-data.

### Version 1.4.0 (January 7, 2025)
* Adds support for Android 15, making it compliant with Android 15 requirements. Details [here](https://developer.android.com/about/versions/15/summary)
* Updates Minimum Android SDK version to API 21 (Android 5.0)

### Version 1.3.0 (February 21, 2024)
* Supports Android 14, made it compliant with Android 14 requirements. Details [here](https://developer.android.com/about/versions/14/summary)
* Upgrades AGP to 8.2.2 for building the SDK and adds related consumer proguard rules

### Version 1.2.0 (November 1, 2022)
* Updates [play-services-location](https://developers.google.com/android/guides/releases#october_13_2022) to `v21.0.0`
* Updates [work-runtime](https://developer.android.com/jetpack/androidx/releases/work#2.7.1) to `v2.7.1`
* Targets Android 13
* Minimum Android SDK version bumped to API 19 (Android 4.4).

### Version 1.1.0 (November 2, 2021)
* Added support for Android 12 changes
* Added support for CleverTap Android SDK v4.3.0

### Version 1.0.2 (April 13, 2021)
* Added new method in `CTGeofenceSettings` - `setGeofenceNotificationResponsiveness()`
* Add support for CleverTap Android SDK v4.1.0

### Version 1.0.1 (October 1, 2020)
* Add support for CleverTap Android SDK v4.0.0

### Version 1.0.0 (September 2, 2020)
* First release of CleverTap Android Geofence SDK 🎉