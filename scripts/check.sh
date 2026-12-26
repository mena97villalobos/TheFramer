#!/bin/bash
# The one command that checks this repository, on your machine and in CI:
#   scripts/check.sh gate   detekt and the unit tests. Run it before every push.
#   scripts/check.sh rest   what the gate leaves out: the debug APK, the unsigned release APK and Android lint.
#   scripts/check.sh full   gate, then rest. Run it before opening a pull request.
set -euo pipefail
cd "$(dirname "$0")/.."

gate() {
  ./gradlew detektAll :shared:testAndroidHostTest :androidApp:testDebugUnitTest
}

rest() {
  ./gradlew :androidApp:assembleDebug :androidApp:assembleRelease :androidApp:lintDebug
}

case "${1:-}" in
  gate) gate ;;
  rest) rest ;;
  full) gate; rest ;;
  *) echo "usage: scripts/check.sh gate|rest|full" >&2; exit 2 ;;
esac
