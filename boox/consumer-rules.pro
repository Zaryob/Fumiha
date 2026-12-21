# Rules for the BOOX pen and e-ink code, merged into the app's R8 run. The Onyx SDK and the
# hidden-API bridge are moved here from the app's proguard-rules.pro with the code that needs them.

# The Onyx SDK finds its device classes, and the firmware's methods behind them, by name.
-keep class com.onyx.** { *; }
-dontwarn com.onyx.**

# Calls hidden framework methods by name.
-keep class org.lsposed.hiddenapibypass.** { *; }

# TLS providers, logging back ends and annotations that the Onyx SDK looks for only when they are
# on the class path.
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.slf4j.impl.**
-dontwarn org.joda.convert.**
