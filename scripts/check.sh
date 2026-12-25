#!/bin/bash
# The one command that checks this repository, locally and in CI (ci-pipelines skill):
#   scripts/check.sh gate   detekt and the unit tests. Run before every push. CI runs it on every run.
#   scripts/check.sh rest   everything the gate leaves out: the debug APK and Android lint. CI runs it after the gate on
#                           main, on a manual run and on a pull request that changes the build.
#   scripts/check.sh full   gate, then rest. Run before a pull request leaves draft and before a tag.
# The signed release build (not minified) is not here: release.yml builds it on a tag. When the release build type
# changes, run ./gradlew :androidApp:assembleRelease -PallowDebugSignedRelease=true locally first.
set -euo pipefail
cd "$(dirname "$0")/.."

# In CI the runner is a 5 GiB container on a NAS whose memory other apps share: one Gradle JVM with a 2 GiB heap that
# exits when the run ends, the Kotlin compiler inside it, two workers. After an out-of-memory kill, lower --max-workers
# to 1 or split a run in two; do not raise the heap. Locally, gradle.properties decides.
gradle() {
  if [ "${CI:-}" = true ]; then
    ./gradlew --console=plain --no-daemon --max-workers=2 \
      "-Dorg.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" \
      -Pkotlin.compiler.execution.strategy=in-process "$@"
  else
    ./gradlew "$@"
  fi
}

gate() {
  gradle detektAll
  gradle :shared:testAndroidHostTest :androidApp:testDebugUnitTest
}

# Each line is its own Gradle run, so the next one starts with the memory given back.
rest() {
  gradle :androidApp:assembleDebug
  gradle :androidApp:lintDebug
}

case "${1:-}" in
  gate) gate ;;
  rest) rest ;;
  full) gate; rest ;;
  *) echo "usage: scripts/check.sh gate|rest|full" >&2; exit 2 ;;
esac
