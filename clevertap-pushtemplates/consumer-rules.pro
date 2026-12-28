# The pt_progress Live Update renders the native Android 16 (androidx.core 1.17.0)
# NotificationCompat.ProgressStyle reflectively (see NativeProgressApi), so R8 in the host
# app must not strip or rename the exact members below. If one is missing, the lookup fails and the SDK
# silently falls back to RemoteViews even on Android 16.
-keep class androidx.core.app.NotificationCompat$ProgressStyle {
    <init>();
    *** setStyledByProgress(boolean);
    *** setProgress(int);
    *** setProgressIndeterminate(boolean);
    *** setProgressSegments(java.util.List);
    *** setProgressPoints(java.util.List);
    *** setProgressTrackerIcon(androidx.core.graphics.drawable.IconCompat);
    *** setProgressStartIcon(androidx.core.graphics.drawable.IconCompat);
    *** setProgressEndIcon(androidx.core.graphics.drawable.IconCompat);
}
-keep class androidx.core.app.NotificationCompat$ProgressStyle$Segment {
    <init>(int);
    *** setColor(int);
}
-keep class androidx.core.app.NotificationCompat$ProgressStyle$Point {
    <init>(int);
    *** setColor(int);
}
-keepclassmembers class androidx.core.app.NotificationCompat$Builder {
    *** setRequestPromotedOngoing(boolean);
    *** setShortCriticalText(java.lang.String);
}
