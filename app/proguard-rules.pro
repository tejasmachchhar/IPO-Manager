# IPO Manager — R8 / ProGuard rules for release builds.
# Most keeps are supplied by AndroidX consumer rules (Room, WorkManager,
# Compose, DataStore). Add only app-specific keeps here.

# Application class referenced from AndroidManifest.
-keep class com.ipomanager.app.IpoManagerApp { *; }

# WorkManager instantiates workers by class name via reflection.
-keep class com.ipomanager.app.platform.BackupWorker { <init>(...); *; }

# Keep enum names used for persisted Room values and workbook labels.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
