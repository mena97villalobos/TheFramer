# Contributing

Bug reports, ideas and pull requests are welcome. This is a spare-time project, so an answer can take a while.

**Reports from other TVs help most.** The app was tried on one 2026 Frame. If something works or fails on yours, open
an issue with the model and year, and what the app said. The log helps too: `adb logcat -s TheFramerTv`. The app blanks
out the pairing token there, but the log does hold your TV's address on your network, so look it over first.

## Building

You need JDK 21 (Gradle downloads one when there is none) and the Android SDK with platform 37.1. No account and no
key.

```bash
./gradlew :androidApp:installDebug   # on a phone or emulator with Android 14 or later
scripts/check.sh full                # detekt, unit tests, both APKs and Android lint: what CI runs
```

`./gradlew detektAll -Pdetekt.autoCorrect` fixes most formatting findings.

## Without a Frame

The tests run against a fake TV inside the test process. The same fake can stand in for a real one on your computer:

```bash
THEFRAMER_FAKE_TV_HOLD_SECONDS=600 THEFRAMER_FAKE_TV_ADVERTISED_HOST=10.0.2.2 \
  ./gradlew :shared:testAndroidHostTest --tests '*FakeFrameTvHold*' --rerun
```

Then, in a debug build on the emulator, turn on "Plain connection (fake TV)", type `10.0.2.2` and connect.
`FakeFrameTvHold.kt` lists its other settings.

## Pull requests

- Keep one change per pull request, with a test when it fixes a bug or adds logic.
- Screens use ComposeDesignSystem's components and tokens: no raw Material widgets, no hardcoded colours or sizes.
- Fix detekt findings in the code instead of suppressing them.
- A new picture source must be free to use: CC0, the public domain, or plain CC BY with the credit shown. Say in the
  pull request where its terms are.
- Say so when a change talks to the TV in a way nobody has tried on a real one.

By contributing you agree that your work is under the [Apache License 2.0](LICENSE).
