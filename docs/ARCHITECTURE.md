# Architecture & HomeBox 0.27 API Notes

**English** · [Polski](ARCHITECTURE.pl.md) · [Back to README](../README.md)

## Tech stack

- **UI:** Jetpack Compose, Material 3, Navigation Compose (type-safe), Haze (glass navigation bar).
- **DI:** Hilt.
- **Network & images:** Retrofit, OkHttp, `kotlinx.serialization`, Coil 3.
- **Offline & background:** Room (entity snapshot, details, pending-changes queue), `SyncManager`, `NetworkStatus`, WorkManager, Foreground Service (`TransferService`) for background backup transfers.
- **Scanner:** CameraX + `zxing-cpp` (default, open source) or ML Kit — chosen at build time ([details](BUILDING.md#barcode-scanner-engine)).

## Package layout

```text
app/src/main/java/pl/homebox/client/
├── data/
│   ├── files/        downloads saver (MediaStore / Downloads), background backup transfer service
│   ├── labels/       PDF label generation (vector QR codes, sheet packing)
│   ├── local/        DataStore settings, Android Keystore encryption, session storage, Room DB (db/)
│   ├── media/        photo processing (resize, EXIF rotation)
│   ├── offline/      NetworkStatus, OfflineStore, OfflineOps (queue), SyncManager, BackgroundSync
│   ├── remote/       Retrofit APIs (HomeBoxApi, AdminApi), DTOs, interceptors (auth, failover, X-Tenant, connectivity/LAN)
│   └── repository/   Session, Entity, Attachment, Maintenance, Server, Collection, Admin, Account, BackupRestore
├── domain/model/     domain models, tree builder, three-way form merge, QR/invite parser, label formats
├── di/               Hilt modules (App, Database, Network)
├── ui/
│   ├── login/ items/ locations/ detail/ edit/ scanner/ settings/
│   ├── bulk/         bulk tag / quantity / archive dialogs
│   ├── lab/          experimental "Add from photo" batch workflow and local object detection
│   ├── labels/       printable QR label sheet panel (preview, print, share)
│   ├── maintenance/  per-item maintenance log and collection-wide scheduled list
│   ├── move/         file-manager-style bulk and single move mode
│   ├── offline/      offline status pill and pending queue screen
│   ├── admin/        server administration screens
│   ├── navigation/   type-safe routes and floating navigation scaffold
│   ├── components/   shared UI components (secrets masking, local network prompt, photo picker)
│   └── theme/        Material 3 colours, light/dark themes
└── util/             localized error messages, language handling (Texts, AppLanguage), Polish collation
```

### Localization & tools

- Strings live in `app/src/main/res/values/strings.xml` (English, default), `values-pl/` (Polish, complete), and community-reviewable translations in `values-de/`, `values-es/`, `values-fr/`, `values-it/`, `values-ru/`.
- In code, use `str(R.string.x)` / `plural(...)` from `util/Texts.kt` (works outside Compose as well).
- Translation validation script: `tools/translations.py` (tests in `tools/test_translations.py`); see [TRANSLATING.md](translations/TRANSLATING.md).
- Source code comments are in Polish.

## HomeBox 0.27 API notes

Behaviour verified against a live HomeBox 0.27.1 server (the upstream Swagger spec does not always match reality):

- **Unified entities:** Everything is an entity (`/api/v1/entities`); whether it acts as a location is controlled by its entity type (`/entity-types`, `isLocation`).
- **Auth tokens:** `POST /users/login` returns the token **with** the `Bearer ` prefix; `GET /users/refresh` returns `raw` **without** it and invalidates the old token. Send `stayLoggedIn` explicitly (28-day vs 7-day token). API keys (`hb_…`) cannot be refreshed or logged out via `/users/logout`.
- **Content-Type:** The server rejects `Content-Type: application/json; charset=utf-8` (returns `401` on login) — send plain `application/json`.
- **Children & tree:** `GET /entities/{id}` does not include children — query `/entities?parentIds=ID` (and again with `isLocation=true` for sub-locations); `page` is required. `/entities/tree` mixes in archived entities without a flag, whereas `includeArchived=true` (undocumented) works on the list endpoint — the app builds the tree locally from the full list.
- **PUT vs PATCH:** `PUT /entities/{id}` replaces the whole object (omitting `parentId` removes it from its box; `parentId: ""` returns `500`). Dates must be `YYYY-MM-DD` or `""`. Archiving requires `PUT` with the `archived` flag (`PATCH` ignores it). Moving (`PATCH {parentId}`) or changing quantity works with `PATCH`.
- **Deleting containers & photos:** `DELETE /entities/{id}` leaves child items without a location (the app handles moving up or recursive deletion). Deleting the primary photo does not auto-select a new one (the app picks one).
- **QR labels:** `/labelmaker` encodes hostless paths unless a base URL is configured: `/item/{id}`, `/location/{id}`, `/a/{assetId}` (resolve asset numbers via `GET /assets/{assetId}`).
- **Collections (`X-Tenant`):** Selected via the `X-Tenant: <groupId>` header (account and group-list calls omit it). `POST /groups` auto-creates `Item`/`Location` types. `DELETE /groups` deletes the tenant collection (owner only, cannot delete the sole collection).
- **Swagger mismatches verified in `routes.go`:**
  - Password change is `PUT /api/v1/users/self/change-password` (not `/users/change-password`, which returns `404`).
  - Notifier test is `POST /api/v1/notifiers/test` with a JSON body `{ "url": "..." }` (not a query parameter).
  - `POST /api/v1/actions/wipe-inventory` deletes **all** entities including locations regardless of flags.

### Verified endpoint summary

| Purpose | Endpoint & verified details |
|---|---|
| Server status | `GET /api/v1/status` |
| Sign-in & registration | `POST /api/v1/users/login` `{username, password, stayLoggedIn}` → `{token: "Bearer …", expiresAt, attachmentToken}`; `POST /api/v1/users/register` |
| Token refresh & logout | `GET /api/v1/users/refresh` → `{raw, expiresAt}` (no `Bearer`, invalidates old token); `POST /api/v1/users/logout` |
| Entities list / search | `GET /api/v1/entities?q=&page=&pageSize=&tags=&parentIds=&orderBy=&orderDirection=` |
| Full snapshot (offline / tree) | `GET /api/v1/entities?pageSize=1000&includeArchived=true` (+ `isLocation=true`; `includeArchived` is undocumented) |
| Entity details, path & asset | `GET /api/v1/entities/{id}`, `GET /api/v1/entities/{id}/path`, `GET /api/v1/assets/{assetId}` |
| Entity CRUD | `POST /api/v1/entities`, `PUT /api/v1/entities/{id}` (full replace), `PATCH /api/v1/entities/{id}` (`{parentId}` / quantity), `DELETE /api/v1/entities/{id}` |
| Download attachment | `GET /api/v1/entities/{id}/attachments/{attachmentId}` (with `Authorization` header) |
| Upload attachment | `POST /api/v1/entities/{id}/attachments` (multipart: `file`, `type=photo\|manual\|warranty\|receipt\|attachment`, `primary`, `name`; limit ~11 MB) |
| Set main photo / delete attachment | `PUT /api/v1/entities/{id}/attachments/{attachmentId}` `{title, type, primary: true}`; `DELETE /api/v1/entities/{id}/attachments/{attachmentId}` |
| Types & tags | `GET/POST/PUT/DELETE /api/v1/entity-types`, `GET/POST /api/v1/tags`, `PUT/DELETE /api/v1/tags/{id}` |
| Maintenance | `GET/POST /api/v1/entities/{id}/maintenance`, `PUT/DELETE /api/v1/maintenance/{id}`, `GET /api/v1/maintenance` |
| Account & API keys | `GET/PUT/DELETE /api/v1/users/self`, `PUT /api/v1/users/self/change-password`, `POST /api/v1/users/logout/all`, `GET/POST/DELETE /api/v1/users/self/api-keys` |
| Collections & invitations | `GET/POST/PUT/DELETE /api/v1/groups`, `GET /api/v1/groups/all`, `/groups/statistics`, `/groups/members`, `/groups/invitations`, `POST /api/v1/groups/invitations/{token}`, `GET /api/v1/currencies` |
| Notifiers & tools | `GET/POST/PUT/DELETE /api/v1/notifiers`, `POST /api/v1/notifiers/test` (JSON `{url}`), `POST /api/v1/actions/*`, `GET/POST/DELETE /api/v1/group/exports`, `POST /api/v1/group/import`, `GET /api/v1/entities/export`, `GET /api/v1/reporting/bill-of-materials` |
