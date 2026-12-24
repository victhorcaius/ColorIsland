# ColorIsland

# Keep DataStore Preferences serializer/keys
-keep class androidx.datastore.preferences.core.** { *; }

# Keep ActivityOptions and setLaunchWindowingMode
-keep class android.app.ActivityOptions {
    public void setLaunchWindowingMode(int);
    public void setPendingIntentBackgroundActivityStartMode(int);
}

# Started by name from the debugging shell (helper/HelperClient.kt)
-keep class com.victhorcaius.colorisland.helper.HelperMain { public static void main(java.lang.String[]); }
