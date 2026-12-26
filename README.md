# TheFramer

Put famous paintings, photographs, maps and your own photos on a Samsung The Frame TV, from an Android phone. Each
picture is fitted to the TV's 3840 x 2160 panel, filling it or in a margin of a colour you choose, and goes straight to
the TV's art mode over your Wi-Fi. No account, no subscription, no ads, no tracking.

<p>
  <img src="docs/images/home.jpg" width="24%" alt="Home: a picture of the day, the TV, and the way to photos and the gallery">
  <img src="docs/images/gallery.jpg" width="24%" alt="The gallery: paintings from every collection at once">
  <img src="docs/images/adjust.jpg" width="24%" alt="Adjust: a painting in an antique white margin">
  <img src="docs/images/tv.jpg" width="24%" alt="The pictures on the TV">
</p>

## Get it

1. On a phone with Android 14 or later, download the APK from the
   [latest release](https://github.com/mena97villalobos/TheFramer/releases/latest) and open it. Android asks once
   whether your browser may install apps.
2. Turn the TV on, with the phone on the same Wi-Fi. Open the TV's screen in the app, tap your TV, and press Allow on
   the TV.

It was tried on a 2026 Frame. Other years speak the same protocol in slightly different ways: what is known and what is
not is [below](#the-tv-connection-what-is-known-and-what-is-not). Newer versions install over older ones; the app does
not look for updates itself.

TheFramer is an independent project. It is not made, endorsed or supported by Samsung or by any museum, library or
agency named here. "Samsung" and "The Frame" are trademarks of Samsung Electronics.

## What it does

- **Home.** Opens on a picture of the day: a famous wide painting out of the lists that ship with the app, the same one
  all day, chosen without a network. Below it: the TV and how it is right now, your own photos, the gallery, subjects
  such as Winter or Old maps, and the pictures you sent or saved.
- **Send to TV.** One tap on any picture. The app gets the full picture, makes a JPEG of exactly 3840 x 2160, connects
  with the stored pairing, uploads it and asks the TV to show it. A sheet says which step it is at; close it and the
  work goes on. A picture the TV already has is shown again and not uploaded twice. Sending replaces what is on the
  screen without asking.
- **Adjust.** Drag and pinch the picture inside a 16:9 frame, or use the arrows, the zoom slider, Rotate and Reset. A
  swipe from the edge of the screen beside the frame does not go back: it moves the picture, or near the top of the
  frame does nothing. Only Android 14 and 15 can still take it for Back, and then what you adjusted is lost. Without a
  margin the picture always covers the frame, and what the TV will cut off shows dimmed around it. The black a museum
  photographed a canvas on, and the blank paper around a print, a map or an old photograph, are left out of the first
  crop. A photo of exactly 3840 x 2160 opens as it is: it was made for the TV, maybe with a margin of its own. Photos
  taken sideways are turned upright from their EXIF tag. The editor says so when the picture has too few pixels for its
  size on the TV and may look soft.
- **Margin.** Adjust can put a thin, medium or wide margin around the picture, about 7, 12 or 17 cm on a 65 inch Frame,
  in one of 18 colours: the 16 of the TV's own mats, and a true white and a true black. Once your TV has listed its
  mats, the 16 look the way that TV says they do. A picture you have not moved yet
  starts whole, with more margin on the sides it does not reach; one you moved stays where it is, with even margins
  unless you had zoomed out over a border the app left out. Two buttons switch between the whole picture and even
  margins. The margin is painted into the picture that goes to the TV, so the TV shows what the editor does. A new
  picture starts without one, and the app offers the width and the colour you used last.
- **Your own photos.** Choose one with the system Photo Picker (no storage permission), or share one picture to
  TheFramer from any app. A picture the app made can be shared, saved to Photos (in the album TheFramer) or deleted, and
  Adjust opens it with the crop and the margin it was made with, as long as the phone can still open the photo it was
  made from (one shared from another app: for about a day).
- **Gallery.** Paintings, drawings and prints, photographs, space, and maps. It asks every collection of a kind at once
  and shows works as they arrive. One search asks them all; a sheet picks a single collection. An artwork opens as the
  TV will show it, with a switch to the whole picture, a star to save it, more by the same artist, a menu that saves a
  copy to Photos or shares it, and the museum's facts under Details. The credit, with its licence, stays with the
  picture in the app and goes along when you share it.
- **On the TV.** The TV's screen connects by itself to the TV you used last and lists the pictures in its My Photos.
  It says how much room is left, where the TV tells. Tap a picture to show it, add it to My picks or delete it; touch
  and hold, or Select, to choose several. Every delete asks first. Add pictures takes a photo, something from the gallery, or several of the kept pictures in one go.
- **Art mode.** Turn it on or off, and see which picture is on the TV now.
- **The TV's own mats and effects.** Put one of the TV's mats around a picture that is already there, in any of its
  colours, or one of its photo effects (Ink, Wash, Aqua and so on) chosen from the TV's small examples. Nothing is sent
  again.
- **Slideshow.** Turn the TV's slideshow off, or run it through all of My Photos or through My picks, shuffled or in
  order, at an interval the TV offers. My picks are the TV's Favourites, so pictures marked as favourite on the TV
  itself are in it too.
- **TV details.** Model and address; how bright and in what tone art shows, and whether that follows the light in the
  room; after how long without movement the screen goes off, and how much movement counts; and Forget this TV.
- **Settings.** Light, dark or the phone's own theme, the picture sources with their licences, and the version.

The app keeps the newest 20 pictures it made and deletes downloaded originals after 24 hours.

## Privacy

There is no server behind the app and nothing in it that counts or reports. It talks to your TV, and to the museums and
archives below when you browse or search them; they see your internet address and what you search for, as a website
would. Your photos leave the phone only for your TV, or when you share them yourself. Android's own backup includes the
artworks you saved, your settings and the list of what you sent, but not the TV's pairing token or the pictures the app
made.

## Where the pictures come from

Every picture is free to use. Most are CC0 or in the public domain. ESO's and ESA's are CC BY 4.0, and their credit
line is shown whole. None of the collections needs a key, except the Smithsonian.

| Collection | Source | Notes |
|---|---|---|
| **Paintings** | | |
| The Met | Collection API; a list of famous works comes with the app | CC0. A search costs one request per work and the API answers 403 after some 80 quick ones, so a page holds 12 |
| Cleveland | Open Access API, `cc0=1`; opens on the museum's highlights | CC0, "print" JPEG about 3400 px |
| Rijksmuseum | Linked-data search API (title or artist); 20 famous paintings come with the app | Public Domain Mark; records with other rights are dropped. One request per work in a search, 12 a page |
| Chicago | Public API; opens on the works the museum calls "boosted" | CC0. The image server sends 3000 px at most, answers 403 to sizes that are not on its own list, and refuses cropped regions |
| NGA | 42 paintings chosen from the museum's open-data CSVs (it has no search API) | CC0; search runs inside the list; 3840 px |
| Minneapolis | search.artsmia.org; opens on 32 chosen wide paintings | "Public domain", as the museum marks them. Above 800 px there is only the original: usually 3 to 15 MB, a few up to 58 MB |
| Finland | 677 landscape paintings of the Finnish National Gallery, a list in the app made from its open data | CC0; search runs inside the list; 4000 px files, some enlarged a little by the gallery |
| Commons | Wikimedia Commons; opens on 34 chosen paintings, then a search over the Google Art Project and other artworks | Public domain or CC0, checked again per record; 3840 px copies, never the originals |
| Smithsonian | Open Access API, CC0 paintings of the American Art Museum and the Hirshhorn | Asked with api.data.gov's public `DEMO_KEY`: about 30 requests an hour and 50 a day for one internet connection. A build of your own can use your own free key: `-PsmithsonianApiKey=…` |
| SMK | Open API of the National Gallery of Denmark | Hidden: api.smk.dk accepted no connections on 2026-12-19, 2026-12-20 or 2026-12-25. `SmkClient` is written from the documentation and untried; add it back in `GalleryCollections.kt` once the API answers |
| **Drawings and prints** | | |
| Cleveland | Open Access API, types Print and Drawing; opens on Hokusai, Hiroshige and watercolours | CC0, about 3400 px |
| NGA | 7,760 landscape works, a list in the app made from the museum's open-data CSVs; 46 chosen ones first | CC0; search runs inside the list; 3840 px |
| Chicago | Public API, drawings, watercolours and prints in one search; opens on chosen sheets | CC0; limits as above |
| Rijksmuseum | Linked-data search API for prints; 29 landscapes by Hokusai and Hiroshige come with the app | Public Domain Mark. The 29 are asked for without the sheet's paper margins; their Dutch titles are translated in the app. Prints found by a search keep both |
| Wellcome | Catalogue image search, `pdm` and `cc-0` only | Public Domain Mark or CC0, per image; up to 3840 px. The image server can take a minute over a size it has not drawn lately, so a silent one is asked again |
| **Photographs** | | |
| Commons | Opens on 30 chosen photographs, then a search over Unsplash's CC0 period, quality, valued and featured images | CC0 or public domain, per picture |
| Congress | 151 photographs of the Library of Congress "Free to Use and Reuse" sets, a list in the app | The Library's own statement per picture. No live search: www.loc.gov answers an app with a challenge page. Photochroms are cropped by 3 % a side to lose their card |
| The Met | Collection API, Photographs department with `openAccess=true` | CC0; 12 a page, as above |
| Chicago | Public API, public-domain photographs (type 2) | CC0; limits as above |
| Cleveland | Open Access API, type Photograph | CC0, about 3400 px |
| **Space** | | |
| ESO | 37 chosen pictures in the app, then a live search of the European Southern Observatory's archive | CC BY 4.0. The archive takes 14 to 43 s to answer a search, so the app's own matches show first |
| Webb & Hubble | 38 chosen pictures in the app, then a live search of ESA's Webb archive | CC BY 4.0. ESA's Hubble archive asks programs not to search it, so Hubble comes from the list only |
| NASA Earth | 26 photographs from the Space Station in the app, then a search of NASA's library | NASA's media guidelines; originals of at least 3840 px |
| NASA | Image and Video Library; 21 chosen pictures come with the app, then a search | NASA's media guidelines: generally not subject to US copyright, but the API has no rights field. Items whose text claims a copyright or names a Creative Commons licence are dropped, and so are TIFF originals and originals under 1920 px |
| **Maps** | | |
| Congress | 70 maps and city views of the "Free to Use and Reuse" sets, a list in the app | The Library's own statement per map |
| Commons | Opens on 15 chosen maps (Berann's national parks, old world maps), then a search over files marked as maps | Public domain or CC0, per picture |

Works too small for the TV are left out wherever a source gives a size: the 16:9 part has to be at least 1280 pixels
wide. So are works whose title speaks of children bathing or undressed.

Every gallery request, thumbnails and downloads included, sends OkHttp's own User-Agent, because Chicago's image server
answers Ktor's default one with a challenge page. Wikimedia refuses a library's bare name and asks who is calling, so
its hosts get `TheFramer/<version>` and this repository's address before it. That also raises its limit for one
internet connection from about 10 requests a minute to about 200.

The lists that ship with the app are in `shared/src/androidMain/assets/gallery`, one work a line, the values in the
order of `fields`, with the chosen works in `featured`. To add or drop a work, edit the file; `BundledListsTest` checks
every one. They were put together on 2026-12-25 from the museums' open data and by looking at the 16:9 crop of each
chosen work.

Known limits: a border is only left out of the first crop when it is certain to be one: an even strip that ends in a
straight line. A curved or ragged edge, a margin with writing on it, or a wide black strip on one side only stays; zoom
in to remove it. Pinch gestures and HEIC photos have not been tried on a phone.

## The TV connection: what is known and what is not

The Frame's art mode has no public API. TheFramer speaks the local WebSocket protocol that open-source clients
([samsungtvws](https://github.com/xchwarze/samsung-tv-ws-api) and its forks, Home Assistant) use: `wss://<tv>:8002`,
channel `com.samsung.art-app`, with a token that the TV issues once you press Allow on the TV. The tests run against an
in-process fake TV.

- **Tried on a 2026 Frame.** On 2026-12-19 a 65" Frame (QN65LS03HEPXPA, `26_PTM_FTV`, art API 6.0.0.0) paired,
  reconnected with the stored token, took a 3840 x 2160 JPEG into My Photos and showed it full screen, from a Galaxy
  S22 Ultra on Android 16. That was version 0.1. A firmware update can still change or close this API; if pairing or
  upload fails, the app shows what the TV answered and logs the error under the tag `TheFramerTv`
  (`adb logcat -s TheFramerTv`), with the pairing token blanked out.
- **Pairing.** On 2024 and newer Frames the token comes from the TV's remote-control channel, not the art channel.
  The TV shows an Allow prompt; press it within about 30 seconds. The token is stored on the phone. If the TV forgets it
  (after a long power cut, for example), the next Send to TV or Connect pairs again. By itself the app connects only
  with a stored token and gives up after 10 seconds. One case is open, because it was never tried: a TV that forgot the
  phone may show its Allow prompt when the TV's screen opens. The app never
  pairs with a device at the TV's old address that gives another id.
- **One connection, kept alive without pings.** Every screen shares it. The app sends no WebSocket pings, because it is
  not known whether the TV answers them. After 30 seconds of silence it asks `get_artmode_status` first, waits 3
  seconds, and reconnects once when there is no answer.
- **Sending once.** The app notes the TV's id for each picture it made. An upload that was never confirmed is looked up
  in My Photos by the date it was sent with, before anything is sent again. That date is kept only while the app runs,
  so a second copy can stay on the TV when the app is killed at that moment, or when the TV's list cannot be read.
  Another crop, margin or colour is another picture: the one sent before stays in My Photos until you delete it.
- **Showing the picture.** After the upload the app asks the TV to show it. The 2026 Frame confirmed it; older TVs
  may send no reply, and then the app says it sent the picture without a confirmation.
- **Margins and mats.** The app sends every picture with `matte_id: none`, because a margin is already part of it. The
  colours of a margin are the ones a 2022 Frame listed for its mats (`get_matte_list`, in the recording named below)
  until your own TV lists its own; the widths were measured on Samsung's pictures of them. A picture keeps the exact
  colour it was made with. What one of the TV's mats does to a picture that has a margin was not tried.
- **What Home asks.** Opening Home asks only the TV's plain device-info page (`http://<tv>:8001/api/v2/`). A TV that
  answers is called Ready, also when it says standby: Frames are reported to say that while they show art.
- **Finding the TV.** Search asks the network two ways at once: Bonjour (`_samsungmsf._tcp`) and SSDP. On the home
  network it was tried on, nothing answered SSDP and the TV answered Bonjour, so Bonjour found it. Android's own
  Bonjour resolver never resolved the TV (it names its host `uuid:<id>.local`), so the app reads the address from
  the TV's answer instead. When the TV is not at its last address, the app searches once and goes by the TV's id, never
  by its name. Typing the IP address always works.
- **Library, slideshow, brightness and colour tone: not tried on a real TV yet.** Listing My Photos, thumbnails, delete,
  favourites, the slideshow and sending several have only run against the fake TV. The fake's replies copy the ones a
  2022 Frame (art API 4.3.4.0) sent, as the open-source samsungframetv project documents them, and that project's notes
  on art API 6.0; none were seen on the 2026 Frame. What the app relies on:
  - `get_content_list` lists every folder, and a picture once per folder it is in. That is read from the recorded
    counts, not seen item by item: the 2022 Frame listed 204 entries, 71 in My Photos (`MY-C0002`), 65 in Favourites
    (`MY-C0004`) and 67 in `MY-C0008`, which held one of its owner's own pictures as well as Art Store ones. The app
    shows My Photos from `MY-C0002` and marks a picture as in the slideshow when it is also under `MY-C0004`; a
    picture listed only under another folder does not show. Art API 6.0 is reported to send some lists with `&#34;`
    for quotes, which the app decodes.
  - `get_thumbnail_list` sends the thumbnails over a separate socket, like an upload in reverse. A picture the TV
    has no thumbnail for is left out, and the grid shows a placeholder.
  - `delete_image_list` may get no reply, so the app lists My Photos again and says how many the TV kept.
  - `change_favorite` adds to or takes out of Favourites; the app checks the list afterwards, also after sending
    several.
  - Uploads one after another: a TV may confirm an upload a second time, without the request's id, after the app
    has moved on. The app ignores such a confirmation for a picture it already has, so the next upload keeps its own
    id.
  - The slideshow request is `slideshow` from art API 4 and `auto_rotation` before it. The app asks by the TV's
    version, falls back to the other name, and reads the setting back to say what the TV reports. Art API 6.0 lists
    its intervals; for older TVs the app offers 3 and 15 minutes, 1 and 12 hours, 1 day and 1 week.
  - Brightness and colour tone use `get_artmode_settings`, `set_brightness` and `set_color_temperature`. The app asks
    when TV details opens and sets a value when you let go of a slider.
- **Art mode, mats, effects, the screen's timer and free space: new in 0.5.0, and not tried on a real TV yet either.**
  They too have only run against the fake TV, whose answers follow the samsungframetv project's recordings of a 2022
  Frame and its notes on art API 6.0. A control only shows when the TV answers the question behind it. What the app
  relies on:
  - `set_artmode_status` with `on` or `off`. A TV may answer with an `art_mode_changed` message without the request's
    id, so the app does not wait for a reply: it asks `get_artmode_status` up to five times and says so when the TV did
    not switch. `get_current_artwork` names the picture on the screen.
  - `get_matte_list` for the mats and their colours, and `change_matte`, which may get no reply. The app lists My Photos
    again and reads `matte_id` there. Not every mat fits every picture, and which do is for the TV to say.
  - `get_photo_filter_list`, `get_photo_filter_thumbnail_list` (over a separate socket, like the thumbnails) and
    `set_photo_filter`. The TV does not tell which effect a picture has, so the app shows the one it set last, until it
    is closed.
  - `motion_timer`, `motion_sensitivity` and `brightness_sensor_setting` in `get_artmode_settings`, each with a `set_`
    request of its own. The app reads the settings back after each change.
  - `get_myphoto_available_memory`, which only art API 6 has. Older TVs are not asked.
- The TV's certificate is self-signed, so the app does not verify it, as every known client does. Use it on a home
  network you trust; [SECURITY.md](SECURITY.md) says what that means.

## Build

JDK 21 and the Android SDK are all it takes; no account and no key.

```bash
./gradlew :androidApp:installDebug
```

[CONTRIBUTING.md](CONTRIBUTING.md) has the checks, and how to try the app without a TV. The code is Kotlin and Compose
Multiplatform: every screen and all logic are in `:shared`, with Android's part behind `expect`/`actual`, so that an
iOS app can be added; `:androidApp` turns it into an APK.

Every push is checked, and every release built and signed, on GitHub's own machines. The signing key is in neither the
repository nor the build: [release.yml](.github/workflows/release.yml) says how it works, and
[SECURITY.md](SECURITY.md) how to check a download.

## Credits

- The TV's protocol was worked out by [samsungtvws](https://github.com/xchwarze/samsung-tv-ws-api) and its fork
  [samsungframetv](https://github.com/NickWaterton/samsung-tv-ws-api), both LGPL-3.0, and by Home Assistant. TheFramer
  is written from what they document and holds none of their code.
- The pictures belong to the public thanks to the institutions [listed above](#where-the-pictures-come-from).
- Libraries and fonts, with their licences, are in the app under Settings.

## Licence

[Apache License 2.0](LICENSE). It covers the code, not the pictures: each of those has its own terms, shown with it.
