# Release shrinking (R8). The libraries below bring their own consumer rules where they need them;
# these cover what they do not.

# Optional compressors and Java-only classes the archive libraries name but Android never loads.
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.objectweb.asm.**
-dontwarn javax.annotation.**
-dontwarn java.lang.management.**

# Stack traces in crash reports keep their line numbers.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ONNX Runtime's native library looks its Java classes up by name.
-keep class ai.onnxruntime.** { *; }
