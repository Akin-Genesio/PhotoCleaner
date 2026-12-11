# R8 runs on the release build. The libraries (Room, WorkManager, Glance, Coil, Media3) bring their own keep rules;
# these cover what the app itself reaches by name.

# Enums are stored in Room by name and read back with valueOf.
-keepclassmembers enum dev.photocleaner.** { *; }

# Started by name: the widget's receivers and the daily worker (also named in the manifest / WorkManager's database).
-keep class dev.photocleaner.widget.** { *; }

# Keep line numbers in crash reports.
-keepattributes SourceFile,LineNumberTable
