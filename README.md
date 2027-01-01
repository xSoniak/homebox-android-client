<p align="center">
  <img src="art/logo.svg" width="112" alt="HomeBox">
</p>

# HomeBox Android Client

**English** · [Polski](README.pl.md)

A native Android app (Kotlin, Jetpack Compose, Material 3) for self-hosted
[HomeBox](https://github.com/sysadminsmedia/homebox) **v0.27+**. It is not a WebView wrapper:
it talks to the HomeBox REST API (`/api/v1/...`) and works offline.

> Unofficial client – not affiliated with the HomeBox project.

## Screenshots

<p align="center">
  <img src="docs/screenshots/en/01-login-light.png" width="23%" alt="Sign-in screen">
  <img src="docs/screenshots/en/02-items-light.png" width="23%" alt="Item list with maintenance and value cards">
  <img src="docs/screenshots/en/03-locations-light.png" width="23%" alt="Location tree">
  <img src="docs/screenshots/en/09-tags-light.png" width="23%" alt="Filters with nested tags and location search">
</p>
<p align="center">
  <img src="docs/screenshots/en/04-box-dark.png" width="23%" alt="Box contents">
  <img src="docs/screenshots/en/05-item-dark.png" width="23%" alt="Item details">
  <img src="docs/screenshots/en/08-label-preview-dark.png" width="23%" alt="QR label sheet preview">
</p>

<sub>Demo data. Item pictures: [Noto Emoji](https://github.com/googlefonts/noto-emoji) (Apache-2.0).
Polish screenshots: [README.pl.md](README.pl.md#zrzuty-ekranu).</sub>

## Features

- **Two server addresses with automatic failover** – e.g. a LAN address and a public one.
  The app falls back to the second address when the first one does not respond and goes back
  to the primary one after a network change. Addresses are edited in the app, not hard-coded.
- **Sign in with e-mail and password or with an API key** (a separate option on the login screen) – handy for
  accounts that use single sign-on and have no password.
- **Items** – search, filters (location incl. nested boxes, tags with any/all matching), sorting, infinite scrolling.
- **Locations** – tree of rooms and boxes with item counts, search ignoring diacritics.
- **Tag hierarchy** – in forms and filters, tap the arrow to reveal child tags or tap the name to select just that tag.
  Search shows the parent path. Selected tags remain visible above the tree when branches are collapsed.
- **Details** – photos (zoom, set main photo, delete), description, quantity stepper, tags,
  custom fields, purchase and warranty, attachments (PDF opens in another app or saves to Downloads).
- **Add, edit, delete** items, boxes and locations; **“Add here”** button inside a box or room;
  **“Save and add next”** for cataloguing a whole box quickly.
- **Photos** from the camera or the gallery, resized and rotated (EXIF) before upload.
- **QR label scanner** (CameraX + zxing-cpp, on-device; reads labels at a steep angle, tap to focus, 1×/2×/3× zoom) – opens the item or location from a HomeBox label;
  manual asset number entry; flashlight.
- **Offline mode** – a full copy of your HomeBox is kept on the phone. Without a connection you can browse,
  search, scan and also **add, edit and delete**: changes go to a queue and are sent automatically when
  the server is reachable again. Objects created offline get temporary IDs that are remapped after upload,
  so you can create a new box offline and immediately put items into it. Edits are merged with the current
  server state (three-way merge), so only the fields you changed are overwritten.
  The app blocks automatic replays of file uploads after a lost response.
  If an item, tag or photo upload is unconfirmed, check the server before retrying all failed changes to avoid duplicates.
  If you lose access to a selected collection, the app keeps its queue and photos on the device.
  Restore access to sync them. Signing out discards unsent changes.
- **Select several items** (long press) – move them all to another box or room in one go, add or remove **tags**
  (tri-state: tags only some of them have stay untouched), set the **quantity**, **archive** them or print their labels.
  Bulk changes also work offline. Moving works like a file manager: pick *Move*, browse to the target in the
  Locations tab and tap **Move here** at the top. You can also choose an empty box or another item as the destination.
- **Maintenance log** – services, inspections and replacements per item (done or planned, cost, notes), shown in
  the item details. Marking a planned entry as done can schedule the next one (in 1/3/6/12 months). Overdue and
  upcoming maintenance shows as a card above the item list; a separate screen lists everything planned in the
  collection. Can be turned off in Settings → Features.
- **Inventory value** (optional, off by default) – a card above the item list with the total value
  (purchase price × quantity, same as the HomeBox server) and the most valuable places including nested boxes;
  computed on the phone, so it also works offline.
- **Printable QR labels** (PDF) – a single label from the ⋮ menu or a whole sheet for the selected items:
  plain A4 paper with mixed label sizes (50 × 25 mm up to 148 × 105 mm, cut lines), A4 sticker sheets
  (40 × 52.5 × 29.7 mm, 24 × 70 × 37 mm, 8 × 105 × 74 mm) or label printers (62 × 29 mm, 50 × 30 mm);
  number of copies for all or per label, skip used fields. QR codes use the same format as HomeBox labels. Print via the system print dialog or share the PDF.
- **Delete a box with everything inside** (nested boxes and archived items too) – with an extra warning
  showing how many objects will be deleted; or move the contents up / leave them without a location.
- **Archive** tab in Locations – browse archived objects and restore them (with undo); archive/restore from the ⋮ menu.
- **Documents** – add PDF manuals, receipts and warranties from the phone, open, save to the phone's Downloads folder and delete them.
- **Background sync** – changes made offline are sent automatically when the network returns, even if the app is closed.
  Can be turned off (Settings → Offline mode → *Send in the background*): then nothing runs in the background and
  the queue is sent only while the app is open.
- **Accounts and invitations** – create an account in the app (with an invitation code even when registration is
  disabled on the server), invite people with a code, link or QR code, join another collection with a code.
- **Collections** – switch between HomeBox collections (e.g. a second house), create new ones or delete them
  from the Locations tab (creating and deleting require your password).
- **Server administration** (re-authentication with your password): profile, password, API keys,
  sessions, collection name and currency, members, invitations, notifiers (Shoutrrr), object types,
  tags (colours, parent tags), CSV export, bill of materials, backups (create, download to Downloads – also in the background with a progress notification, can be turned off – delete, restore from a file
  into a new collection), data-repair actions.
- **Languages:** English and Polish are available alongside five new languages. German, French, Spanish, Italian and Russian are preliminary machine translations and may contain errors. Native speakers are welcome to review them and suggest corrections. Choose System or a bundled language in Settings → Appearance → Language. Missing entries use English. [Add or correct a translation](docs/translations/TRANSLATING.md).
- **Floating “glass” navigation bar** (drag the tab pill with a finger to switch tabs), light/dark theme, Material You colours, phones and tablets,
  portrait and landscape.
- **Edge-to-edge screens.** Lists and forms scroll beneath floating headers. Back and the title stay on the left,
  while actions such as Edit and More stay on the right. In Items, Filter and Sort sit beside the search field.
- **Locations and Archive.** Drag the active tab or tap either label to switch views. Both labels stay visible.
- **Printing labels.** The panel opens halfway up the screen. Swipe up to expand it and reach the PDF preview and print controls.

## Laboratory · Add from photo (experimental)

This feature is **off by default**. Enable **Settings → Laboratory → Add from photo · BETA**.
In **Items**, tap **Add** and choose **Add from photo**. Starting from **Add here** in a location,
box or item sets the destination for the batch.

1. Take a photo or choose one from the gallery. Leave some space between objects on a plain surface.
2. Check up to 20 frames. Drag a corner to resize, move a frame or draw a missing one. You can undo
   changes or run detection again. Glass, reflections and touching objects can confuse detection.
3. Create the queue, check the destination and review each crop before saving. Names and counts
   are suggestions. You can group similar items or keep them separate.

Detection runs on the phone without an AI model. The app keeps a local working copy and drafts so
you can resume. Saving sends the selected crop to your HomeBox server, including anything visible
inside the frame. Offline saves wait for sync. Turning the feature off hides the session.
**Delete session** removes local drafts and working images. Saved items and pending uploads remain.

## Requirements

- HomeBox **0.27 or newer** (the API moved to `/api/v1/entities` and labels became tags in 0.27;
  older versions are not supported).
- Android **8.0 (API 26)** or newer.

## Installation

**Signing keys.** GitHub and F-Droid use different keys. Before switching, sync all pending changes and verify them on the server. Uninstalling clears local data.

Download a signed APK from the [latest release](../../releases/latest) or build it yourself (below).
Choose `arm64` for most phones, `uniwersalny` for all supported architectures or `x86_64` for an x86-64 emulator.
Install over the existing app to keep your data. Check the offline queue before updating.
The table below lists the filenames produced by a local build.

Versions are numbered **YY.x.y**: the year of the release (`26` = 2026), the major version (new features) and
fixes – e.g. `26.1.0`, `26.1.1`. Before that the app used `0.x` numbers (last: `0.7.1`); updating over them works normally.

| File | For |
|---|---|
| `app-arm64-v8a-release.apk` | almost every phone from the last years – **recommended** |
| `app-universal-release.apk` | if the phone reports “app not compatible”, and for old 32-bit phones |
| `app-x86_64-release.apk` | emulator |

Each architecture-specific file is about 5 MB; the universal one (all architectures) is about 7.5 MB, because the
scanner library is native code built separately for each CPU type.

## Building

### Android Studio

1. Open the project folder (**File → Open**).
2. Wait for *Gradle sync*. Install *Android SDK Platform 37.2* if asked.
3. **Build → Generate App Bundles or APKs → Build APK(s)**, or press **Run ▶** with a phone connected.

### Command line

Requires **JDK 17+** (21 recommended) and the **Android SDK** with `platforms;android-37.2`.

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleRelease     # APKs in app/build/outputs/apk/release/
```

### Screen tests

`app/src/androidTest` contains end-to-end tests that tap through the app like a user (password and API-key sign-in,
wrong password, adding an item, adding an item offline and sending it later) against a **real HomeBox server**.
They need a running emulator and a throw-away HomeBox 0.27+ server with registration enabled – the tests create
their own account (`uitest@example.com`). **Never point them at a server with real data.**

```bash
# server on this computer, port 7745 (the emulator sees it as 10.0.2.2)
./gradlew connectedDebugAndroidTest
# another address:
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.homeboxUrl=http://10.0.2.2:3100
```

CI runs them on every push with the official HomeBox 0.27.1 binary (`.github/workflows/build.yml`).

### Release signing

Without configuration, release builds are signed with the debug key (fine for personal use).
To sign with your own key, copy `keystore.properties.example` to `keystore.properties` and fill it in,
or set the environment variables `HOMEBOX_KEYSTORE_FILE`, `HOMEBOX_KEYSTORE_PASSWORD`,
`HOMEBOX_KEY_ALIAS`, `HOMEBOX_KEY_PASSWORD`. Both the properties file and key stores are git-ignored.

### Barcode scanner engine

The app is 100% free software by default: the scanner reads codes with [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp)
(Apache-2.0) – much better than ZXing for Java with labels seen at an angle, blurry or small codes – and QR codes for
labels are generated with [ZXing](https://github.com/zxing/zxing) (Apache-2.0).
Google ML Kit (proprietary, bundled model; somewhat better with poor light, small or distant codes) can be
switched back with one line in `gradle.properties`:

```properties
homebox.scanner=mlkit   # default: zxing
```

or for a single build: `./gradlew assembleRelease -Phomebox.scanner=mlkit`. The engine code lives in
`app/src/scannerZxing` and `app/src/scannerMlkit` (both implement `BarcodeEngine`); ML Kit dependencies and
ProGuard rules (`app/proguard-mlkit.pro`) are only included when it is selected.

> Keep your key safe: an update can only be installed over an app signed with the same key.

### F-Droid build

For an unsigned universal APK, run `./gradlew :app:assembleRelease -Phomebox.fdroid=true`.
This mode requires ZXing and skips local signing. The [packaging recipe](docs/fdroid/pl.homebox.client.yml)
removes optional ML Kit dependencies from the F-Droid build tree before scanning.
The recipe is a draft for fdroiddata. It does not imply availability in the store.

## First launch

> **Android 17 and later** may require **local network access** for either server address.
> This includes domains that resolve to a private IP on home Wi-Fi (split DNS).
> If HomeBox appears offline, test the connection on that network and allow access when prompted.
> You can also grant access in Android’s app permissions.

1. **Main address** – usually the LAN address, e.g. `http://192.168.1.10:3100`.
2. **Backup address** (optional) – the public one, e.g. `https://box.example.com`.
3. **Test connection**, then sign in with your HomeBox e-mail and password – or switch to **API key** and paste
   a key created on the HomeBox website (profile → API keys) or in Administration → Account. A key cannot be
   refreshed: when it expires or is deleted, the app signs out and asks for a new one. Signing out removes the key
   from the phone only – revoke it on the server if you no longer need it.

`http://` is added automatically for IP addresses and `https://` for domains; suffixes like `/api/v1` are removed.

## Security and privacy

- The session token or API key (and, optionally, the password for automatic re-login) is encrypted with an
  AES-256 key stored in the **Android Keystore**.
- Plain HTTP is allowed (for LAN servers); the app warns when a non-local address uses `http://`.
- Barcode recognition runs on the device; scanner frames stay on the device.
- No analytics, no third-party services – the app talks only to your HomeBox server.
- Signing out deletes the token, the saved password and the offline copy.
- Password and API-key fields expose only dots to accessibility services (other apps with that permission cannot
  read what you type), invitation codes are copied to the clipboard marked as sensitive, and app data is excluded
  from cloud backups and from phone-to-phone transfers.

## Architecture

- **UI:** Jetpack Compose, Material 3, Navigation Compose (type-safe), Haze (glass bar).
- **DI:** Hilt. **Network:** Retrofit + OkHttp + kotlinx.serialization, Coil 3 for images.
- **Offline:** Room (entity snapshot, details, pending-changes queue), `SyncManager`, `NetworkStatus`.
- **Scanner:** CameraX + zxing-cpp (default, open source) or ML Kit – chosen at build time, see *Barcode scanner engine*.

```
app/src/main/java/pl/homebox/client/
├── data/
│   ├── labels/       PDF label generation (QR codes drawn as vectors)
│   ├── local/        DataStore settings, Keystore encryption, session storage, Room database (db/)
│   ├── offline/      NetworkStatus, OfflineStore, OfflineOps (queue), SyncManager
│   ├── media/        photo processing (resize, EXIF)
│   ├── remote/       Retrofit APIs, JSON DTOs, interceptors (auth, failover, X-Tenant, connectivity)
│   └── repository/   Session, Entity, Attachment, Server, Collection, Admin repositories
├── domain/model/     models, tree builder, three-way form merge, QR parser, label formats
├── di/               Hilt modules
├── ui/               screens: login, items, locations, detail, edit, scanner, settings, admin, offline,
│                     labels (print sheet), move (bulk move mode)
└── util/             error messages, language selection (Texts, AppLanguage), Polish collation
```

Strings live in `res/values/strings.xml` (English, default) and `res/values-pl/strings.xml` (Polish).
In code use `str(R.string.x)` / `plural(...)` from `util/Texts.kt` – they also work outside Compose.
Code comments are in Polish.

### HomeBox 0.27 API notes

Things verified against a live server that are easy to get wrong:

- Everything is an **entity** (`/api/v1/entities`); whether it is a location is decided by its type (`/entity-types`, `isLocation`).
- `POST /users/login` returns the token **with** the `Bearer ` prefix; `GET /users/refresh` returns `raw` **without** it and invalidates the old token. Send `stayLoggedIn` explicitly (28-day instead of 7-day token).
- The server rejects `Content-Type: application/json; charset=utf-8` (401 on login) – send plain `application/json`.
- `GET /entities/{id}` does not include children – query `/entities?parentIds=ID` (and again with `isLocation=true` for sub-locations). `page` is required.
- `/entities/tree` includes archived entities without a flag; `includeArchived=true` (undocumented) works on the list endpoint. The app builds the tree from the full list instead.
- `PUT /entities/{id}` replaces the whole object: a missing `parentId` removes it from its box, `parentId: ""` returns 500. Dates are `YYYY-MM-DD` or `""`.
- Deleting a box does not delete its contents – they lose their location (the app offers to move them up).
- After deleting the main photo the server does not choose a new one (the app does).
- QR labels (`/labelmaker`) encode paths without a host unless a label base URL is configured: `/item/{id}`, `/location/{id}`, `/a/{assetId}`; look up asset numbers with `GET /assets/{assetId}`.
- The collection is selected with the `X-Tenant: <groupId>` header. A new collection gets the types “Item” and “Location” created by the server.
  `DELETE /groups` deletes the collection named by `X-Tenant` (owner only); the server refuses to delete a user’s only collection.
- Archiving is the `archived` flag of the full object – `PATCH` does not accept it, so the app sends `PUT` with the current state.
  `PATCH {parentId}` is enough to move an object.

## Contributing

Issues and pull requests are welcome – see [CONTRIBUTING.md](CONTRIBUTING.md).

## License

Copyright (C) 2026 HomeBox Android Client contributors

This program is free software: you can redistribute it and/or modify it under the terms of the
**GNU Affero General Public License version 3** (or any later version) as published by the Free Software
Foundation – the same license as [HomeBox](https://github.com/sysadminsmedia/homebox) itself.
It is distributed WITHOUT ANY WARRANTY. See [LICENSE](LICENSE) for the full text.

If you distribute the app (or a modified version), you must also make its source code available under the same license.

The app icon (`art/logo.svg`, generated by `art/make_icon.py`) uses the box from the HomeBox logo
by [@lakotelman](https://github.com/lakotelman) (AGPL-3.0); the robot is original artwork of this project.
