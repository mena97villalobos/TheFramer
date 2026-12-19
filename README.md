# TheFramer

An Android app for a Samsung The Frame TV. It fits a photo or a famous painting to the Frame's 3840 x 2160 panel with
no margins, exports a JPEG at that size, and sends it to the TV's art mode over the local network.

Android only for now. The code is Compose Multiplatform, with every screen and all logic in `:shared`, so an iOS app
can be added later (see `CLAUDE.md`).

## What it does

- **Fit to Frame.** Pick a photo with the system Photo Picker (no storage permission). Pan and pinch it inside a
  locked 16:9 frame; the picture always covers the frame, so the export has no margins. Export writes a JPEG of
  exactly 3840 x 2160 and can save a copy to Photos. Photos taken sideways are turned upright from their EXIF tag.
  When the crop is smaller than the panel, the editor says the export will be upscaled.
- **Famous paintings.** A gallery of public-domain paintings from The Metropolitan Museum of Art's Open Access
  collection (CC0), with a search over its paintings. Each painting shows its title, artist, date, the museum and a
  link to its page, and opens in the same editor. The credit travels with the export.
- **Send to TV.** Pair with a Frame on the same Wi-Fi network, upload the exported JPEG to its art mode and show it.

The app keeps the newest 10 exports and deletes downloaded paintings after 24 hours.

Known limits: some museum photos include a dark border around the canvas, which shows as strips at the sides of the
default crop; zoom in a little to remove it. Pinch gestures and HEIC or PNG photos have only been tried in tests, not
on a phone.

## The TV connection: what is known and what is not

The Frame's art mode has no public API. TheFramer speaks the local WebSocket protocol that open-source clients
(`samsungtvws` and its forks, Home Assistant) use: `wss://<tv>:8002`, channel `com.samsung.art-app`, with a token
that the TV issues once you press Allow on the TV. It was built and tested against an in-process fake TV only.

- **No 2026 Frame has been tried.** The newest models in the public captures are 2025 Frames. A firmware update can
  change or close this API; if pairing or upload fails, the app shows what the TV answered and logs it.
- **Pairing.** On 2024 and newer Frames the token comes from the TV's remote-control channel, not the art channel.
  The TV shows an Allow prompt; press it within about 30 seconds. The token is stored on the phone; if the TV forgets
  it (after a long power cut, for example), pair again.
- **Images.** Send JPEG. The app always exports JPEG at the panel size.
- **Showing the picture.** After the upload the app asks the TV to show it. No recorded reply exists for that
  request, so the app cannot confirm the TV obeyed: check the TV.
- **Finding the TV.** The app can search the network (SSDP) or take an IP address. Discovery has not been checked
  against a real TV; manual IP entry always works when the address is right. A fixed address for the TV in your
  router helps.
- The TV's certificate is self-signed, so the app does not verify it, as every known client does. Use it on a home
  network you trust.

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
