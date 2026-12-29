# Make R8 look at all SDK classes, so that it reports every missing optional class.
# This is stricter than a real app on purpose: a real app may shrink some of this code, this check does not.
-keep class com.clevertap.android.** { *; }
