# The benchmark starts these activities by class name, so R8 must not rename them.
-keep class com.clevertap.perf.host.MainActivity
-keep class com.clevertap.perf.host.ApiScenarioActivity

# WorkManager creates its Room database (WorkDatabase_Impl) by reflection. With AGP 9.1.1 / R8 and
# WorkManager 2.10.2, R8 removes that constructor unless a rule keeps it, and the app crashes at
# launch with "NoSuchMethodException: androidx.work.impl.WorkDatabase_Impl.<init>".
# The CleverTap SDK ships this exact rule in its consumer rules, so the previous and candidate
# builds already have it. The noSdk build needs it too, otherwise our baseline is a crashing app.
-keep class * extends androidx.room.RoomDatabase { void <init>(); }

# TEST-ONLY planted regression (src/plant/Planted.java, candidateSlow build). Its loop result is
# written to a field nobody reads, so R8 would delete the whole loop as dead code and the
# "planted regression" check would silently measure nothing. Keeping the class and its members
# forces R8 to keep the loop. In other builds Planted.work() is an empty no-op.
-keep class com.clevertap.perf.host.Planted { *; }
