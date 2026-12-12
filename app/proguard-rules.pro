# WalletFlow Release R8 Keep Rules

-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*

# Preserve Room entities, DAOs, and generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# Preserve Moshi codegen adapters and enums
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep class com.example.data.backup.** { *; }

# Preserve Compose / Biometric / Widget entry points
-keep class com.example.widget.WalletFlowWidgetProvider { *; }
