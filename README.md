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
- **Gallery.** Free-to-use paintings, photographs and illustrations. A switch at the top picks the kind, and a row
  below it picks the collection. Paintings come from The Met, the Cleveland Museum of Art, the Rijksmuseum, the Art
  Institute of Chicago, the National Gallery of Art (Washington) and the Smithsonian. Photographs come from The Met,
  the Art Institute of Chicago and NASA. Illustrations come from the Wellcome Collection. Each collection has a
  featured set and a search. Each work shows its title, artist, date, the source and a link to its page, and opens in
  the same editor. The credit, with its licence, travels with the export.
- **Send to TV.** Pair with a Frame on the same Wi-Fi network, upload the exported JPEG to its art mode and show it.

The app keeps the newest 10 exports and deletes downloaded pictures after 24 hours.

Where each collection comes from:

| Collection | Source | Key | Notes |
|---|---|---|---|
| The Met | Collection API, curated list of 42 | none | CC0 |
| Cleveland | Open Access API, `cc0=1`, highlights | none | CC0, "print" JPEG about 3400 px |
| Rijksmuseum | Linked-data search API (title or artist), 20 curated featured paintings | none | Public Domain Mark; records with other rights are dropped |
| Chicago | public API, public-domain paintings, "boosted" for featured | none | CC0 images; the IIIF server stops at 3000 px |
| NGA | 42 paintings chosen from the museum's open-data CSVs (it has no search API) | none | CC0; search runs inside the list |
| SMK | open API, landscape search for featured | none | Public Domain Mark. Hidden from the picker: api.smk.dk accepted no connections on 2026-12-19 or 2026-12-20, from the developer's network or from outside it. `SmkClient` is written from the documentation and untried; add it back in `GalleryCollections.kt` once the API answers |
| Smithsonian | Open Access API, CC0 paintings of the American Art Museum and the Hirshhorn | api.data.gov key | Release builds read it from klave (`theframer/smithsonian-api-key`); debug builds use the rate-limited `DEMO_KEY` |
| The Met, photographs | Collection API, Photographs department with `openAccess=true`, landscape search for featured | none | CC0 |
| Chicago, photographs | public API, public-domain photographs (type 2), landscape search for featured | none | CC0; same 3000 px limit |
| NASA | Image and Video Library search, nebulae for featured | none | NASA's media guidelines: generally not subject to US copyright, but the API has no rights field and some items credit partner agencies (ESA, CSA, STScI) or photographers. Items whose text claims a copyright are dropped. TIFF originals and originals known to be under 1920 px are dropped |
| Wellcome | Catalogue image search, `pdm` and `cc-0` only, landscape search for featured | none | Public Domain Mark or CC0, per image; IIIF up to 3840 px |

Every gallery request, thumbnails and downloads included, sends OkHttp's own User-Agent. Chicago's image server
answers Ktor's default User-Agent with a Cloudflare challenge page instead of the image.

Known limits: some museum photos include a dark border around the canvas, which shows as strips at the sides of the
default crop; zoom in a little to remove it. Pinch gestures and HEIC or PNG photos have only been tried in tests, not
on a phone.

## The TV connection: what is known and what is not

The Frame's art mode has no public API. TheFramer speaks the local WebSocket protocol that open-source clients
(`samsungtvws` and its forks, Home Assistant) use: `wss://<tv>:8002`, channel `com.samsung.art-app`, with a token
that the TV issues once you press Allow on the TV. The tests run against an in-process fake TV.

- **Tried on a 2026 Frame.** On 2026-12-19 a 65" Frame (QN65LS03HEPXPA, `26_PTM_FTV`, art API 6.0.0.0) paired,
  reconnected with the stored token, took a 3840 x 2160 JPEG into My Photos and showed it full screen, from a Galaxy
  S22 Ultra on Android 16. A firmware update can still change or close this API; if pairing or upload fails, the app
  shows what the TV answered and logs
  the error under the tag `TheFramerTv` (`adb logcat -s TheFramerTv`), with the pairing token blanked out.
- **Pairing.** On 2024 and newer Frames the token comes from the TV's remote-control channel, not the art channel.
  The TV shows an Allow prompt; press it within about 30 seconds. The token is stored on the phone; if the TV forgets
  it (after a long power cut, for example), pair again.
- **Images.** Send JPEG. The app always exports JPEG at the panel size.
- **Showing the picture.** After the upload the app asks the TV to show it. The 2026 Frame confirmed it; older TVs
  may send no reply, and then the app says it sent the request without a confirmation.
- **Finding the TV.** Search asks the network two ways at once: Bonjour (`_samsungmsf._tcp`) and SSDP. On the home
  network it was tried on, nothing answered SSDP and the TV answered Bonjour, so Bonjour found it. Android's own
  Bonjour resolver never resolved the TV (it names its host `uuid:<id>.local`), so the app reads the address from
  the TV's answer instead. Typing the IP address always works; a fixed address for the TV in your router helps.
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
| ComposeDesignSystem | Theme (`ThemePresets.Classic`, light or dark: the phone's setting, or the Appearance choice on Home), components and tokens, from the platform catalog |
| runner-manager | `theframer-1`, LIGHT, on demand ([.github/RUNNERS.md](.github/RUNNERS.md)) |
| klave | `theframer/*` signing keystore; grants `theframer-release` and `theframer-packages` |
| appdist | App `theframer`, group `personal`; `release.yml` uploads on a `vX.Y.Z` tag |
