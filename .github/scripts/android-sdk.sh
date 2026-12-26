#!/bin/bash
# Installs the Android platform the build compiles against when the runner's SDK lacks it. Keep PLATFORM the same as
# android-compileSdk and android-compileSdkMinor in gradle/libs.versions.toml.
set -euo pipefail

PLATFORM=android-37.1

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[ -n "$sdk" ] || { echo "::error::Neither ANDROID_HOME nor ANDROID_SDK_ROOT is set."; exit 1; }

if [ -f "$sdk/platforms/$PLATFORM/android.jar" ]; then
  echo "$PLATFORM is installed."
  exit 0
fi

sdkmanager="$sdk/cmdline-tools/latest/bin/sdkmanager"
[ -x "$sdkmanager" ] || sdkmanager="$(command -v sdkmanager || true)"
[ -n "$sdkmanager" ] || { echo "::error::No sdkmanager under $sdk to install $PLATFORM."; exit 1; }

echo "Installing platforms;$PLATFORM into $sdk"
"$sdkmanager" --sdk_root="$sdk" --install "platforms;$PLATFORM" > /dev/null
[ -f "$sdk/platforms/$PLATFORM/android.jar" ] || { echo "::error::sdkmanager did not install $PLATFORM."; exit 1; }
