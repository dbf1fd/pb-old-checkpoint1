# PBStealthGecko-marcro release rules.
# GeckoView is called reflectively from a few places (delegates built at runtime),
# so keep its public surface and our own delegate/bridge classes.
-keep class org.mozilla.geckoview.** { *; }
-keep class com.yorur.pbstealthgecko.marcro.MainActivity { *; }
-keep class com.yorur.pbstealthgecko.marcro.Bridge { *; }
-keep class com.yorur.pbstealthgecko.marcro.AssetVault { *; }
-keep class com.yorur.pbstealthgecko.marcro.GuardPolicyClient { *; }
-keep class com.yorur.pbstealthgecko.marcro.LicenseClient { *; }
-keep class com.yorur.pbstealthgecko.marcro.BuildConfig { *; }

# Log calls are compiled out of release builds (PBS_* tags must not exist).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static boolean isLoggable(java.lang.String, int);
}

-repackageclasses ''
-allowaccessmodification
-optimizationpasses 5
-printmapping build/mapping.txt