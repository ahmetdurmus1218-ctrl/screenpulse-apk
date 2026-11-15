#!/usr/bin/env bash
# Sets up a cloud container to build and screenshot the app without waiting for CI:
# Android SDK, the same Gradle as CI, and a Maven Central mirror (the default host
# rate-limits these containers). Needs dl.google.com allowed in the environment's network.
# Safe to run again. Then, from the repo root:
#   /opt/gradle-9.3.1/bin/gradle assembleDebug
#   /opt/gradle-9.3.1/bin/gradle testDebugUnitTest --tests '*DeviceSizeScreenshotTest*' -Proborazzi.test.record=true
set -euo pipefail
cd "$(dirname "$0")/../.."
SDK=/opt/android-sdk
CMDLINE=commandlinetools-linux-16111833_latest.zip
if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  mkdir -p "$SDK/cmdline-tools"
  curl -sSLo /tmp/cmdline.zip "https://dl.google.com/android/repository/$CMDLINE"
  unzip -q -o /tmp/cmdline.zip -d "$SDK/cmdline-tools"
  rm -rf "$SDK/cmdline-tools/latest" && mv "$SDK/cmdline-tools/cmdline-tools" "$SDK/cmdline-tools/latest"
  rm /tmp/cmdline.zip
fi
yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null 2>&1 || true
"$SDK/cmdline-tools/latest/bin/sdkmanager" "platform-tools" "platforms;android-36" >/dev/null
if [ ! -x /opt/gradle-9.3.1/bin/gradle ]; then
  curl -sSLo /tmp/gradle.zip https://services.gradle.org/distributions/gradle-9.3.1-bin.zip
  unzip -q -o /tmp/gradle.zip -d /opt && rm /tmp/gradle.zip
fi
mkdir -p ~/.gradle/init.d
cp tools/local-build/mirror.init.gradle.kts ~/.gradle/init.d/mirror.gradle.kts
[ -f local.properties ] || echo "sdk.dir=$SDK" > local.properties
[ -f .env ] || echo "GEMINI_API_KEY=unused" > .env
echo "Local build ready: /opt/gradle-9.3.1/bin/gradle"
