# For CleverTap SDK's
-keep class com.clevertap.android.sdk.pushnotification.fcm.FcmPushProvider{*;}
-keep class com.google.firebase.messaging.FirebaseMessagingService{*;}
-keep class com.clevertap.android.sdk.pushnotification.CTNotificationIntentService{*;}
-keep class androidx.media3.exoplayer.ExoPlayer{*;}
-keep class androidx.media3.exoplayer.hls.HlsMediaSource{*;}
-keep class androidx.media3.ui.PlayerView{*;}
-keep class com.google.android.gms.ads.identifier.AdvertisingIdClient{*;}
# DeviceInfo reads isLimitAdTrackingEnabled() and getId() on AdvertisingIdClient.Info by name (SDK-6447).
-keep class com.google.android.gms.ads.identifier.AdvertisingIdClient$Info{*;}
-keep class com.google.android.gms.common.GooglePlayServicesUtil{*;}
-keep class com.google.android.play.core.review.ReviewManagerFactory{*;}
-keepnames class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
# Optional dependencies: an app may not include them, and R8 then reports their classes as missing. One line per class, as listed by R8 (missing_rules.txt).
# Glide (inbox images)
-dontwarn com.bumptech.glide.Glide
-dontwarn com.bumptech.glide.RequestBuilder
-dontwarn com.bumptech.glide.RequestManager
-dontwarn com.bumptech.glide.load.DataSource
-dontwarn com.bumptech.glide.load.engine.GlideException
-dontwarn com.bumptech.glide.request.BaseRequestOptions
-dontwarn com.bumptech.glide.request.RequestListener
-dontwarn com.bumptech.glide.request.RequestOptions
-dontwarn com.bumptech.glide.request.target.Target
-dontwarn com.bumptech.glide.request.target.ViewTarget
# Media3 (video)
-dontwarn androidx.media3.common.AudioAttributes
-dontwarn androidx.media3.common.DeviceInfo
-dontwarn androidx.media3.common.MediaItem
-dontwarn androidx.media3.common.MediaMetadata
-dontwarn androidx.media3.common.Metadata
-dontwarn androidx.media3.common.PlaybackException
-dontwarn androidx.media3.common.PlaybackParameters
-dontwarn androidx.media3.common.Player
-dontwarn androidx.media3.common.Player$Commands
-dontwarn androidx.media3.common.Player$Events
-dontwarn androidx.media3.common.Player$Listener
-dontwarn androidx.media3.common.Player$PositionInfo
-dontwarn androidx.media3.common.Timeline
-dontwarn androidx.media3.common.TrackSelectionParameters
-dontwarn androidx.media3.common.Tracks
-dontwarn androidx.media3.common.VideoSize
-dontwarn androidx.media3.common.text.CueGroup
-dontwarn androidx.media3.common.util.UnstableApi
-dontwarn androidx.media3.common.util.Util
-dontwarn androidx.media3.datasource.DataSource$Factory
-dontwarn androidx.media3.datasource.DefaultDataSource$Factory
-dontwarn androidx.media3.datasource.DefaultHttpDataSource$Factory
-dontwarn androidx.media3.datasource.HttpDataSource$HttpDataSourceException
-dontwarn androidx.media3.datasource.HttpDataSource$InvalidResponseCodeException
-dontwarn androidx.media3.datasource.TransferListener
-dontwarn androidx.media3.exoplayer.DefaultLoadControl
-dontwarn androidx.media3.exoplayer.DefaultLoadControl$Builder
-dontwarn androidx.media3.exoplayer.ExoPlayer
-dontwarn androidx.media3.exoplayer.ExoPlayer$Builder
-dontwarn androidx.media3.exoplayer.LoadControl
-dontwarn androidx.media3.exoplayer.source.DefaultMediaSourceFactory
-dontwarn androidx.media3.exoplayer.source.MediaSource$Factory
-dontwarn androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection$Factory
-dontwarn androidx.media3.exoplayer.trackselection.DefaultTrackSelector
-dontwarn androidx.media3.exoplayer.trackselection.ExoTrackSelection$Factory
-dontwarn androidx.media3.exoplayer.trackselection.TrackSelector
-dontwarn androidx.media3.exoplayer.upstream.BandwidthMeter
-dontwarn androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
-dontwarn androidx.media3.exoplayer.upstream.DefaultBandwidthMeter$Builder
-dontwarn androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
-dontwarn androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
-dontwarn androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy$LoadErrorInfo
-dontwarn androidx.media3.ui.PlayerView
-dontwarn androidx.media3.ui.PlayerView$FullscreenButtonClickListener
-dontwarn androidx.media3.ui.R$drawable
# Firebase Messaging
-dontwarn com.google.firebase.FirebaseApp
-dontwarn com.google.firebase.FirebaseOptions
-dontwarn com.google.firebase.messaging.FirebaseMessaging
-dontwarn com.google.firebase.messaging.FirebaseMessagingService
-dontwarn com.google.firebase.messaging.RemoteMessage
# Play Services (GooglePlayServicesUtil check, Tasks)
-dontwarn com.google.android.gms.common.GoogleApiAvailabilityLight
-dontwarn com.google.android.gms.tasks.OnCompleteListener
-dontwarn com.google.android.gms.tasks.Task
# Play Store Review
-dontwarn com.google.android.play.core.review.ReviewInfo
-dontwarn com.google.android.play.core.review.ReviewManager
-dontwarn com.google.android.play.core.review.ReviewManagerFactory
# Material (inbox tabs)
-dontwarn com.google.android.material.tabs.TabLayout
-dontwarn com.google.android.material.tabs.TabLayout$TabLayoutOnPageChangeListener
-keepattributes Exceptions,InnerClasses,Signature,Deprecated,
                SourceFile,LineNumberTable,*Annotation*,EnclosingMethod
# WorkManager 2.10.x brings Room 2.6.1, whose rule keeps RoomDatabase subclasses but not their constructor. R8 in AGP 9 removes it and the app crashes at start (SDK-6284).
-keep class * extends androidx.room.RoomDatabase { void <init>(); }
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
