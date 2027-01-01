# User Guide

**English** · [Polski](USER_GUIDE.pl.md) · [Back to README](../README.md)

Complete guide to using the HomeBox Android Client.

## Contents

- [Connection & Sign-in](#connection--sign-in)
- [Navigation & Interface](#navigation--interface)
- [Items, Locations & Tags](#items-locations--tags)
- [Adding Items & Photos](#adding-items--photos)
- [Laboratory · Add from photo (experimental)](#laboratory--add-from-photo-experimental)
- [Offline Mode & Background Sync](#offline-mode--background-sync)
- [Bulk Actions & Moving](#bulk-actions--moving)
- [Deleting Boxes & Archive](#deleting-boxes--archive)
- [Printable QR Labels (PDF)](#printable-qr-labels-pdf)
- [QR Label Scanner](#qr-label-scanner)
- [Maintenance Log & Inventory Value](#maintenance-log--inventory-value)
- [Collections, Accounts & Invitations](#collections-accounts--invitations)
- [Server Administration](#server-administration)
- [Languages & Security](#languages--security)

---

## Connection & Sign-in

### Server addresses & automatic failover

You can configure a **Main address** (usually LAN, e.g. `http://192.168.1.10:3100`) and an optional **Backup address** (public URL, e.g. `https://box.example.com`).

- The app tries the last working address first.
- If the server does not respond within **4 seconds**, the request fails over to the second address, which becomes active.
- After a network change (for example, returning to home Wi-Fi), the app starts from the main address again.
- Failover happens only on connection errors — an HTTP error from the server (such as `500`) means the server is reachable, so the app does not switch.
- Addresses are editable anytime in **Settings** without rebuilding the app. `http://` is added automatically for IPs, `https://` for domains, and trailing `/api/v1` paths are stripped.

> **Android 17 and later:** The system may require **local network access** for either address, including domains that resolve to a private IP on home Wi-Fi (split DNS). If HomeBox appears offline, tap **Test connection** on that network and allow access, or grant it in Android’s app permissions.

### Password vs API key

Sign in with your HomeBox e-mail and password, or switch to **API key** (a separate selector on the login screen) — handy for single sign-on (SSO) accounts that have no password.

- Create a key on the HomeBox web UI (*Profile → API keys*) or in **Administration → Account**.
- API keys cannot be refreshed: when a key expires or is revoked, the app signs out and asks for a new one.
- Signing out removes the key from the phone only; revoke it on the server if you no longer need it.

---

## Navigation & Interface

- **Floating “glass” navigation bar:** On phones in portrait, a translucent capsule floats at the bottom while content scrolls underneath; the circular 🔍 button jumps to **Items** and focuses search immediately. In landscape or on tablets, the bar stands vertically on the left edge.
- **Draggable tab pill:** Drag the highlighted tab pill along the bar — the phone ticks gently on each tab and opens the tab under your finger when released. Tapping works as usual.
- **Edge-to-edge screens:** Lists and forms scroll beneath floating headers. Back and the title stay on the left, while actions (Edit, More `⋮`) stay on the right. In **Items**, **Filter** and **Sort** sit beside the search bar.
- **Locations & Archive:** Drag the active tab or tap either label to switch views; both labels stay visible.
- **Themes:** Light and dark themes with Material You dynamic colours.

---

## Items, Locations & Tags

- **Items:** Search, infinite scrolling, sorting, and filtering by location (including nested boxes) and tags (any/all matching).
- **Locations:** Tree of rooms and boxes with item counts and diacritics-insensitive search.
- **Tag hierarchy:** In forms and filters, tap the arrow to expand child tags or tap the name to select just that tag. Search results show the full parent path. Selected tags stay visible above the tree even when branches are collapsed. Short flat lists (up to 8 tags) appear as chips.
- **Details:** Photos (zoom, set main photo, delete), description, quick quantity stepper, tags, custom fields, purchase & warranty details, and attachments.

---

## Adding Items & Photos

### Fast cataloguing

- **Add here:** Inside any room or box (even an empty one), tap **+ Add here** to open the form with that location pre-selected. Switch the object type (Item / Box / Location) at the top of the form.
- **Save and add next:** At the bottom of the form above the keyboard, this saves and clears the form while keeping the location, type, and tags, returning the cursor to the name field. A counter at the top shows what was added last and how many items are in the batch.

### Photos & PDF documents

- **Sources:** System camera or system photo picker (up to 10 photos at once, without granting access to the entire gallery).
- **Resizing:** Photos are resized to 2560 px (~1 MB) and rotated according to EXIF by default (configurable in **Settings → Photos**). Files exceeding the server’s ~11 MB limit are always resized.
- **Managing photos:** In full-screen view, ⭐ sets the main photo (thumbnail in lists) and 🗑 deletes it. Photos taken offline appear in details as pending upload.
- **PDF documents:** Add manuals, receipts, and warranties from the phone (online only), open them in a PDF viewer, save them to the phone’s **Downloads** folder, or delete them.

---

## Laboratory · Add from photo (experimental)

This feature is **off by default**. Enable **Settings → Laboratory → Add from photo · BETA**. In **Items**, tap **Add → Add from photo** (or start from **Add here** inside a location, box, or item to pre-select the destination for the whole batch).

1. Take a photo or pick one from the gallery. Space objects apart on a plain surface.
2. Review up to 20 suggested frames. Drag a corner to resize, move a frame, or draw a missing one. You can undo changes or run detection again. Glass, reflections, and touching objects can confuse detection.
3. Create the queue, verify the destination, and review each crop before saving. Names and counts are suggestions. Group similar items or save them separately.

Detection runs locally on the phone without an AI model. The app keeps a local working copy and drafts so you can resume later. Saving sends the selected crop (everything visible inside the frame) to your HomeBox server; offline saves wait for sync. Turning the feature off hides the session. **Delete session** removes local drafts and working images while keeping already-saved items and pending uploads.

---

## Offline Mode & Background Sync

- **Local copy:** The phone stores a snapshot of the active collection (items, location tree, tags, details, and thumbnails on Wi-Fi) and refreshes it in the background. Use **Settings → Offline mode → Download everything now** before going somewhere without reception (e.g. a basement), especially on mobile data.
- **Working offline:** An **Offline mode** pill appears at the top. Browsing, searching, filtering, QR scanning, and changes (add, edit, quantity, move, bulk changes, delete, photos, new tags) all work offline. Pending objects show a `☁↑` icon, and the pill displays the pending count. Temporary IDs are remapped on upload, so you can create a box offline and immediately put items inside it.
- **Three-way merge:** When reconnected, queued operations sync in order. Edits merge against the current server state so only the fields you actually changed are overwritten.
- **Preventing duplicates:** Tap the offline pill to inspect pending changes. If a response was lost during a file upload, the app blocks automatic replay. When an item, tag, or photo upload is unconfirmed, check the server before tapping *Retry failed* (which retries all paused items and can create duplicates).
- **Background sync:** Enabled by default (**Settings → Offline mode → Send in the background**), sending queued changes even when the app is closed. Turn it off to sync only while the app is open.
- **Limits offline:** Setting the main photo and deleting photos require a connection. PDF attachments open offline only if previously opened once. Signing out clears the offline copy and unsent changes (with a warning if items are pending).

---

## Bulk Actions & Moving

Long-press an item in **Items** or inside a box/location (or tap ☑ next to *Contents*), tap more cards to select them (the *select all* icon at the top selects the whole list; `✕` or **Back** exits selection), and open `⋮`:

- **Move:** Works like a file manager. The app switches to **Locations** with a top bar showing *Moving: N objects* (*Cancel* to abort). Browse to any room, box (including an empty one), or another item and tap **Move here** at the top (placed high intentionally to prevent accidental taps). A box cannot be moved into itself or its own descendants. Single items can be moved the same way from `⋮ → Move`.
- **Tags…:** Tri-state tag list — `✓` adds to all selected, unchecked removes from all, `–` leaves mixed tags untouched. You can also create a new tag directly.
- **Quantity…:** Sets the same quantity for all selected items.
- **Archive:** Archives selected items with confirmation (restore from **Locations → Archive**).
- **Labels:** Opens the printable QR label sheet for the selected items.

All bulk actions work offline and queue as a single pending entry.

---

## Deleting Boxes & Archive

### Deleting containers

When deleting a non-empty box or location, choose one of three options:
1. **Move contents up** (default),
2. **Leave contents without a location**, or
3. **Delete with everything inside** (recursively removes nested boxes and archived items from deepest first, after an extra confirmation showing the exact object count).

### Archive

- **Archive an object:** Open details → `⋮ → Archive`. The object disappears from lists, search, and the tree without being deleted.
- **Restore:** Open **Locations → Archive** (searchable) and tap **Restore** (with temporary Undo), or restore from the *Archived* banner in details. Works offline.

---

## Printable QR Labels (PDF)

Generate labels from `⋮ → Print label` (single item/box/location) or from bulk selection (`⋮ → Print labels`). The panel opens halfway up the screen — swipe up to expand settings, PDF preview, and print actions.

- **Label contents:** QR code, name, asset number (`#000-123`), and location path (e.g. `Garage › Shelf`).
- **Formats:**
  - Plain A4 paper with mixed sizes (S `50 × 25 mm`, M `70 × 37 mm`, L `105 × 74 mm`, XL `148 × 105 mm`) and optional cut lines,
  - A4 sticker sheets (`40 × 52.5 × 29.7 mm`, `24 × 70 × 37 mm`, `8 × 105 × 74 mm`),
  - Label printers (`62 × 29 mm`, `50 × 30 mm`, one label per page).
- **Copies & layout:** Set copies globally or per label (`0` to skip), skip already-used sticker slots on partially used sheets, and toggle cut borders. Last-used settings are remembered.
- **QR format:** Matches HomeBox labels (`/item/<id>`, `/location/<id>`). Includes the server URL by default (preferring `https://`) so the phone’s stock camera can open the web page; the app scanner reads both forms.
- **Output:** **Print** opens the Android print dialog (network printer or *Save as PDF*); **Share PDF** sends the file to another app (e.g. a label printer app). For label printer formats, select the paper size in the print dialog or in your printer app. Labels are built from the offline copy; items created offline can be printed once synced.

---

## QR Label Scanner

- Point the camera in the **Scanner** tab at any HomeBox QR label (`/item/…`, `/location/…`, `/a/000-123`, with or without a domain, or a bare asset number) to open it — works offline too.
- **Controls:** Tap to focus, `1×`/`2×`/`3×` zoom buttons (when supported by the camera), flashlight toggle (grey = off, white = on; shown only on phones with a flash), and `⌨` for manual asset number entry (e.g. `000-123`).
- **Other barcodes:** Scanning a product barcode offers to search for it among your items.
- **Privacy & engine:** Powered by on-device **zxing-cpp** (Apache-2.0) — reads angled, small, or slightly blurry labels reliably without sending camera frames anywhere. (Custom builds can opt into ML Kit; see [Building](BUILDING.md#barcode-scanner-engine).)

---

## Maintenance Log & Inventory Value

### Maintenance log

- Open the **Maintenance** section in item details to view the next due date and full log of services, inspections, and replacements (completed or scheduled entries, cost, notes).
- Tapping **Done** on a scheduled entry stamps today’s date and offers one-tap rescheduling in **1, 3, 6, or 12 months**.
- Overdue items and entries due within 7 days appear in a card above **Items**; tap it (or go to **Settings → Features → Scheduled maintenance**) for the full collection schedule.
- The HomeBox server can send due-date alerts via **Administration → Notifiers**.
- Requires a server connection. Can be hidden in **Settings → Features → Maintenance**.

### Inventory value

Enable in **Settings → Features → Inventory value** (off by default). Shows a card above **Items** with total value (`purchase price × quantity`, excluding archived items — matching the HomeBox server) and the count of priced items. Expand it to see the highest-value places (including nested boxes) and tap any place to filter the list. Computed locally from the offline copy, so it works offline.

---

## Collections, Accounts & Invitations

### Collections

A collection is a separate HomeBox group (e.g. a second home) with its own locations, items, tags, and types.

- **Switch:** Tap the collection button above the tree in **Locations** (e.g. `🏠 Home ▾`). Switching updates items, tree, scanner, forms, and Administration.
- **Create / Delete:** Available from the same sheet; both require your password (only the owner can delete, and not the account’s sole collection). If you delete the currently open collection, the app switches to your default collection. New collections inherit the current currency and receive basic types (*Location*, *Item*, *Box*). Collections created on the web without types show a **Create basic types** card.
- **Offline & lost access:** The offline copy holds one active collection; pending changes must be synced or discarded before switching. If access to the active collection is revoked, the app preserves its queue and photos locally until access is restored (signing out discards them).

### Accounts & invitations

- **Create account:** On the login screen, tap **Create account** (name, e-mail, password ≥ 6 chars, optional invite code). Without a code, the app creates a new collection using your phone’s regional currency and localized default types/rooms/tags. With an invite code, the account joins the inviter’s collection directly. Even when server registration is disabled (`HBOX_OPTIONS_ALLOW_REGISTRATION=false`), the app detects it and allows registering with an invite code.
- **Invite others:** **Locations → collection name → Invite** (owner only) — choose usage count and expiry (`1 / 7 / 30` days) to get a one-time code, web link (`server/?token=CODE`), and QR code.
- **Join a collection:** **Locations → collection name → Join with code** (paste the code or full link), or scan the invitation QR code in the **Scanner** tab.

---

## Server Administration

Open **Settings → Server administration → Open administration**. Requires re-entering your password (or the active API key for key-based sessions). Access stays unlocked for **10 minutes** of activity and locks after **2 minutes** in the background, or immediately via the lock icon. Requires a server connection.

| Section | Capabilities |
|---|---|
| **Account** | Edit name and e-mail, change password (updates saved password automatically), manage API keys (token shown once), sign out all devices, delete account (confirm with `DELETE`) |
| **Collection** | Name and currency, statistics, members (remove others), invitations (code shown once), list of your collections |
| **Notifiers** | Add, edit, toggle, test, and delete Shoutrrr URLs (ntfy, Telegram, Discord, Gotify, e-mail, etc.) |
| **Object types** | Add, rename, mark as location, delete |
| **Tags** | Name, colour, parent tag (hierarchy), delete |
| **Tools** | Export items CSV and bill of materials to **Downloads** (under their real filenames, with *Open* / *Show in Downloads*); ZIP backups (create, download to **Downloads** — also in the background with a progress notification via **Download and restore in the background** — delete, **restore from file** into a new collection without touching existing data); data repairs (asset IDs, thumbnails, primary photos, dates, import refs); wipe inventory — deletes all items **and locations** (confirm with `DELETE`) |

CSV import and templates remain on the HomeBox web UI.

---

## Languages & Security

- **Languages:** Choose *System* (default) or any bundled language in **Settings → Appearance → Language** (takes effect immediately; on Android 13+, also available in system settings under **Apps → HomeBox → Language**). Philip ([@Hellraiser28](https://github.com/Hellraiser28)) revised the AI-assisted German translation in [PR #5](https://github.com/xSoniak/homebox-android-client/pull/5). French, Spanish, Italian and Russian are preliminary machine translations. Translations may contain errors. Corrections are welcome. Missing entries use English. [Translation guide](translations/TRANSLATING.md).
- **Security:** Session tokens, API keys, and optional saved passwords (used for automatic re-login; never stored in source code, erased immediately when *Remember password* is turned off) are encrypted with AES-256 in **Android Keystore**. Password and API-key inputs expose only dots to accessibility services; copied invite codes carry `EXTRA_IS_SENSITIVE` (Android 13+ hides them from the clipboard preview and keyboards do not suggest them later); cloud backup and phone-to-phone transfer are disabled (`allowBackup=false` + Android 12+ extraction rules).
