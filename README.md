<p align="center">
  <img src="art/logo.svg" width="112" alt="HomeBox">
</p>

# HomeBox Android Client

**English** · [Polski](README.pl.md)

Native Android client (Kotlin, Jetpack Compose, Material 3) for self-hosted [HomeBox](https://github.com/sysadminsmedia/homebox) **v0.27+**. Talks directly to the HomeBox REST API (`/api/v1/...`) and works offline. Not a WebView wrapper.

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

<sub>Demo data. Item pictures: [Noto Emoji](https://github.com/googlefonts/noto-emoji) (Apache-2.0). Polish screenshots: [README.pl.md](README.pl.md#zrzuty-ekranu).</sub>

## Highlights

- **Reliable connection & sign-in:** Two server addresses (e.g. LAN + public) with automatic failover; sign in with e-mail/password or an API key (handy for single sign-on accounts without a password).
- **Offline-first:** Full local copy on the phone. Browse, search, scan, add, edit, move, and delete without a connection; queued changes sync automatically (also in the background, optional) with three-way merge.
- **Fast cataloguing:** Search, nested location and tag filters, location tree with counts, **Add here**, **Save and add next**, camera/gallery photos (auto-resized + EXIF-rotated), PDF documents, and an opt-in **Laboratory · Add from photo (BETA)** batch tool (local detection, no AI model).
- **Bulk actions:** Long-press to select items and move them like in a file manager, edit tags (tri-state), set quantity, archive, or print labels — also offline.
- **On-device QR scanner:** CameraX + zxing-cpp (100% open source) reads angled labels, supports tap-to-focus, 1×/2×/3× zoom, flashlight, and manual asset numbers.
- **Printable QR labels (PDF):** Single label or full sheets on plain A4 (with cut lines), A4 sticker sheets, or label-printer rolls — printed via Android or shared as PDF.
- **Maintenance & value:** Per-item log of services, inspections, and replacements with rescheduling and upcoming reminders, plus an optional offline inventory value card.
- **Collections, accounts & server admin:** Switch, create, or delete collections; register or invite users by code/link/QR; manage profile, API keys, tags, types, notifiers (Shoutrrr), CSV/BOM exports, ZIP backups/restore, and repair actions (password-protected).
- **Adaptive UI:** Floating glass navigation bar (drag the tab pill), edge-to-edge layout, light/dark Material You themes, phones and tablets, portrait and landscape.

Full feature walkthrough: **[User Guide](docs/USER_GUIDE.md)**.

## Translations

Philip ([@Hellraiser28](https://github.com/Hellraiser28)) revised the AI-assisted German translation in [PR #5](https://github.com/xSoniak/homebox-android-client/pull/5). French, Spanish, Italian and Russian are preliminary machine translations. Translations may contain errors. Corrections are welcome. Missing entries use English. [Translation Guide](docs/translations/TRANSLATING.md).

## Requirements

- HomeBox server **0.27 or newer** (the API moved to `/api/v1/entities` and labels became tags in 0.27; older versions are not supported).
- Android **8.0 (API 26)** or newer.

## Installation

Download a signed APK from the [latest release](../../releases/latest) or build from source below.

| Release file | Local build file | Use for |
|---|---|---|
| `*-arm64.apk` | `app-arm64-v8a-release.apk` | Most modern phones (**recommended**, ~5 MB) |
| `*-uniwersalny.apk` | `app-universal-release.apk` | Universal – if the phone reports “app not compatible”, and older 32-bit phones (~7.5 MB) |
| `*-x86_64.apk` | `app-x86_64-release.apk` | x86-64 emulators (~5 MB) |

- **Updating:** Check the offline queue first, then install the new APK over the existing app to keep your data.
- **Signing keys:** GitHub and F-Droid use different keys. Before switching sources, sync all pending changes and verify them on the server — uninstalling clears local data.
- **Versioning:** Releases follow **YY.x.y** (year, major features, fixes — e.g. `26.1.0`, `27.1.0`). Updating over older `0.x` builds (last: `0.7.1`) works normally.

### Quick build from source

Requires **JDK 17+** (21 recommended) and Android SDK (`platforms;android-37.2`):

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest assembleRelease
```

The default build is 100% free software (`zxing-cpp`). For Android Studio setup, release signing, E2E screen tests, optional ML Kit scanner, and unsigned F-Droid builds, see **[Building & Testing](docs/BUILDING.md)**.

## First launch

> **Android 17+:** Allow **local network access** when prompted. Without it, a LAN IP or a domain resolving to a private IP on home Wi-Fi (split DNS) appears offline. You can also grant access later via **Test connection** or Android’s app permissions.

1. Enter your **Main address** (usually LAN, e.g. `http://192.168.1.10:3100`).
2. Optionally add a **Backup address** (public URL, e.g. `https://box.example.com`).
3. Tap **Test connection**, then sign in with e-mail and password — or switch to **API key**. An API key cannot be refreshed (when it expires or is deleted, the app signs out); signing out removes it from the phone only, so revoke it on the server if no longer needed.

`http://` is added automatically for IP addresses and `https://` for domains; suffixes such as `/api/v1` are stripped.

## Security and privacy

- Session tokens, API keys, and optional saved passwords (used for automatic re-login) are encrypted with AES-256 via **Android Keystore**.
- No analytics and no third-party services — the app talks only to your HomeBox server.
- Barcode scanning and photo detection run entirely on the device; scanner frames never leave the phone.
- Password and API-key fields expose only dots to accessibility services; copied invitation codes are marked sensitive in the clipboard; app data is excluded from cloud backups and phone-to-phone transfers.
- Plain HTTP is permitted for LAN servers; the app warns when a non-local address uses `http://`. Signing out deletes the token, saved password, offline copy, and unsent offline changes.

## Documentation

- **[User Guide](docs/USER_GUIDE.md)** – detailed walkthrough of offline mode, bulk actions, QR labels, maintenance, collections, invitations, Laboratory, and server administration.
- **[Building & Testing](docs/BUILDING.md)** – Android Studio, Gradle, APK install (wireless & ADB), release signing, E2E screen tests, scanner engine (`zxing` / `mlkit`), and F-Droid builds.
- **[Architecture & HomeBox 0.27 API Notes](docs/ARCHITECTURE.md)** – tech stack, package layout, verified HomeBox 0.27 endpoints, and API quirks.
- **[Translating](docs/translations/TRANSLATING.md)** – how to review or add a language.
- **[Changelog](CHANGELOG.md)** · **[Contributing](CONTRIBUTING.md)**

## License

Copyright (C) 2026–2027 HomeBox Android Client contributors

This program is free software: you can redistribute it and/or modify it under the terms of the **GNU Affero General Public License version 3** (or any later version) as published by the Free Software Foundation — the same license as [HomeBox](https://github.com/sysadminsmedia/homebox). Distributed WITHOUT ANY WARRANTY. See [LICENSE](LICENSE) for the full text.

If you distribute the app (or a modified version), you must also make its source code available under the same license.

The app icon (`art/logo.svg`, generated by `art/make_icon.py`) uses the box from the HomeBox logo by [@lakotelman](https://github.com/lakotelman) (AGPL-3.0); the robot is original artwork of this project.
