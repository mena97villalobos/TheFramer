# TheFramer

Android app (Compose Multiplatform, Android target only for now) that fits artwork to a Samsung The Frame TV and sends
it to the TV's art mode. `README.md` says what the app does, where its pictures come from and what is known about the
TV API.

## Build

- On gradle-platform: the version string in `settings.gradle.kts` decides Gradle, AGP, Kotlin and Compose. Never add a
  `gradle/libs.versions.toml`, a repository block or a versioned plugin alias. Libraries only this repo uses go in
  `gradle/app.versions.toml` as `appLibs`.
- Modules: `:shared` (`kmp.compose`; every screen and all logic, Android code in `androidMain` behind expect/actual) and
  `:androidApp` (`android.app`; the Activity, application id, version and signing).
- `platform.kmp.targets=none` keeps `:shared` Android-only. To add iOS: set it to `ios`, give every `expect` an iOS
  `actual`, and add an iOS app. Keep Android types out of `commonMain`.
- Feature packages in `:shared`: `fit` (photo picker, border search, crop math, margins, editor, JPEG export), `gallery`
  (every picture source, the list that asks them all, search, saved artworks), `send` (one-tap sending and its sheet),
  `tv` (discovery, pairing, the one connection, the pictures and the slideshow on the TV over the Frame's WebSocket
  API). `ui` has Home, Settings and the routes between the screens; `kit` what several screens draw with; `core` the
  types they share.
- A picture source is an `ArtSource` and an `ArtCollection`, usually a `PagedCollection` or a `BundledCollection`. Only
  CC0, the public domain, or plain CC BY with the credit line shown. Saved artworks hold the source's name: never rename
  or remove one.
- UI uses ComposeDesignSystem only: `ProvideDesignTheme` at the root (Classic preset), its components and tokens. No
  raw Material widgets, no hardcoded colours, dimensions or text styles.
- Fix detekt findings in the code. A baseline, an override that loosens a rule, or a `@Suppress` needs the owner's yes.
- Run `scripts/check.sh gate` before every push and `scripts/check.sh full` before a pull request leaves draft. CI runs
  the same script on the single NAS job slot; never push to see whether CI passes.

## Identity

Fixed on 2026-12-19; none of these can change later.

- Slug (klave project, appdist app, runner prefix): `theframer`
- Android applicationId: `com.mena97villalobos.theframer`

## The TV

Never connect to the owner's real TV from a session. Tests use the in-process fake TV in `androidHostTest`. On an
emulator, point manual IP entry at a fake on the host (`10.0.2.2`), not at the LAN.

No WebSocket pings: OkHttp drops a connection whose pings go unanswered, and nobody knows whether the TV answers them.
A request the TV has never had goes into the README's list of what has not been tried.

## Secrets

Never commit keystores, `keystore.properties`, `.env` or tokens. CI fetches the packages token and the signing key
from klave with GitHub OIDC. A release build fails without signing; it never falls back to the debug key.
