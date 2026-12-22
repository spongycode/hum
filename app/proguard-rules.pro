# NewPipeExtractor & Rhino (JavaScript engine used for signature deobfuscation)
-dontwarn org.mozilla.javascript.**
-keep class org.mozilla.javascript.** { *; }
-keep class org.schabi.newpipe.extractor.** { *; }

# Keep OkHttp / Coil / Media3 warnings quiet during R8 shrinking
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn java.lang.invoke.StringConcatFactory
