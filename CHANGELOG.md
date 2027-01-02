# Changelog

Versions are numbered **YY.x.y** since 26.1.0: year of the release, major version, fixes (previously `0.x`).

## 27.1.2
- Fix a horizontal band that obscured the sign-in form while scrolling in both light and dark themes. The gradient behind the status bar now stays at the top of the screen.

## 27.1.1
- Thanks to Philip ([@Hellraiser28](https://github.com/Hellraiser28)) for revising 499 German strings and 21 plural groups in [PR #5](https://github.com/xSoniak/homebox-android-client/pull/5). The new wording follows the HomeBox web interface and clarifies filters, collection switching and save actions.

## 27.1.0
- German, French, Spanish, Italian and Russian are preliminary machine translations and may contain errors. Native speakers are welcome to review them and suggest corrections.
- Choose a language from a scrollable sheet in Settings → Appearance. Search appears when more than eight translations are available.
- Discover additional translations from Android XML files at build time. Missing community entries use English, even offline.
- Report translation coverage and check formatting arguments in CI. See the [translation guide](docs/translations/TRANSLATING.md).

## 26.1.10
- Address [issue #3](https://github.com/xSoniak/homebox-android-client/issues/3) on Android 17 and later. HomeBox could appear offline on home Wi-Fi when a domain resolved to a local IP and the app skipped the network permission prompt.
- Check both server addresses using Android’s DNS resolver in the background. Local IPs and familiar local hostnames still work directly. HTTPS validation and HTTP warnings are unchanged.

## 26.1.9
- Add an experimental photo batch tool under **Settings → Laboratory**. It is off by default.
- Review up to 20 suggested crops, adjust frames, group similar items and choose a shared location, box or item.
- Resume unfinished batches and track offline uploads per item. Photo analysis runs locally without an AI model.

## 26.1.8
- Fix a missing **Move here** button when moving one or more items into an empty box or another item. The existing checks still prevent moving an item into itself or one of its descendants.

## 26.1.7
- Prepare for F-Droid with an unsigned universal build using ZXing and English and Polish store descriptions. The app is not yet listed on F-Droid.
- Omit Gradle dependency metadata from release APKs. GitHub builds keep the existing signing key and scanner. ML Kit remains optional for custom builds.

## 26.1.6
- Browse tags as a tree in forms, filters, bulk editing and tag administration. Search results show the parent path.
- In forms and filters, expand a branch with the arrow or tap a tag to select it independently. Selected tags stay visible when you collapse a branch.
- Long lists have a scroll indicator and reveal children when you expand a branch. Short flat lists keep their chips. Tag and location search fields share the same design in filters.

## 26.1.5
- Lists and forms scroll beneath floating headers across inventory, settings, maintenance and administration.
  Keep actions on the right even with short titles. Improve scrolling on sign-in and registration screens.
- Place Filter and Sort beside item search. Support dragging between Locations and Archive while keeping both labels visible.
- Open the print labels panel halfway without a full-screen flash while loading. Swipe up to expand it.

## 26.1.4
- **Photo uploads:** prevent automatic HTTP replays of multipart uploads when a server response is lost.
  A queued photo with uncertain delivery stays on hold. Check the server before retrying failed changes.
- **Offline edits:** save quantity changes immediately on the device, combine consecutive changes and protect
  pending details from background refreshes. Discarding a local tag also removes it from dependent changes.
- **Collections:** keep queued changes in their original collection if access is revoked. Block switching
  during a save and avoid replaying a request against the default collection.
- **Deletion:** load all pages of nested contents and check their IDs again before deleting a container with
  its contents. If the set changes, ask the user to review it again.
- **Backups and exports:** check download completeness, keep the previous file on failure and avoid stale
  notifications. Keep the destination collection if the outcome of an import is uncertain.
- Reduce database reads when browsing large collections. Add tests for database migration, queue recovery,
  interrupted transfers, upload replay protection and a 50,000-entry inventory.

## 26.1.3
- **Draggable tab pill:** the highlighted pill in the navigation bar can be dragged with a finger along the bar
  (bottom bar in portrait, side bar in landscape). While dragging it shrinks to icon size and the phone ticks on each
  tab; letting go opens the tab under the finger. Tapping a tab works as before.

## 26.1.2
- **Backups download and restore in the background:** leaving the app no longer interrupts a large backup (a few
  hundred MB take minutes). Progress is shown in a notification, and when it finishes a notification says where the
  file is (tap to open it / the Downloads folder) or that the restore is done. Uses a foreground service
  (`dataSync`); Android 13+ asks for permission to show notifications the first time – without it the transfer still
  continues, only the progress is not visible.
- New switch in **Administration → Tools → Backups: “Download and restore in the background”** (on by default).
  Off = no background service; the app has to stay open until the transfer finishes.
- Navigation: the selected tab is no longer read from an internal Navigation-library API (could break on a library
  update); behaviour is unchanged.
- CI: Android lint runs on every build and stops it on errors.

## 26.1.1
- Fixed: **backups and CSV exports were hard to find or did not arrive.** They were handed to the system download
  manager, which runs outside the app: it shows the file under a title (“HomeBox backup”) instead of its name, does
  not know the backup server address, and on Android 17 lacks the local-network permission – so a download from a
  home-network server could fail silently. The app now downloads the file itself and saves it to the phone's
  **Downloads** folder under its real name (e.g. `homebox-backup-2026-12-03.zip`), with progress on the Tools screen
  and **Open** / **Show in Downloads** buttons when done.
- **Save attachments to Downloads:** documents (manuals, receipts, PDFs) on the item screen have a new
  “Save to Downloads” button; after saving, the message offers to open the file.
- CI: GitHub Actions updated to versions running on Node 24 (Node 20 is being retired).

## 26.1.0
- **Passwords hidden from accessibility services:** password and API-key fields used to expose the typed text to
  any app with accessibility access (they were only masked on screen). They now report only dots, like standard
  Android password fields – in every password field (sign-in, registration, Administration unlock, password
  change, collection password prompts).
- Invitation codes copied to the clipboard are marked as **sensitive** (Android 13+ hides them in the clipboard
  preview and keyboards do not suggest them later).
- App data (session, saved password, offline copy) is excluded from **phone-to-phone transfers** on Android 12+ too –
  `allowBackup="false"` alone only covered cloud backups.
- Fixed: right after signing in, the **offline copy was not downloaded** until the next app start (or until the
  Locations tab was opened) – going offline straight after signing in left no offline data, and the inventory value
  card stayed hidden.
- Floating buttons (“Add”, “New location”, “Add here”, …) now have an accessible name – Material hid their label from
  accessibility services.
- **Screen tests** (`app/src/androidTest`): sign-in with password and API key, wrong password, adding an item,
  adding an item offline and sending it when the connection is back – against a real HomeBox server; CI runs them
  with the official HomeBox 0.27.1 binary.
- **SPDX license headers** in all source files (checked in CI).
- **Screenshots** in the README (English and Polish, demo data).

## 0.7.1
- **Much better scanner:** codes are now read with zxing-cpp (Apache-2.0, still fully open source) instead of ZXing
  for Java. Labels seen at a steep angle are read reliably – in a test with tilted QR labels the old engine stopped
  reading at about 50°, the new one still reads at 65°. Blurry and small codes are also read better; the camera
  analyses 1920×1080 instead of 1280×720.
- **Tap to focus** in the scanner (with a focus ring) and **zoom buttons 1× / 2× / 3×** under the viewfinder (shown
  when the camera supports zoom; pinch to zoom also works) – handy for small or distant labels.
- APKs grow to about 5 MB (universal about 7.5 MB) because of the native scanner library.

## 0.7.0
- **Fully open source:** the QR/barcode scanner now uses ZXing (Apache-2.0) instead of Google ML Kit, so the app
  contains no proprietary libraries. APKs shrink from ~10–26 MB to ~4 MB. Recognized codes are unchanged
  (QR, Data Matrix, Code 128, EAN-13, EAN-8, UPC-A), including barcodes held sideways and inverted QR codes.
- ML Kit can be switched back at build time with `homebox.scanner=mlkit` in `gradle.properties` (see README).
- **Bulk edit** for selected items (⋮ menu in selection mode, on the item list and inside a box): add/remove **tags**
  (tri-state – tags only some items have stay untouched; a new tag can be created on the spot), set the **quantity**,
  **archive**. Works offline – the change is queued as one entry and sent object by object (progress is saved,
  objects deleted meanwhile are skipped).
- **Maintenance log** per item (HomeBox maintenance API): done and planned entries with date, cost and notes; add,
  edit, delete; “Done” can schedule the next one in 1/3/6/12 months. A card above the item list shows overdue and
  upcoming (7 days) maintenance and opens the list of everything planned in the collection.
- **Inventory value** card above the item list (Settings → Features, off by default): total value, items with a
  price and the most valuable places including nested boxes. Computed on the phone from the offline copy (purchase
  price is now stored there – database migration keeps queued offline changes).
- **“Send in the background”** switch (Settings → Offline mode, on by default). When off, nothing runs in the
  background: no WorkManager job, and the queue is sent only while the app is on screen.
- **Sign in with an API key** – a separate “Password / API key” option on the login screen (useful for SSO accounts
  without a password). The key is stored encrypted, is never “refreshed” or logged out on the server, and an
  expired or deleted key signs the app out with a clear message. Administration unlock accepts the password or the
  same key. The login screen remembers the last used method.
- Purchase price in item details is shown in the collection's currency.

## 0.6.1
- Administration → Collection → “New invitation” now also shows the invitation link and its QR code (like the
  invitation from Locations), so another person can scan it with the app's scanner and join the collection.

## 0.6.0
- **Create an account** from the login screen (“No account? Create one”): name, e-mail, password and an optional
  invitation code or link. The app checks whether the server allows registration – if not, the code is required.
  Clear messages for a taken e-mail, a wrong or used code, a too short password and the server's rate limit.
- A new account without a code gets its collection prepared in the app language: collection name, currency from
  the phone's region, object types (with Box) and the server's sample rooms and tags translated.
- **Invite people** to the current collection (Locations → collection → “Invite”): number of people, validity,
  then the code, a link (`…/?token=CODE`, also opens registration on the HomeBox website) and a QR code; copy or share.
- **Join a collection with a code** (Locations → collection → “Join with code”) – code or the whole link; the app
  switches to the joined collection. The scanner recognizes invitation QR codes and offers to join.
- **Restore a backup from a file** (Administration → Tools → Backups → “Restore from file…”): the ZIP is uploaded
  (streamed, with progress) into a new collection – the server only accepts backups into an empty collection,
  so existing data is never touched. Damaged files get a clear message and the empty collection is removed.
- Fixed: **changing the password** never worked – HomeBox 0.27 moved the endpoint to `/users/self/change-password`
  (its API docs still show the old path). A wrong current password now gets a clear message; new passwords need
  at least 6 characters (the server does not check this when changing).
- Fixed: the **notifier test** sent from the edit dialog failed (the server reads the URL from the request body)
  and its result was hidden behind the dialog – now shown inside it.
- Wipe inventory: HomeBox 0.27 always deletes locations too, so the misleading “Also delete locations” option was
  removed and the warning says so. The confirmation word may be typed without Polish letters; checkbox rows toggle
  when tapping their label.
- Fixed: after “Log out everywhere” or a deleted account, logging in with another account kept the previous
  account's collection (“no access” errors). When the server denies access to the chosen collection (e.g. you were
  removed from it), the app now falls back to your default collection automatically.
- Fixed: Administration stayed unlocked after logging out and in again (also with another account).
- The remove button is hidden next to your own account in the members list (the server does not allow it).

## 0.5.0
- Android 17: request the new “local network access” permission (`ACCESS_LOCAL_NETWORK`) – without it the LAN server
  address did not respond and the app fell back to the public address. Warning with an “Allow” button when it is missing.
- License changed from MIT to **AGPL-3.0** (same as HomeBox; the app icon uses the HomeBox logo).
- Multi-select (long press, or the select button next to a box’s contents) with bulk **Move**: choose the target
  in the Locations tab and confirm with “Move here” at the top of the box/room screen. Works offline (queued).
- Printable **QR labels** as PDF: single label from the ⋮ menu, or labels for all selected objects; A4 sheet formats
  and label-printer formats, skip used fields, cut lines, preview; print or share.
- **Archive** tab in Locations with restore and undo; archive/restore from the ⋮ menu. Works offline (queued).
- Delete collections from the collection list (✕); creating and deleting a collection require the account password.
- Labels: number of copies (for all or per label), plain A4 paper with mixed label sizes
  (small 50 × 25 mm up to XL 148 × 105 mm, cut lines), new A4 sheet with 40 small labels.
- Delete a box or location **together with everything inside** (nested boxes and archived items too),
  with a separate warning showing how many objects will be deleted.
- A detail screen of an object deleted in the meantime shows a message instead of stale data.
- Offline changes are sent in the background (WorkManager) as soon as the network is back – also when the app is closed.
- Add PDF documents (manual, receipt, warranty, other) to an item from the phone; delete attachments.
- Tapping the label of “Remember password” toggles it (login screen and settings).
- New app icon: the HomeBox box with a little robot peeking out (`art/make_icon.py`).
- No separate 32-bit APK any more – old 32-bit phones use the universal APK.

## 0.4.0
- Collections: switch between HomeBox collections and create new ones from the Locations tab
  (localized default object types, currency copied from the current collection).
- English translation; language selection System / Polski / English.
- Dates formatted according to the app language.

## 0.3.0
- Server administration with password re-authentication: account, collection, notifiers,
  object types, tags, tools (export, backups, data repairs).

## 0.2.0
- Offline mode with a queue of pending changes and automatic synchronization.
- “Add here” button in boxes and locations, “Save and add next” in the form.
- Flashlight icon shows on/off state by colour.

## 0.1.0
- First version: login with two server addresses and failover, items, locations tree, filters,
  details with photos, add/edit/delete, camera and gallery photos, QR label scanner.
