<p align="center">
  <img src="art/logo.svg" width="112" alt="HomeBox">
</p>

# HomeBox – klient na Androida

[English](README.md) · **Polski**

Natywny klient na Androida (Kotlin, Jetpack Compose, Material 3) dla self-hostowanego [HomeBox](https://github.com/sysadminsmedia/homebox) **v0.27+**. Łączy się bezpośrednio przez REST API (`/api/v1/...`) i działa offline. Nie jest nakładką WebView.

> Nieoficjalny klient – niezwiązany z projektem HomeBox.

## Zrzuty ekranu

<p align="center">
  <img src="docs/screenshots/pl/01-login-light.png" width="23%" alt="Ekran logowania">
  <img src="docs/screenshots/pl/02-items-light.png" width="23%" alt="Lista przedmiotów z kartami konserwacji i wartości">
  <img src="docs/screenshots/pl/03-locations-light.png" width="23%" alt="Drzewo lokalizacji">
  <img src="docs/screenshots/pl/09-tags-light.png" width="23%" alt="Filtry z hierarchią tagów i wyszukiwaniem lokalizacji">
</p>
<p align="center">
  <img src="docs/screenshots/pl/04-box-dark.png" width="23%" alt="Zawartość pudełka">
  <img src="docs/screenshots/pl/05-item-dark.png" width="23%" alt="Szczegóły przedmiotu">
  <img src="docs/screenshots/pl/08-label-preview-dark.png" width="23%" alt="Podgląd arkusza etykiet QR">
</p>

<sub>Dane przykładowe. Obrazki przedmiotów: [Noto Emoji](https://github.com/googlefonts/noto-emoji) (Apache-2.0). Zrzuty po angielsku: [README.md](README.md#screenshots).</sub>

## Najważniejsze funkcje

- **Dwa adresy serwera i elastyczne logowanie:** automatyczne przełączanie między adresem domowym (LAN) a publicznym; logowanie e-mailem i hasłem albo kluczem API (wygodne przy kontach SSO bez hasła).
- **Tryb offline:** pełna kopia inwentarza w telefonie. Przeglądaj, szukaj, skanuj, dodawaj, edytuj, przenoś i usuwaj bez zasięgu — kolejka zmian wysyła się sama (także w tle, opcjonalnie) ze scalaniem trójstronnym.
- **Szybkie katalogowanie:** wyszukiwanie, filtry po drzewie lokalizacji i hierarchii tagów, przyciski **Dodaj tutaj** i **Zapisz i dodaj następny**, zdjęcia z aparatu/galerii (automatyczne zmniejszanie + EXIF), dokumenty PDF oraz opcjonalne **Laboratorium · Dodawanie ze zdjęcia (BETA)** (wykrywanie lokalne, bez modelu AI).
- **Zmiany hurtem:** przytrzymaj przedmiot, aby przenieść wiele rzeczy jak w menedżerze plików, zmienić tagi (trójstanowo), ustawić ilość, zarchiwizować albo wydrukować etykiety — również offline.
- **Skaner QR na telefonie:** CameraX + zxing-cpp (100% open source) czyta etykiety pod dużym kątem, ma ostrzenie stuknięciem, zoom 1×/2×/3×, latarkę i ręczne wpisywanie numeru zasobu.
- **Etykiety QR do druku (PDF):** pojedyncza etykieta albo całe arkusze na zwykłym papierze A4 (z ramkami do wycinania), arkuszach naklejek A4 albo rolkach do drukarek etykiet — druk przez Androida lub udostępnienie PDF.
- **Konserwacja i wartość inwentarza:** dziennik przeglądów, serwisu i wymian z planowaniem kolejnych terminów i przypomnieniami nad listą oraz opcjonalna, liczona offline karta wartości inwentarza.
- **Kolekcje, konta i administracja:** przełączanie, zakładanie i usuwanie kolekcji; rejestracja i zaproszenia kodem/linkiem/QR; pełna administracja serwera (konto, klucze API, tagi, typy, powiadomienia Shoutrrr, eksport CSV/BOM, kopie zapasowe ZIP i przywracanie, naprawy danych) za ponownym hasłem.
- **Nowoczesny interfejs:** pływający „szklany” pasek nawigacji z przeciąganą pastylką, układ edge-to-edge, motyw jasny/ciemny Material You, telefony i tablety, pion i poziom.

Szczegółowy opis wszystkich funkcji: **[Poradnik użytkownika](docs/USER_GUIDE.pl.md)**.

## Tłumaczenia

Philip ([@Hellraiser28](https://github.com/Hellraiser28)) poprawił niemieckie tłumaczenie przygotowane z pomocą AI w [PR #5](https://github.com/xSoniak/homebox-android-client/pull/5). Francuski, hiszpański, włoski i rosyjski to wstępne tłumaczenia automatyczne. Wszystkie tłumaczenia mogą zawierać błędy. Zapraszamy do zgłaszania poprawek. Brakujące wpisy wyświetlają się po angielsku. [Instrukcję dla tłumaczy](docs/translations/TRANSLATING.pl.md).

## Wymagania

- Serwer HomeBox **0.27 lub nowszy** (od 0.27 API przeszło na `/api/v1/entities`, a etykiety stały się tagami; starsze wersje nie są obsługiwane).
- Android **8.0 (API 26)** lub nowszy.

## Instalacja

Pobierz podpisany APK z [najnowszego wydania](../../releases/latest) albo zbuduj aplikację ze źródeł poniżej.

| Plik w wydaniu (Releases) | Plik po lokalnym buildzie | Dla kogo |
|---|---|---|
| `*-arm64.apk` | `app-arm64-v8a-release.apk` | Większość współczesnych telefonów (**zalecany**, ok. 5 MB) |
| `*-uniwersalny.apk` | `app-universal-release.apk` | Uniwersalny – gdy telefon zgłosi „aplikacja niezgodna z urządzeniem” oraz dla starych 32-bit (ok. 7,5 MB) |
| `*-x86_64.apk` | `app-x86_64-release.apk` | Emulator x86-64 na komputerze (ok. 5 MB) |

- **Instalacja na telefonie:** otwórz pobrany plik `.apk` w aplikacji *Pliki* (włącz zgodę na instalowanie nieznanych aplikacji, a przy komunikacie Play Protect wybierz *Zainstaluj mimo to*). Instrukcja krok po kroku i instalacja kablem USB (ADB): [Budowanie i instalacja](docs/BUILDING.pl.md).
- **Aktualizacja:** sprawdź kolejkę offline, po czym zainstaluj nowy APK **na wierzch** starej wersji — dane, sesja i kopia offline zostają.
- **Podpisy APK:** GitHub i F-Droid używają różnych kluczy. Przed zmianą źródła zsynchronizuj kolejkę i sprawdź zmiany na serwerze — odinstalowanie usuwa lokalne dane.
- **Numeracja wersji:** **RR.x.y** (rok, nowe funkcje, poprawki — np. `26.1.0`, `27.1.0`). Aktualizacja ze starszych wersji `0.x` (ostatnia `0.7.1`) działa normalnie.

### Szybkie budowanie ze źródeł

Wymaga **JDK 17+** (zalecany 21) i Android SDK (`platforms;android-37.2`):

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest assembleRelease
```

Domyślna kompilacja jest w 100% wolnym oprogramowaniem (`zxing-cpp`). Instrukcja Android Studio, podpisywanie wydań, testy ekranów E2E, opcjonalny skaner ML Kit i budowanie pod F-Droida: **[Budowanie, instalacja i testy](docs/BUILDING.pl.md)**.

## Pierwsze uruchomienie

> **Android 17 i nowsze:** zezwól na **dostęp do sieci lokalnej**, gdy system o to zapyta. Dotyczy to także domen, które w domowym Wi-Fi wskazują na prywatny adres IP (split DNS). Jeśli HomeBox pokazuje tryb offline, użyj przycisku **Testuj połączenie** w tej sieci lub nadaj zgodę w uprawnieniach aplikacji w Androidzie.

1. Wpisz **Adres główny** (zwykle lokalny, np. `http://192.168.1.10:3100`).
2. Opcjonalnie wpisz **Adres zapasowy** (publiczny, np. `https://box.example.com`).
3. Kliknij **Testuj połączenie**, potem zaloguj się e-mailem i hasłem — albo przełącz na **Klucz API**. Klucza nie da się odświeżyć (po wygaśnięciu lub usunięciu aplikacja wyloguje); wylogowanie usuwa klucz tylko z telefonu — na serwerze unieważnij go osobno.

Dla adresu IP aplikacja sama dopisuje `http://`, dla domeny `https://`, a końcówki typu `/api/v1` usuwa.

## Bezpieczeństwo i prywatność

- Token sesji, klucz API i opcjonalnie zapamiętane hasło (do automatycznego ponownego logowania) są szyfrowane kluczem AES-256 w **Android Keystore**.
- Brak telemetrii i usług trzecich — aplikacja łączy się wyłącznie z Twoim serwerem HomeBox.
- Rozpoznawanie kodów QR i wykrywanie przedmiotów na zdjęciach działa lokalnie na telefonie; klatki z aparatu nigdzie nie są wysyłane.
- Pola hasła i klucza API pokazują usługom ułatwień dostępu same kropki; skopiowane kody zaproszeń są oznaczane w schowku jako poufne; dane aplikacji są wyłączone z kopii w chmurze i przenoszenia między telefonami.
- Zwykłe HTTP jest dozwolone w sieci lokalnej; dla adresu spoza LAN aplikacja wyświetla ostrzeżenie. Wylogowanie usuwa token, zapisane hasło, kopię offline oraz niewysłane zmiany.

## Dokumentacja

- **[Poradnik użytkownika](docs/USER_GUIDE.pl.md)** – szczegółowy opis trybu offline, zmian hurtem, etykiet QR, konserwacji, kolekcji, zaproszeń, Laboratorium i administracji serwera.
- **[Budowanie, instalacja i testy](docs/BUILDING.pl.md)** – Android Studio, Gradle, instalacja bez kabla i przez USB (ADB), podpisywanie APK, testy ekranów, silnik skanera (`zxing` / `mlkit`) i F-Droid.
- **[Architektura i API HomeBox 0.27](docs/ARCHITECTURE.pl.md)** – stos technologiczny, struktura pakietów, zweryfikowana tabela endpointów i pułapki API 0.27.
- **[Tłumaczenia](docs/translations/TRANSLATING.pl.md)** – jak poprawić lub dodać język aplikacji.
- **[Historia zmian (CHANGELOG)](CHANGELOG.md)** · **[Współpraca (CONTRIBUTING)](CONTRIBUTING.md)**

## Licencja

Copyright (C) 2026–2027 HomeBox Android Client contributors

Program jest wolnym oprogramowaniem na licencji **GNU Affero General Public License w wersji 3** (lub dowolnej późniejszej) opublikowanej przez Free Software Foundation — tej samej co [HomeBox](https://github.com/sysadminsmedia/homebox). Rozpowszechniany BEZ JAKIEJKOLWIEK GWARANCJI. Pełna treść: [LICENSE](LICENSE) (oficjalnie po angielsku).

Jeśli rozpowszechniasz aplikację (także zmienioną), musisz udostępnić jej kod źródłowy na tej samej licencji.

Ikona aplikacji (`art/logo.svg`, generowana skryptem `art/make_icon.py`) wykorzystuje pudełko z logo HomeBox autorstwa [@lakotelman](https://github.com/lakotelman) (AGPL-3.0); robocik to własny rysunek tego projektu.
