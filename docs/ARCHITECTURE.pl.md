# Architektura i notatki API HomeBox 0.27

[English](ARCHITECTURE.md) · **Polski** · [Powrót do README](../README.pl.md)

## Stos technologiczny

- **UI:** Jetpack Compose, Material 3, Navigation Compose (type-safe), Haze (szklany pasek nawigacji).
- **DI:** Hilt.
- **Sieć i obrazy:** Retrofit, OkHttp, `kotlinx.serialization`, Coil 3.
- **Offline i praca w tle:** Room (kopia encji, szczegóły, kolejka zmian), `SyncManager`, `NetworkStatus`, WorkManager, usługa pierwszoplanowa (`TransferService`) do pobierania i przywracania kopii zapasowych w tle.
- **Skaner:** CameraX + `zxing-cpp` (domyślnie, open source) albo ML Kit — wybierane przy kompilacji ([szczegóły](BUILDING.pl.md#silnik-skanera-kodów)).

## Struktura projektu

```text
app/src/main/java/pl/homebox/client/
├── data/
│   ├── files/        zapis do „Pobranych” (MediaStore / Downloads), usługa transferu kopii w tle
│   ├── labels/       generowanie etykiet PDF (wektorowe kody QR, układanie na arkuszu)
│   ├── local/        DataStore (ustawienia), szyfrowanie Android Keystore, sesja, baza Room (db/)
│   ├── media/        przygotowanie zdjęć (zmniejszanie, obrót EXIF)
│   ├── offline/      NetworkStatus, OfflineStore, OfflineOps (kolejka), SyncManager, BackgroundSync
│   ├── remote/       Retrofit API (HomeBoxApi, AdminApi), DTO, interceptory (auth, failover, X-Tenant, sieć/LAN)
│   └── repository/   Session, Entity, Attachment, Maintenance, Server, Collection, Admin, Account, BackupRestore
├── domain/model/     modele domenowe, budowanie drzewa, scalanie trójstronne, parser QR/zaproszeń, formaty etykiet
├── di/               moduły Hilt (App, Database, Network)
├── ui/
│   ├── login/ items/ locations/ detail/ edit/ scanner/ settings/
│   ├── bulk/         okna zmian hurtem (tagi, ilość, archiwum)
│   ├── lab/          eksperymentalne „Dodawanie ze zdjęcia” i lokalne wykrywanie obiektów
│   ├── labels/       panel „Etykiety do druku” (podgląd PDF, drukowanie, udostępnianie)
│   ├── maintenance/  dziennik konserwacji przedmiotu i lista zaplanowanych terminów
│   ├── move/         tryb przenoszenia jak w menedżerze plików („Przenieś tutaj”)
│   ├── offline/      pastylka trybu offline i podgląd kolejki zmian
│   ├── admin/        administracja serwera
│   ├── navigation/   trasy type-safe i układ z pływającym paskiem
│   ├── components/   wspólne komponenty UI (maskowanie haseł, prośba o sieć lokalną, wybór zdjęć)
│   └── theme/        kolory Material 3, motyw jasny/ciemny
└── util/             komunikaty błędów, wybór języka (Texts, AppLanguage), sortowanie po polsku
```

### Tłumaczenia i narzędzia

- Teksty UI znajdują się w `app/src/main/res/values/strings.xml` (angielski, domyślny), `values-pl/` (polski, kompletny) oraz w katalogach tłumaczeń do korekty przez społeczność: `values-de/`, `values-es/`, `values-fr/`, `values-it/`, `values-ru/`.
- W kodzie używamy `str(R.string.x)` / `plural(...)` z `util/Texts.kt` (działa też poza Compose).
- Walidacja tłumaczeń: `tools/translations.py` (testy w `tools/test_translations.py`); szczegóły w [TRANSLATING.pl.md](translations/TRANSLATING.pl.md).
- Komentarze w kodzie są po polsku.

## Notatki i pułapki API HomeBox 0.27

Zachowanie zweryfikowane na żywym serwerze HomeBox 0.27.1 (oficjalny Swagger miejscami różni się od kodu serwera):

- **Wszystko jest encją:** obiekty żyją pod `/api/v1/entities`, a o tym, czy coś jest lokalizacją, decyduje flaga `isLocation` w `/entity-types`.
- **Tokeny sesji:** `POST /users/login` zwraca token **z** prefiksem `Bearer `; `GET /users/refresh` zwraca pole `raw` **bez** prefiksu i unieważnia stary token. Trzeba jawnie wysyłać `stayLoggedIn` (28 dni zamiast 7). Kluczy API (`hb_…`) nie da się odświeżać ani wylogować przez `/users/logout`.
- **Nagłówek `Content-Type`:** serwer odrzuca `application/json; charset=utf-8` (zwraca `401` przy logowaniu) — wymagane jest czyste `application/json`.
- **Dzieci i drzewo:** `GET /entities/{id}` nie zwraca zawartości — trzeba pytać o `/entities?parentIds=ID` (oraz osobno z `isLocation=true`), parametr `page` jest wymagany. `/entities/tree` miesza zarchiwizowane obiekty bez flagi, natomiast na liście działa nieudokumentowane `includeArchived=true` — dlatego aplikacja buduje drzewo z pełnej listy.
- **PUT kontra PATCH:** `PUT /entities/{id}` podmienia cały obiekt (brak `parentId` usuwa obiekt z pudełka, `parentId: ""` daje `500`). Daty to `YYYY-MM-DD` albo `""`. Archiwizacja działa tylko przez `PUT` z flagą `archived` (`PATCH` ją ignoruje). Do przenoszenia (`PATCH {parentId}`) i zmiany ilości wystarcza `PATCH`.
- **Usuwanie pudełek i zdjęć:** `DELETE /entities/{id}` zostawia zawartość bez miejsca (aplikacja oferuje przeniesienie wyżej lub usuwanie rekurencyjne). Po usunięciu zdjęcia głównego serwer nie wybiera nowego (robi to aplikacja).
- **Etykiety QR:** `/labelmaker` koduje ścieżki bez hosta (o ile nie ustawiono URL bazowego): `/item/{id}`, `/location/{id}`, `/a/{assetId}` (numer zasobu przez `GET /assets/{assetId}`).
- **Kolekcje (`X-Tenant`):** wybraną kolekcję przekazuje nagłówek `X-Tenant: <groupId>` (lista kolekcji i dane konta lecą bez niego). `POST /groups` tworzy domyślne typy `Item` i `Location`. `DELETE /groups` usuwa kolekcję z `X-Tenant` (tylko właściciel; nie można usunąć jedynej kolekcji).
- **Rozbieżności ze Swaggerem (zweryfikowane w `routes.go`):**
  - Zmiana hasła to `PUT /api/v1/users/self/change-password` (nie `/users/change-password`, które zwraca `404`).
  - Test powiadomień to `POST /api/v1/notifiers/test` z treścią JSON `{ "url": "..." }` (nie parametr w query string).
  - `POST /api/v1/actions/wipe-inventory` usuwa **wszystkie** encje wraz z lokalizacjami niezależnie od opcji.

### Zweryfikowana tabela endpointów

| Cel | Endpoint i zweryfikowane szczegóły |
|---|---|
| Stan serwera | `GET /api/v1/status` |
| Logowanie i rejestracja | `POST /api/v1/users/login` `{username, password, stayLoggedIn}` → `{token: "Bearer …", expiresAt, attachmentToken}`; `POST /api/v1/users/register` |
| Odświeżenie tokena i wylogowanie | `GET /api/v1/users/refresh` → `{raw, expiresAt}` (bez `Bearer`, unieważnia stary token); `POST /api/v1/users/logout` |
| Lista / wyszukiwanie | `GET /api/v1/entities?q=&page=&pageSize=&tags=&parentIds=&orderBy=&orderDirection=` |
| Pełna kopia (offline / drzewo) | `GET /api/v1/entities?pageSize=1000&includeArchived=true` (+ `isLocation=true`; `includeArchived` nie ma w Swaggerze) |
| Szczegóły, ścieżka i numer zasobu | `GET /api/v1/entities/{id}`, `GET /api/v1/entities/{id}/path`, `GET /api/v1/assets/{assetId}` |
| CRUD encji | `POST /api/v1/entities`, `PUT /api/v1/entities/{id}` (pełna podmiana), `PATCH /api/v1/entities/{id}` (`{parentId}` / ilość), `DELETE /api/v1/entities/{id}` |
| Pobranie zdjęcia / załącznika | `GET /api/v1/entities/{id}/attachments/{attachmentId}` (z nagłówkiem `Authorization`) |
| Wysłanie zdjęcia / załącznika | `POST /api/v1/entities/{id}/attachments` (multipart: `file`, `type=photo\|manual\|warranty\|receipt\|attachment`, `primary`, `name`; limit ok. 11 MB) |
| Zdjęcie główne / usunięcie załącznika | `PUT /api/v1/entities/{id}/attachments/{attachmentId}` `{title, type, primary: true}`; `DELETE /api/v1/entities/{id}/attachments/{attachmentId}` |
| Typy i tagi | `GET/POST/PUT/DELETE /api/v1/entity-types`, `GET/POST /api/v1/tags`, `PUT/DELETE /api/v1/tags/{id}` |
| Konserwacja | `GET/POST /api/v1/entities/{id}/maintenance`, `PUT/DELETE /api/v1/maintenance/{id}`, `GET /api/v1/maintenance` |
| Konto i klucze API | `GET/PUT/DELETE /api/v1/users/self`, `PUT /api/v1/users/self/change-password`, `POST /api/v1/users/logout/all`, `GET/POST/DELETE /api/v1/users/self/api-keys` |
| Kolekcje i zaproszenia | `GET/POST/PUT/DELETE /api/v1/groups`, `GET /api/v1/groups/all`, `/groups/statistics`, `/groups/members`, `/groups/invitations`, `POST /api/v1/groups/invitations/{token}`, `GET /api/v1/currencies` |
| Powiadomienia i narzędzia | `GET/POST/PUT/DELETE /api/v1/notifiers`, `POST /api/v1/notifiers/test` (JSON `{url}`), `POST /api/v1/actions/*`, `GET/POST/DELETE /api/v1/group/exports`, `POST /api/v1/group/import`, `GET /api/v1/entities/export`, `GET /api/v1/reporting/bill-of-materials` |
