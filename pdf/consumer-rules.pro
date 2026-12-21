# Release shrinking (R8) for the modules that build on this one.

# PDFium holds its Java classes and calls their methods from native code by name.
-keep class io.legere.pdfiumandroid.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
