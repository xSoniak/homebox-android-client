# Changelog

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
