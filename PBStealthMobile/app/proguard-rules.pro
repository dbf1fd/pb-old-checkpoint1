# R8 rules for YORUR5R5 Mobile release — obfuscate our code, keep GeckoView + JNI alive.

# GeckoView / Gecko: heavy reflection + JNI bindings, must not be stripped or renamed.
-keep class org.mozilla.geckoview.** { *; }
-keep class org.mozilla.gecko.** { *; }
-dontwarn org.mozilla.**

# snakeyaml (GeckoView transitive) references java.beans which doesn't exist on Android — harmless.
-dontwarn java.beans.**
-dontwarn org.yaml.snakeyaml.**

# Our app entry points referenced by the manifest / framework.
-keep class com.yurur.pbstealth.MainActivity { *; }
# Bridge implements GeckoView delegate interfaces invoked from native — keep signatures.
-keep class com.yurur.pbstealth.Bridge { *; }

# Obfuscate everything else (class/method names) to slow down decompilation.
-optimizationpasses 5
-repackageclasses ''
-allowaccessmodification
-renamesourcefileattribute PB

# Strip debug logging in release (Log.* calls removed → no PBS_BRIDGE traces to read).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}
