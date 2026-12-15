# Release shrinking (R8). The libraries below bring their own consumer rules where they need them;
# these cover what they do not.

# The Onyx SDK finds its device classes, and the firmware's methods behind them, by name.
-keep class com.onyx.** { *; }
-dontwarn com.onyx.**

# Calls hidden framework methods by name.
-keep class org.lsposed.hiddenapibypass.** { *; }

# Optional compressors and Java-only classes the archive libraries name but Android never loads.
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.objectweb.asm.**
-dontwarn javax.annotation.**
-dontwarn java.lang.management.**

# TLS providers, logging back ends and annotations that OkHttp, slf4j and Joda-Time (brought in by
# the Onyx SDK) look for only when they are on the class path.
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.slf4j.impl.**
-dontwarn org.joda.convert.**

# Stack traces in crash reports keep their line numbers.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ONNX Runtime's native library looks its Java classes up by name.
-keep class ai.onnxruntime.** { *; }
