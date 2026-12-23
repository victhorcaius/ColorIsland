# ColorIsland

# Keep DataStore Preferences serializer/keys
-keep class androidx.datastore.preferences.core.** { *; }

# Keep ActivityOptions and setLaunchWindowingMode
-keep class android.app.ActivityOptions {
    public void setLaunchWindowingMode(int);
    public void setPendingIntentBackgroundActivityStartMode(int);
}

# LSPosed loads the module by name (assets/xposed_init) and calls it through the Xposed API
-keep class com.victhorcaius.colorisland.xposed.** { *; }
-dontwarn de.robv.android.xposed.**
