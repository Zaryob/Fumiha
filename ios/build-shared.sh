#!/bin/sh
set -eu
cd "$SRCROOT/.."

# Xcode started from Finder does not inherit the shell's JAVA_HOME.
if [ -z "${JAVA_HOME:-}" ]; then
    if [ -x /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home/bin/java ]; then
        export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
    else
        JAVA_HOME=$(/usr/libexec/java_home -v 17)
        export JAVA_HOME
    fi
fi

exec ./gradlew --console=plain -Dorg.gradle.jvmargs="-Xmx4g -Dfile.encoding=UTF-8" :shared:embedAndSignAppleFrameworkForXcode
