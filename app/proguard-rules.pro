# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in $ANDROID_HOME/tools/proguard/proguard-android.txt

# Keep Hilt generated code from being stripped aggressively.
-keep class dagger.hilt.** { *; }
-keep class * extends androidx.room.RoomDatabase
