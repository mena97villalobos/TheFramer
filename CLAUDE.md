# TheFramer

Android app (Compose Multiplatform, Android target only for now) that fits artwork to a Samsung The Frame TV and sends
it to the TV's art mode. `README.md` says what the app does, where its pictures come from and what is known about the
TV API; `CONTRIBUTING.md` how to build and check it. The repository is public: nothing private belongs in it, in a
commit message, or in a pull request.

## Build

- Versions are in `gradle/libs.versions.toml` and repositories in `settings.gradle.kts` only. Anybody must be able to
  build without an account: no dependency that needs a login. `third_party/README.md` explains the design system's
  place.
- Modules: `:shared` (Kotlin Multiplatform; every screen and all logic, Android code in `androidMain` behind
  expect/actual) and `:androidApp` (the Activity, application id and version). To add iOS: add the targets to
  `:shared`, give every `expect` an iOS `actual`, and add an iOS app. Keep Android types out of `commonMain`.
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
- Fix detekt findings in the code. A baseline, a looser rule or a `@Suppress` needs the maintainer's yes.
- A library or font that joins the APK joins `core/Licences.kt`.
- Run `scripts/check.sh gate` before every push and `scripts/check.sh full` before opening a pull request.

## Identity

None of these can change: installed apps and saved data depend on them.

- Android applicationId: `com.mena97villalobos.theframer`
- The release signing certificate, whose SHA-256 is in `release.yml`

## The TV

Never connect to a real TV from an agent session. Tests use the in-process fake TV in `androidHostTest`. On an
emulator, point manual IP entry at a fake on the host (`10.0.2.2`), not at the LAN.

No WebSocket pings: OkHttp drops a connection whose pings go unanswered, and nobody knows whether the TV answers them.
A request the TV has never had goes into the README's list of what has not been tried.

The TV's client accepts any certificate, so it must never talk to anything but the TV: no redirects, no address taken
from a reply. Any device on the network can answer a search: limit the size of what is read, and expect nonsense.

## CI and releases

- `ci.yml` runs on anybody's pull request. It gets no secret, no OIDC token and no self-hosted runner, ever.
- A release is a `vX.Y.Z` tag (each part 0 to 999, versionCode `X*1000000 + Y*1000 + Z`) on a commit of main that
  `ci.yml` checked. The annotated tag's text is the release's notes. The signing key only reaches the `sign` job.
- Never commit keystores, `.env` files or tokens. Nothing secret may be compiled into the app.
