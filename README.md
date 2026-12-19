# TheFramer

An Android app for a Samsung The Frame TV. It fits a photo or a famous painting to the Frame's 3840 x 2160 panel with
no margins, exports a JPEG at that size, and sends it to the TV's art mode over the local network.

Status: being built. The skeleton (navigation, theme, CI, release) is in place; the fit editor, the paintings gallery
and the TV connection follow.

## Build

The project is on gradle-platform, so Gradle needs a GitHub Packages login: `gpr.user` and `gpr.key` in
`~/.gradle/gradle.properties`.

```bash
./gradlew :androidApp:assembleDebug
scripts/check.sh full
```

## Platform pieces

| Piece | What TheFramer uses |
|---|---|
| gradle-platform | Release `2026.12.8`; `kmp.compose` for `:shared`, `android.app` for `:androidApp` |
| ComposeDesignSystem | Theme (`ThemePresets.Classic`), components and tokens, from the platform catalog |
| runner-manager | `theframer-1`, LIGHT, on demand ([.github/RUNNERS.md](.github/RUNNERS.md)) |
| klave | `theframer/*` signing keystore; grants `theframer-release` and `theframer-packages` |
| appdist | App `theframer`, group `personal`; `release.yml` uploads on a `vX.Y.Z` tag |
