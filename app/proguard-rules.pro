-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.appsonlab.watchmongplayer.**$$serializer { *; }
-keepclassmembers class com.appsonlab.watchmongplayer.** { *** Companion; }


# SMB uses NTLM and MBassador dispatches events without optional Java EE expression evaluation.
-dontwarn javax.el.**
-dontwarn org.ietf.jgss.**

# The player supplies a platform SSLContext to every FTPS client. A null fallback
# requests the platform trust managers instead of Commons Net's expiry-only check.
-assumenosideeffects class org.apache.commons.net.util.TrustManagerUtils {
    public static javax.net.ssl.X509TrustManager getValidateServerCertificateTrustManager() return null;
}

# On API 26–30 ART cannot resolve android.media.metrics.LogSessionId. R8 class
# merging can turn a typed, nullable metrics field into Object and insert an
# unconditional check-cast. Keep Media3's platform guards and typed export path.
-keep,allowshrinking,allowobfuscation class androidx.media3.transformer.** { *; }

# Google Cast SDK instantiates OptionsProvider via reflection from AndroidManifest.xml.
-keep class com.appsonlab.watchmongplayer.data.cast.WatchmongCastOptionsProvider { *; }
-keep class * implements com.google.android.gms.cast.framework.OptionsProvider { *; }
