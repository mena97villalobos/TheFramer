#!/bin/bash
# Installs the Android platform gradle-platform 2026.12.6 compiles against (compileSdk 37.1) when the machine lacks it.
# The runner image has 37.0 (self-hosted-manager runner/Dockerfile) and GitHub's ubuntu-24.04 may lag too. Both have
# sdkmanager and accepted licences, and the SDK belongs to the job's user. Bump PLATFORM with the platform's compileSdk.
set -euo pipefail

PLATFORM=android-37.1

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[ -n "$sdk" ] || { echo "::error::Neither ANDROID_HOME nor ANDROID_SDK_ROOT is set on $RUNNER_NAME."; exit 1; }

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
