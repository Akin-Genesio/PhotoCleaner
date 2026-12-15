# R8 runs on the release build. The libraries (Room, WorkManager, Glance, Coil, Media3) bring their own keep rules;
# these cover what the app itself reaches by name.

# Enums are stored in Room by name and read back with valueOf.
-keepclassmembers enum dev.photocleaner.** { *; }

# Started by name: the widget's receivers and the daily worker (also named in the manifest / WorkManager's database).
-keep class dev.photocleaner.widget.** { *; }

# Keep line numbers in crash reports.
-keepattributes SourceFile,LineNumberTable

# ML Kit text recognition (Google Play Services, unbundled): its components are found by name at run time, so R8 must not
# rename or remove them; otherwise the recognizer fails with a NullPointerException in the release build only.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_bundled_common.** { *; }
-dontwarn com.google.mlkit.**
