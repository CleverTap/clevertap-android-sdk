# For CleverTap SDK's
# The SDK looks these classes up by name (Class.forName). R8 cannot see that use, so keep the class and its name.
# Members are not kept. -keepnames would keep the name but still allow R8 to remove the class.
-keep class com.google.firebase.messaging.FirebaseMessagingService
-keep class com.clevertap.android.sdk.pushnotification.CTNotificationIntentService
-keep class androidx.media3.exoplayer.ExoPlayer
-keep class androidx.media3.exoplayer.hls.HlsMediaSource
-keep class androidx.media3.ui.PlayerView
-keep class com.google.android.gms.common.GooglePlayServicesUtil
-keep class com.google.android.play.core.review.ReviewManagerFactory
# PushProviders creates the provider with getConstructor(listener, context, config).
-keep class com.clevertap.android.sdk.pushnotification.fcm.FcmPushProvider {
    <init>(com.clevertap.android.sdk.pushnotification.CTPushProviderListener, android.content.Context, com.clevertap.android.sdk.CleverTapInstanceConfig);
}
# DeviceInfo calls getAdvertisingIdInfo(Context) on AdvertisingIdClient, then isLimitAdTrackingEnabled() and getId() on AdvertisingIdClient.Info by name (SDK-6447).
-keep class com.google.android.gms.ads.identifier.AdvertisingIdClient {
    *** getAdvertisingIdInfo(android.content.Context);
}
-keep class com.google.android.gms.ads.identifier.AdvertisingIdClient$Info {
    *** getId();
    *** isLimitAdTrackingEnabled();
}
-dontwarn com.clevertap.android.sdk.**
-keepattributes Exceptions,InnerClasses,Signature,Deprecated,
                SourceFile,LineNumberTable,*Annotation*,EnclosingMethod
# WorkManager 2.10.x brings Room 2.6.1, whose rule keeps RoomDatabase subclasses but not their constructor. R8 in AGP 9 removes it and the app crashes at start (SDK-6284).
-keep class * extends androidx.room.RoomDatabase { void <init>(); }
# Parcelable classes of the SDK. R8 renames classes that are not kept by name, and data saved under an old class name
# cannot be read by a later build. So keep their names (-keepnames does not stop R8 from removing unused classes).
# Also keep their CREATOR field. The default Android rules keep it, but an app may not use them.
-keepnames class com.clevertap.** implements android.os.Parcelable
# SDK-2293: InAppNotificationActivity crashed with BadParcelableException (ClassNotFoundException when unmarshalling
# androidx.fragment.app.FragmentManagerState). Keeping the names of the androidx.fragment Parcelables was the fix.
-keepnames class androidx.fragment.app.** implements android.os.Parcelable
-keepclassmembers class com.clevertap.** implements android.os.Parcelable {
    public static final ** CREATOR;
}
# SDK-6379: Product Experiences variables. Parser reads @Variable fields reflectively and uses the
# FIELD NAME as the variable name, so R8 renaming or removing them in a release build silently
# breaks variables. Keep the annotation and the names of annotated fields (the host app no longer
# needs its own keep rule for this).
-keep @interface com.clevertap.android.sdk.variables.annotations.Variable
-keepclassmembers class * {
    @com.clevertap.android.sdk.variables.annotations.Variable <fields>;
}
# SDK-6379: JavaScript bridge (CTWebInterface and any @JavascriptInterface bridge the SDK installs).
# The WebView calls these methods by name from JavaScript; R8 must not rename or remove them.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
# The annotation itself is kept by *Annotation* above.
