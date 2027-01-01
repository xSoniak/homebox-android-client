<p align="center">
  <img src="art/logo.svg" width="112" alt="HomeBox">
</p>

# HomeBox – klient na Androida

[English](README.md) · **Polski**

Aplikacja (Kotlin + Jetpack Compose + Material 3) dla self-hostowanego
[HomeBox](https://github.com/sysadminsmedia/homebox) **v0.27+**. Łączy się przez REST API (`/api/v1/...`) i nie jest nakładką WebView.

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

<sub>Dane przykładowe. Obrazki przedmiotów: [Noto Emoji](https://github.com/googlefonts/noto-emoji) (Apache-2.0).</sub>

## Co potrafi

- Logowanie e-mailem i hasłem albo kluczem API (osobna opcja na ekranie logowania), dwa adresy serwera z automatycznym przełączaniem, bezpieczne przechowywanie tokena.
- Lista przedmiotów z wyszukiwaniem, filtrami i sortowaniem; drzewo lokalizacji z liczbą przedmiotów.
- Szczegóły ze zdjęciami, dodawanie/edycja/usuwanie, „Dodaj tutaj”, „Zapisz i dodaj następny”.
- Zdjęcia z aparatu i galerii, załączniki (PDF).
- Skaner etykiet QR (CameraX + zxing-cpp, na telefonie) – czyta też etykiety widziane pod dużym kątem; stuknięcie wyostrza, przybliżenie 1×/2×/3×, latarka, ręczne wpisanie numeru.
- Tryb offline z kolejką zmian i automatyczną synchronizacją.
- Zaznaczanie kilku przedmiotów: przenoszenie hurtem do innego pudełka/lokalizacji, dodawanie i zdejmowanie tagów,
  ustawianie ilości, archiwizacja i etykiety do druku (także offline).
- Konserwacja: dziennik przeglądów, serwisu i wymian przy przedmiocie (wykonane i zaplanowane, koszt, notatki),
  „Wykonane” z zaplanowaniem kolejnego terminu, przypomnienie nad listą o zaległych i zbliżających się terminach.
- Wartość inwentarza (opcjonalnie, domyślnie wyłączona): karta nad listą z łączną wartością i najcenniejszymi miejscami.
- Etykiety z kodami QR (PDF): pojedyncze z menu ⋮ albo cały arkusz dla zaznaczonych; drukowanie lub udostępnienie.
- Archiwum w zakładce Lokalizacje – wygodne przywracanie zarchiwizowanych przedmiotów.
- Dokumenty PDF (instrukcje, paragony, gwarancje): dodawanie z telefonu, otwieranie, usuwanie.
- Wysyłanie zmian z trybu offline w tle – także gdy aplikacja jest zamknięta (można wyłączyć – wtedy nic nie działa w tle).
- Zakładanie kont w aplikacji (także z kodem zaproszenia, gdy rejestracja na serwerze jest wyłączona), zapraszanie
  innych kodem, linkiem albo kodem QR i dołączanie do cudzej kolekcji kodem.
- Kolekcje (np. drugi dom): przełączanie, zakładanie i usuwanie (z potwierdzeniem hasłem).
- Administracja serwera (jak na stronie) z ponownym potwierdzeniem hasłem.
- Siedem języków, jasny i ciemny motyw oraz obsługa telefonów i tabletów. Niemiecki, francuski, hiszpański, włoski i rosyjski to wstępne tłumaczenia automatyczne. Mogą zawierać błędy. Jeśli znasz któryś z tych języków, pomóż nam poprawić tłumaczenie. [Instrukcja dla tłumaczy](docs/translations/TRANSLATING.pl.md).

---|---|---|
| 1 | Logowanie, dwa adresy serwera z automatycznym przełączaniem, lista przedmiotów z wyszukiwaniem i sortowaniem, szczegóły ze zdjęciami, ustawienia, pływający „szklany” pasek nawigacji | ✅ |
| 2 | Zakładka „Lokalizacje” (drzewo z liczbą przedmiotów, wyszukiwanie), filtry listy po lokalizacji (z pudełkami w środku) i tagach | ✅ |
| 3 | Dodawanie, edycja i usuwanie przedmiotów, pudełek i lokalizacji; szybka zmiana ilości; nowe tagi | ✅ |
| 4 | Zdjęcia z aparatu i galerii, zdjęcie główne, usuwanie, otwieranie załączników (PDF) | ✅ |
| 5 | Skaner etykiet QR, latarka, ręczne wpisanie numeru, wyszukiwanie obcych kodów | ✅ |
| 6 | Tryb offline z kolejką zmian, „Dodaj tutaj”, „Zapisz i dodaj następny”, dopracowanie | ✅ |
| 7 | Administracja serwera (jak na stronie) z ponownym potwierdzeniem hasłem | ✅ |
| 8 | Kolekcje (np. drugi dom): przełączanie i zakładanie w zakładce Lokalizacje; wybór języka aplikacji | ✅ |
| 9 | Zaznaczanie i przenoszenie hurtem, etykiety QR do druku (PDF), archiwum z przywracaniem, usuwanie kolekcji (hasło) | ✅ |

---

## Laboratorium · Dodawanie ze zdjęcia (funkcja eksperymentalna)

Funkcja jest **domyślnie wyłączona**. Włącz ją w **Ustawienia → Laboratorium → Dodawanie ze zdjęcia · BETA**.
W zakładce **Przedmioty** wybierz **Dodaj → Dodawanie ze zdjęcia**. Jeśli zaczniesz od **Dodaj tutaj**
w lokalizacji, pudełku lub przedmiocie, aplikacja ustawi je jako miejsce dla całej serii.

1. Zrób zdjęcie lub wybierz je z galerii. Najlepiej rozłóż rzeczy na jednolitym tle z odstępami.
2. Sprawdź do 20 ramek. Przeciągnij narożnik, przesuń ramkę lub dorysuj brakującą. Możesz cofnąć
   zmiany i ponowić wykrywanie. Szkło, odbicia i stykające się rzeczy mogą utrudniać wykrywanie.
3. Utwórz kolejkę, sprawdź miejsce i przejrzyj każdy kadr przed zapisem. Nazwy i liczby sztuk są
   podpowiedziami. Podobne rzeczy możesz połączyć lub zapisać osobno.

Analiza odbywa się na telefonie bez modelu AI. Aplikacja przechowuje roboczą kopię zdjęcia i szkice,
aby można było wrócić do sesji. Przy zapisie na Twój serwer HomeBox trafia wybrany kadr ze wszystkim,
co widać w ramce. Zapisy offline czekają na synchronizację. Wyłączenie funkcji ukrywa sesję.
**Usuń sesję** kasuje szkice i obrazy robocze z telefonu. Zapisane rzeczy i pliki oczekujące na wysłanie pozostają.

## Instalacja na telefonie – krok po kroku

**Podpisy APK.** GitHub i F-Droid używają różnych kluczy. Przed zmianą źródła zsynchronizuj kolejkę i sprawdź zmiany na serwerze. Odinstalowanie usuwa lokalne dane.

> **Android 17 i nowsze** mogą wymagać zgody na **dostęp do sieci lokalnej** dla adresu głównego lub zapasowego.
> Dotyczy to też domen, które w domowej sieci Wi-Fi wskazują na prywatny adres IP (split DNS).
> Jeśli HomeBox pokazuje tryb offline, przetestuj połączenie w tej sieci i zezwól na dostęp, gdy pojawi się pytanie.
> Zgodę możesz też nadać w uprawnieniach aplikacji w Androidzie.

Pobierz podpisany APK z [najnowszego wydania](../../releases/latest). Na większość telefonów wybierz **arm64**.
Jeśli nie wiesz, który plik wybrać, pobierz **uniwersalny**. Możesz też zbudować aplikację samodzielnie.

### Krok 1. Zbuduj APK

Wybierz **jeden** z dwóch sposobów.

#### Sposób A – Android Studio (najprościej, z myszką)

1. Pobierz i zainstaluj **Android Studio**: https://developer.android.com/studio
2. Uruchom je, kliknij **Open** i wskaż folder `homebox-android-client`.
3. Poczekaj, aż na dole zniknie pasek postępu „Gradle sync”. Za pierwszym razem pobiera się dużo plików, to potrwa kilka minut.
   Jeśli pojawi się prośba o doinstalowanie „Android SDK Platform 37.2”, kliknij link w komunikacie i zaakceptuj.
4. Z menu wybierz **Build → Generate App Bundles or APKs → Build APK(s)**.
5. Po chwili w prawym dolnym rogu pojawi się „APK(s) generated successfully”. Kliknij **locate**, otworzy się folder z plikiem.

   To wersja *debug*: działa tak samo, tylko jest trochę większa i wolniejsza.
   Wersję *release* (zalecaną) zbudujesz tak: **Build → Select Build Variant…**, w kolumnie *Active Build Variant* wybierz `release`
   i ponownie **Build → Build APK(s)**.

#### Sposób B – linia poleceń (Gradle)

Potrzebujesz **JDK 17 lub nowszego** (np. Temurin 21) i **Android SDK** z platformą `android-37.2`.

```bash
cd homebox-android-client

# raz: wskaż, gdzie jest Android SDK
echo "sdk.dir=$HOME/Android/Sdk" > local.properties

# wersja do codziennego użytku (zoptymalizowana)
./gradlew assembleRelease
```

### Krok 2. Wybierz właściwy plik

W [najnowszym wydaniu](../../releases/latest) wybierz plik z końcówką `arm64` dla większości telefonów,
`uniwersalny` dla wszystkich obsługiwanych architektur lub `x86_64` dla emulatora x86-64.
Przed aktualizacją sprawdź kolejkę offline. Zainstaluj APK bez odinstalowywania poprzedniej wersji.

Po samodzielnym zbudowaniu aplikacji pliki są w `app/build/outputs/apk/release/` (albo `…/apk/debug/`):

| Plik | Dla kogo |
|---|---|
| `app-arm64-v8a-release.apk` | **prawie każdy telefon z ostatnich lat – weź ten** |
| `app-universal-release.apk` | gdy instalacja tamtego zgłosi „aplikacja niezgodna z urządzeniem”, oraz stare telefony 32-bitowe |
| `app-x86_64-release.apk` | emulator na komputerze |

Pliki dla jednego typu procesora ważą ok. 5 MB, plik uniwersalny ok. 7,5 MB – biblioteka skanera jest kodem natywnym,
osobnym dla każdego typu procesora.

### Krok 3. Przenieś na telefon i zainstaluj

**Bez kabla (najprościej):**

1. Wyślij sobie plik `.apk` (np. przez komunikator, e-mail, Dysk Google) albo skopiuj go na telefon.
2. Na telefonie otwórz plik (np. w aplikacji *Pliki*, w folderze *Pobrane*).
3. Android zapyta o zgodę na **instalowanie nieznanych aplikacji** z tej aplikacji (np. z *Plików*). Włącz zgodę i wróć.
4. Kliknij **Zainstaluj**. Jeśli pojawi się ostrzeżenie Play Protect („nieznany deweloper”), wybierz **Zainstaluj mimo to**.
   To normalne dla aplikacji spoza Sklepu Play.

**Kablem USB (dla zaawansowanych):**

1. Na telefonie: **Ustawienia → Informacje o telefonie →** stuknij 7 razy w **Numer kompilacji** (włączą się „Opcje programisty”).
2. **Ustawienia → System → Opcje programisty →** włącz **Debugowanie USB**, podłącz kabel i zaakceptuj pytanie na telefonie.
3. Na komputerze:
   ```bash
   ~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/release/app-arm64-v8a-release.apk
   ```
   W Android Studio wystarczy wybrać telefon na górnym pasku i kliknąć zielony trójkąt **Run ▶**.

### Aktualizacja

Pobierz lub zbuduj nowy APK i zainstaluj go **na wierzch** starej wersji. Dane, logowanie i kopia offline zostają.

Numeracja wersji: **RR.x.y** – rok wydania (`26` = 2026, od stycznia 2027 – `27`), wersja główna (nowe funkcje)
i poprawki, np. `26.1.0`, `26.1.1`. Wcześniejsze wersje miały numery `0.x` (ostatnia `0.7.1`) – aktualizacja z nich
działa normalnie.

> Bez konfiguracji wersja release jest podpisana kluczem debug z Twojego komputera (`~/.android/debug.keystore`).
> Aktualizacja „na wierzch” działa tylko z tym samym kluczem. Własny klucz: skopiuj `keystore.properties.example`
> jako `keystore.properties` i uzupełnij (plik i klucze są wykluczone z repozytorium; w CI – zmienne
> `HOMEBOX_KEYSTORE_FILE`, `HOMEBOX_KEYSTORE_PASSWORD`, `HOMEBOX_KEY_ALIAS`, `HOMEBOX_KEY_PASSWORD`).
> Wersje release i debug mogą być zainstalowane obok siebie (debug ma dopisek `.debug`).

---

### Kompilacja dla F-Droida

Polecenie `./gradlew :app:assembleRelease -Phomebox.fdroid=true` tworzy uniwersalny APK bez podpisu.
Ten tryb wymaga ZXing i pomija lokalne klucze. [Konfiguracja dla fdroiddata](docs/fdroid/pl.homebox.client.yml)
usuwa opcjonalne zależności ML Kit z kopii źródeł przed skanowaniem.
To projekt zgłoszenia. Aplikacja nie została jeszcze opublikowana w F-Droidzie.

## Pierwsze uruchomienie

1. **Adres główny:** zwykle adres w sieci lokalnej, np. `http://192.168.1.10:3100`.
2. **Adres zapasowy:** adres zewnętrzny, np. `https://box.example.com`.
3. Przyciskiem **Testuj połączenie** sprawdzisz oba adresy.
4. Wpisz e-mail i hasło, a potem kliknij **Zaloguj**. Zamiast hasła możesz wybrać **Klucz API** i wkleić klucz
   utworzony na stronie HomeBoxa (profil → klucze API) albo w Administracja → Konto. Przydaje się przy kontach
   logowanych przez SSO, które nie mają hasła. Klucza nie da się odświeżyć: gdy wygaśnie albo zostanie usunięty,
   aplikacja wyloguje i poprosi o nowy. Wylogowanie usuwa klucz tylko z telefonu – na serwerze unieważnisz go osobno.

Nie musisz wpisywać `http://`. Adres IP dostanie `http://`, a domena `https://`. Aplikacja usuwa też końcówki typu `/api/v1`.

### Przełączanie adresów

- Aplikacja najpierw łączy się z adresem, który ostatnio działał.
- Jeśli serwer nie odpowie w ciągu 4 s, zapytanie idzie na drugi adres i od teraz to on jest używany.
- Po zmianie sieci (np. powrót do domowego Wi-Fi) aplikacja znów zaczyna od adresu głównego.
- Przełączenie następuje tylko przy braku połączenia. Gdy serwer odpowie błędem (np. 500), działa, więc nie ma przełączenia.
- Zmiana domeny (np. z `.pl` na `.com`) to tylko edycja pola w **Ustawieniach** i **Zapisz**, bez przebudowy aplikacji.

---

## Jak korzystać

### Wybieranie tagów

W formularzach i filtrach strzałka rozwija gałąź, a dotknięcie nazwy zaznacza tylko ten tag.
Wyszukiwarka pokazuje też tagi nadrzędne. Po zwinięciu gałęzi wybrane tagi nadal widać nad drzewem.
Krótkie listy bez hierarchii (do 8 tagów) mają postać pastylek.

### Nawigacja

- **Telefon w pionie:** na dole pływa półprzezroczysta kapsuła z zakładkami, a treść przewija się pod nią.
  Okrągły przycisk 🔍 obok przenosi do listy i od razu ustawia kursor w polu wyszukiwania.
- **Poziomo lub na tablecie:** ta sama kapsuła stoi pionowo przy lewej krawędzi.
- **Przeciąganie pastylki:** zaznaczoną zakładkę można przesunąć palcem wzdłuż kapsuły – telefon lekko „tyka”
  przy każdej zakładce, a po puszczeniu otwiera się ta pod palcem. Zwykłe stuknięcie działa jak dawniej.

- **Pływające nagłówki (edge-to-edge).** Listy i formularze przewijają się pod nagłówkiem. Strzałka powrotu
  i tytuł zostają po lewej, a akcje takie jak edycja i menu ⋮ po prawej. W Przedmiotach filtr i sortowanie są obok wyszukiwarki.
- **Lokalizacje i Archiwum.** Przeciągnij aktywną zakładkę lub stuknij nazwę. Obie nazwy pozostają widoczne.
- **Etykiety do druku.** Panel otwiera się do połowy ekranu. Przesuń go w górę, aby rozwinąć ustawienia i przejść do podglądu PDF oraz drukowania.

### Dodawanie rzeczy do pudełka lub pokoju

- W szczegółach lokalizacji i pudełka (także pustego) jest przycisk **„+ Dodaj tutaj”**. Formularz otwiera się z już
  wybranym miejscem. Typ (Przedmiot / Pudełko / Lokalizacja) zmienisz przyciskami na górze formularza.
- **„Zapisz i dodaj następny”** (na dole formularza, nad klawiaturą) zapisuje i od razu czyści formularz. Zostają miejsce,
  typ i tagi, a kursor wraca do pola nazwy. U góry widać, co ostatnio dodano i ile jest w tej serii.
  Tak najszybciej skatalogujesz całe pudełko.

### Tryb offline (np. w piwnicy bez zasięgu)

- Aplikacja trzyma w telefonie **kopię całego HomeBoxa**: listę, drzewo lokalizacji, tagi i szczegóły
  (a na Wi-Fi także miniatury zdjęć). Kopia odświeża się sama w tle.
- Bez połączenia u góry pojawia się pastylka **„Tryb offline”**. Wszystko dalej działa na kopii: przeglądanie,
  wyszukiwanie, filtry, skaner etykiet.
- **Zmiany offline** (dodanie przedmiotu, pudełka lub lokalizacji, edycja, ilość, usunięcie, zdjęcia, nowe tagi)
  są zapisywane w telefonie. Pastylka pokazuje, ile czeka (np. „Tryb offline · 5 do wysłania”), a przy obiektach
  jest ikonka ☁↑. Można offline założyć nowe pudełko i od razu wkładać do niego rzeczy.
- **Po powrocie zasięgu** zmiany wysyłają się same, w kolejności, w jakiej je zrobiono.
  Edycja zmienia na serwerze tylko pola, które faktycznie poprawiono, więc nie nadpisze zmian zrobionych w międzyczasie
  w innych polach (np. z komputera).
- **Dotknij pastylki**, aby sprawdzić oczekujące zmiany. Jeśli brakuje potwierdzenia utworzenia
  przedmiotu, tagu lub wysłania zdjęcia, sprawdź na serwerze, co już się zapisało.
  Po utracie odpowiedzi aplikacja blokuje automatyczne powtórzenie wysyłki pliku.
  Przycisk *Ponów nieudane* ponawia wszystkie wstrzymane zmiany i może utworzyć duplikaty.
- **Ustawienia → Tryb offline → „Pobierz wszystko teraz”:** pobiera od razu pełną kopię ze szczegółami i miniaturami.
  Warto to zrobić przed zejściem do piwnicy, zwłaszcza na danych komórkowych.
- **Nie działa offline:** ustawianie zdjęcia głównego i usuwanie zdjęć. Załączniki PDF działają, jeśli były już raz otwarte.
- **Wylogowanie** usuwa kopię i niewysłane zmiany. Aplikacja ostrzega, jeśli coś jeszcze czeka na wysłanie.
- **Wysyłanie w tle** (Ustawienia → Tryb offline → „Wysyłaj w tle”, domyślnie włączone): zmiany wyślą się także przy
  zamkniętej aplikacji. Po wyłączeniu aplikacja nic nie robi w tle – kolejka wysyła się tylko wtedy, gdy aplikacja
  jest otwarta na ekranie.

### Zmiany hurtem

Przytrzymaj przedmiot na liście (albo ☑ przy „Zawartość” w pudełku), zaznacz kolejne i otwórz menu ⋮:

- **Przenieś** – jak w menedżerze plików: wybierz miejsce w zakładce Lokalizacje i „Przenieś tutaj”.
- **Tagi…** – lista wszystkich tagów: ✓ = dodaj wszystkim, puste = zdejmij wszystkim, kreska = mają go tylko
  niektóre (zostaw, by nic nie zmieniać). Można od razu założyć nowy tag.
- **Ilość…** – ta sama ilość dla wszystkich zaznaczonych.
- **Przenieś do archiwum** – z potwierdzeniem; przywracanie w Lokalizacje → Archiwum.
- **Etykiety** – arkusz etykiet QR do druku.

Bez zasięgu zmiany trafiają do kolejki jako jedna pozycja i wysyłają się po powrocie połączenia.

### Konserwacja

- W szczegółach przedmiotu sekcja **Konserwacja** pokazuje najbliższy termin i ostatni wpis; dotknięcie otwiera dziennik.
- **Dodaj wpis:** co zrobiono (np. „Wymiana filtra”), data wykonania (domyślnie dziś) albo termin na przyszłość, koszt, notatki.
- **„Wykonane”** przy zaplanowanym wpisie: dostaje dzisiejszą datę, a jednym dotknięciem można zaplanować kolejny raz
  (za 1, 3, 6 miesięcy albo za rok).
- Gdy coś jest **po terminie** albo wypada w ciągu 7 dni, nad listą przedmiotów pojawia się karta. Pełna lista terminów
  w całej kolekcji: dotknięcie karty albo Ustawienia → Funkcje → „Zaplanowana konserwacja”.
- Serwer HomeBox sam może wysłać przypomnienie w dniu terminu przez powiadomienia (Administracja → Powiadomienia).
- Konserwacja wymaga połączenia z serwerem. Całość można ukryć: Ustawienia → Funkcje → Konserwacja.

### Wartość inwentarza

Ustawienia → Funkcje → **Wartość inwentarza** (domyślnie wyłączone). Nad listą przedmiotów pojawia się karta
z łączną wartością (cena zakupu × ilość, bez archiwum – tak samo liczy serwer HomeBox) i liczbą przedmiotów z ceną.
Po rozwinięciu – najcenniejsze miejsca (razem z zawartością pudełek); dotknięcie miejsca filtruje listę.
Wartość liczona jest w telefonie z kopii offline, więc działa też bez zasięgu.

### Kolekcje – np. drugi dom

Kolekcja to osobny „dom” w HomeBox: własne lokalizacje, przedmioty, tagi i typy.

- **Przełączanie:** w zakładce **Lokalizacje** nad drzewem jest przycisk z nazwą obecnej kolekcji (🏠 Dom ▾).
  Dotknięcie pokazuje wszystkie kolekcje konta z liczbą przedmiotów. Wybór przełącza całą aplikację:
  listę, drzewo, skaner, dodawanie i Administrację.
- **Nowa kolekcja:** „Nowa kolekcja” w tym samym oknie (wymaga podania hasła do konta). Aplikacja od razu się na nią
  przełącza, ustawia walutę taką jak w obecnej kolekcji i tworzy podstawowe typy obiektów: Lokalizacja, Przedmiot, Pudełko.
- **Usuwanie kolekcji:** ✕ przy kolekcji na liście (widoczne, gdy konto ma więcej niż jedną kolekcję). Usuwa z serwera
  całą zawartość – lokalizacje, przedmioty, zdjęcia – dlatego wymaga podania hasła. Jeśli usuwasz otwartą kolekcję,
  aplikacja przełącza się na domyślną. Usuwać może tylko właściciel kolekcji.
- **Kolekcja bez typów** (np. założona na stronie): nad drzewem pojawia się karta z przyciskiem „Utwórz podstawowe typy”.
- **Kopia offline** przechowuje wybraną kolekcję. Po przełączeniu pobiera się od nowa. Gdy w telefonie czekają
  niewysłane zmiany, przed przełączeniem trzeba je wysłać albo odrzucić.
- **Po utracie dostępu do wybranej kolekcji** aplikacja zachowuje kolejkę i zdjęcia na telefonie.
  Aby je wysłać, poproś właściciela o przywrócenie dostępu. Wylogowanie usuwa niewysłane zmiany.
- Zapytania dotyczące wybranej kolekcji zawierają nagłówek `X-Tenant`. Listę kolekcji i dane konta aplikacja pobiera bez tego nagłówka.

### Konta i zaproszenia

- **Nowe konto:** na ekranie logowania „Nie masz konta? Załóż je” – imię, e-mail, hasło (min. 6 znaków)
  i opcjonalnie kod zaproszenia. Bez kodu powstaje własna, nowa kolekcja (aplikacja nadaje jej nazwę, walutę z regionu
  telefonu, typy obiektów i tłumaczy przykładowe pomieszczenia i tagi z serwera). Z kodem konto dołącza do kolekcji
  osoby zapraszającej. Jeśli rejestracja na serwerze jest wyłączona (`HBOX_OPTIONS_ALLOW_REGISTRATION=false`),
  aplikacja to wykrywa i wymaga kodu – z kodem konto da się założyć mimo wyłączonej rejestracji.
- **Zaproszenie:** Lokalizacje → nazwa kolekcji → **Zaproś** – liczba osób i ważność (1/7/30 dni), potem kod,
  link i kod QR. Link `adres-serwera/?token=KOD` otwiera też formularz rejestracji na stronie HomeBox.
  Kod widać tylko raz; zapraszać może właściciel kolekcji.
- **Dołączenie kodem:** Lokalizacje → nazwa kolekcji → **Dołącz kodem** (sam kod albo cały link) – aplikacja
  przełącza się na nową kolekcję. Skaner rozpoznaje kod QR z zaproszeniem i pyta, czy dołączyć.

### Zaznaczanie i przenoszenie wielu przedmiotów

- **Zaznaczanie:** przytrzymaj przedmiot na liście (zakładka Przedmioty albo „Zawartość” pudełka/lokalizacji).
  W szczegółach pudełka jest też przycisk ☑ obok „Zawartość”. Dotknięcie kolejnych kart dodaje je do zaznaczenia,
  ikona „zaznacz wszystko” u góry zaznacza całą listę, ✕ lub „Wstecz” kończy zaznaczanie.
- **Przenoszenie:** ⋮ → **Przenieś**. Aplikacja przechodzi do zakładki Lokalizacje, a u góry ekranu pojawia się pasek
  „Przenoszenie: N obiektów” (z przyciskiem *Anuluj*). Otwórz lokalizację, pudełko (także puste) lub inny przedmiot i dotknij
  **„Przenieś tutaj”** – przycisk jest celowo u góry ekranu, żeby nie trafić go przypadkiem przy przewijaniu.
  Pudełka nie da się przenieść do niego samego ani do pudełka, które leży w nim.
- Pojedynczy obiekt przeniesiesz tak samo: ⋮ → **Przenieś** w jego szczegółach.
- **Offline:** przeniesienie trafia do kolejki i zostanie wysłane po odzyskaniu połączenia.

### Usuwanie pudełka lub lokalizacji z zawartością

Przy usuwaniu pudełka/lokalizacji, w której coś leży, są trzy możliwości: **przenieść zawartość wyżej**
(domyślnie), **zostawić ją bez miejsca** albo **usunąć razem z całą zawartością**. Ta ostatnia obejmuje też pudełka
w środku i ich zawartość oraz zarchiwizowane rzeczy, dlatego pokazuje osobne ostrzeżenie z liczbą obiektów
(„Usuń 6 obiektów”). Serwer HomeBox sam tego nie potrafi – aplikacja usuwa po kolei od najgłębiej położonych.

### Etykiety do druku

- **Jedna etykieta:** w szczegółach przedmiotu, pudełka lub lokalizacji ⋮ → **Etykieta do druku**.
- **Wiele etykiet:** zaznacz przedmioty (np. całą zawartość pudełka) → ⋮ → **Etykiety do druku**.
- **Na etykiecie:** kod QR, nazwa, numer zasobu (`#000-123`) i miejsce (np. „Garaż › Regał”).
- **Formaty:** zwykła kartka A4 z etykietami w dowolnych rozmiarach (mała 50 × 25 mm, średnia 70 × 37, duża 105 × 74,
  XL 148 × 105 – do wycięcia wzdłuż ramek), arkusze naklejek A4 (40 × 52,5 × 29,7 mm, 24 × 70 × 37 mm, 8 × 105 × 74 mm)
  oraz drukarki etykiet 62 × 29 mm i 50 × 30 mm (jedna etykieta na stronę).
- **Kopie i rozmiary:** „Liczba kopii” ustawia, ile razy wydrukować każdą etykietę. Przy kilku obiektach
  „Ustaw każdą etykietę osobno” pozwala dać np. 2 kopie przedmiotu i 1 dużą etykietę XL pudełka (0 = pomiń). Przy arkuszach można **pominąć pierwsze pola**
  (częściowo zużyty arkusz) i włączyć **ramki do wycinania** przy druku na zwykłym papierze. Ostatnie ustawienia są zapamiętywane.
- **Kod QR** ma ten sam format co etykiety drukowane przez HomeBox (`/item/<id>`, `/location/<id>`). Domyślnie z adresem
  serwera (preferowany adres https) – wtedy zwykły aparat w telefonie otworzy stronę przedmiotu. Skaner aplikacji
  czyta obie wersje.
- **Drukuj** otwiera systemowe okno drukowania (drukarka w sieci albo „Zapisz jako PDF”); **Udostępnij PDF** wysyła plik
  np. do aplikacji drukarki etykiet. Przy formatach z drukarki etykiet rozmiar papieru wybierz w oknie druku lub w aplikacji drukarki.
- Etykiety powstają z kopii w telefonie, więc działają też offline. Obiekty dodane offline dostaną etykietę po wysłaniu zmian.

### Archiwum

- **Zarchiwizowanie:** w szczegółach ⋮ → **Przenieś do archiwum**. Obiekt znika z list, wyszukiwania i drzewa,
  ale nie jest usuwany.
- **Przywracanie:** zakładka **Lokalizacje → Archiwum** pokazuje wszystkie zarchiwizowane obiekty (z wyszukiwaniem).
  Przycisk **Przywróć** odkłada obiekt tam, gdzie był; przez chwilę można to **cofnąć**. Przywrócić można też
  z poziomu szczegółów (karta „W archiwum”).
- Działa offline (zmiana czeka w kolejce).

### Język

W panelu **Ustawienia → Wygląd → Język** wybierz język systemowy (domyślnie) lub jeden z języków dostępnych offline.
Dostępne są polski i angielski. Niemiecki, francuski, hiszpański, włoski i rosyjski to wstępne tłumaczenia automatyczne. Mogą zawierać błędy. Jeśli znasz któryś z tych języków, pomóż nam poprawić tłumaczenie.

Brakujące wpisy wyświetlają się po angielsku. [Dodaj tłumaczenie](docs/translations/TRANSLATING.pl.md).
Zmiana działa od razu, bez ponownego uruchamiania. Na Androidzie 13+ język aplikacji można
też zmienić w ustawieniach systemu (Aplikacje → HomeBox → Język).

### Administracja serwera

**Ustawienia → Administracja serwera → „Otwórz administrację”.** Wejście wymaga ponownego podania hasła.
Odblokowanie trwa 10 minut od ostatniej czynności i znika po ponad 2 minutach poza aplikacją; kłódka u góry blokuje od razu.

| Sekcja | Co można zrobić |
|---|---|
| **Konto** | nazwa i e-mail (e-mail = login), zmiana hasła (zapamiętane hasło aktualizuje się samo), klucze API (token widać tylko raz), wylogowanie ze wszystkich urządzeń, usunięcie konta (trzeba wpisać „USUŃ”) |
| **Kolekcja** | nazwa i waluta, statystyki, członkowie (usuwanie), zaproszenia (kod widać tylko raz), lista Twoich kolekcji |
| **Powiadomienia** | adresy Shoutrrr (ntfy, Telegram, Discord, Gotify, e-mail…): dodawanie, edycja, włącz/wyłącz, test, usuwanie |
| **Typy obiektów** | dodawanie, zmiana nazwy, oznaczenie jako lokalizacja, usuwanie |
| **Tagi** | nazwa, kolor, tag nadrzędny (drzewo tagów), usuwanie |
| **Narzędzia** | eksport przedmiotów CSV i zestawienie (bill of materials) do „Pobranych” (pod prawdziwą nazwą pliku, z przyciskami „Otwórz” i „Pokaż w Pobranych”); kopie zapasowe ZIP (tworzenie, pobieranie do „Pobranych” – także w tle, z postępem w powiadomieniu; przełącznik „Pobieranie i przywracanie w tle”, usuwanie, **przywracanie z pliku** – do nowej kolekcji, obecne dane się nie zmieniają); naprawy danych (numery zasobu, miniatury, zdjęcia główne, daty, identyfikatory importu); wyczyszczenie inwentarza – wszystkie przedmioty **i lokalizacje** (trzeba wpisać „USUŃ”, można też „usun”) |

Zostają na stronie: import CSV i szablony.
Administracja wymaga połączenia z serwerem (nie działa offline).

### Zdjęcia

- **Skąd:** z aparatu (systemowa aplikacja aparatu) albo z galerii (systemowy wybór zdjęć, do 10 naraz, bez dostępu do całej galerii).
- **Zmniejszanie:** domyślnie zdjęcia są zmniejszane do 2560 px (ok. 1 MB), z poprawnym obrotem według EXIF.
  Wyłączysz to w *Ustawieniach → Zdjęcia*. Pliki powyżej limitu serwera (ok. 11 MB) są zmniejszane zawsze.
- **Zarządzanie:** w podglądzie pełnoekranowym ⭐ ustawia zdjęcie główne (miniatura na liście), a 🗑 usuwa zdjęcie.
- **Offline:** zdjęcia zrobione bez zasięgu widać w szczegółach jako „czekające na wysłanie”.
- **Załączniki** (np. PDF) otwierają się w aplikacji, która obsługuje dany format; przycisk „Zapisz w Pobranych” zapisuje je w telefonie.

### Skaner etykiet

- **Zakładka „Skaner”:** skieruj aparat na kod QR z etykiety HomeBox, a aplikacja sama otworzy przedmiot lub lokalizację.
  Działa także offline (z kopii).
- **Obsługiwane kody:** etykiety HomeBox (`/item/…`, `/location/…`, `/a/000-123`), także z pełnym adresem dowolnej domeny,
  oraz sam numer zasobu.
- **Latarka:** szara ikona oznacza wyłączoną, biała włączoną. Pojawia się tylko w telefonach z lampą błyskową.
- **⌨:** ręczne wpisanie numeru zasobu, np. `000-123`.
- **Inny kod** (np. kod kreskowy produktu): aplikacja proponuje wyszukanie go wśród przedmiotów.
- **Prywatność:** rozpoznawanie odbywa się na telefonie, obraz z aparatu nigdzie nie jest wysyłany.
- **Silnik skanera:** domyślnie [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp) (Apache-2.0) do odczytu – znacznie
  lepiej niż ZXing w Javie czyta etykiety pod kątem, rozmyte i małe – oraz [ZXing](https://github.com/zxing/zxing)
  (Apache-2.0) do generowania kodów QR na etykietach. Cała aplikacja jest wolnym oprogramowaniem. Zamiast niego można zbudować wersję z Google ML Kit (zamknięta biblioteka, nieco lepiej czyta
  przy słabym świetle i z daleka): w `gradle.properties` zmień `homebox.scanner=zxing` na `homebox.scanner=mlkit`
  albo jednorazowo `./gradlew assembleRelease -Phomebox.scanner=mlkit`. Kod obu silników jest w
  `app/src/scannerZxing` i `app/src/scannerMlkit`.

### Bezpieczeństwo

- **Token sesji:** zaszyfrowany kluczem AES-256 z Android Keystore (systemowy sejf telefonu).
- **Klucz API** (przy logowaniu kluczem): zaszyfrowany tak samo jak token. Wejście do Administracji przyjmuje wtedy
  hasło do konta albo ten sam klucz.
- **Hasło:** zapisywane tylko przy opcji „Zapamiętaj hasło”, zaszyfrowane tak samo. Wyłączenie opcji od razu usuwa hasło.
  Hasła nie ma w kodzie źródłowym.
- **HTTP:** zwykłe HTTP jest dozwolone (dla adresu lokalnego). Aplikacja ostrzega, gdy adres spoza sieci lokalnej używa `http://`.
- **Kopia zapasowa systemu:** wyłączona – dane aplikacji nie trafiają do kopii w chmurze ani nie są przenoszone
  na nowy telefon (`allowBackup=false` i reguły dla Androida 12+).
- **Ułatwienia dostępu:** pola hasła i klucza API pokazują innym aplikacjom (z uprawnieniem ułatwień dostępu) same
  kropki, a nie wpisywany tekst.
- **Schowek:** skopiowany kod zaproszenia jest oznaczony jako poufny – Android 13+ nie pokazuje go w podglądzie
  schowka, a klawiatura nie podpowiada go później.

### Testy ekranów

W `app/src/androidTest` są testy, które klikają po aplikacji jak użytkownik: logowanie hasłem i kluczem API, złe hasło,
dodanie przedmiotu, dodanie przedmiotu bez internetu i wysłanie po powrocie sieci. Działają z **prawdziwym serwerem
HomeBox** – potrzebny jest włączony emulator i serwer testowy 0.27+ z włączoną rejestracją (testy same zakładają konto
`uitest@example.com`). **Nigdy nie uruchamiaj ich na serwerze z prawdziwymi danymi.**

```bash
./gradlew connectedDebugAndroidTest   # serwer na tym komputerze, port 7745 (emulator widzi go jako 10.0.2.2)
```

Na GitHubie testy uruchamiają się same przy każdej zmianie, z oficjalnym serwerem HomeBox 0.27.1.

---

## Struktura projektu

```
app/src/main/java/pl/homebox/client/
├── data/
│   ├── labels/       generowanie etykiet PDF (kody QR rysowane wektorowo)
│   ├── local/        DataStore (ustawienia), szyfrowanie Keystore, zapis sesji
│   │   └── db/       Room: kopia offline (encje, szczegóły, tagi/typy) + kolejka zmian
│   ├── offline/      NetworkStatus (online/offline), OfflineStore, OfflineOps, SyncManager
│   ├── media/        przygotowanie zdjęć (zmniejszanie, EXIF)
│   ├── remote/       Retrofit API, modele JSON (dto/), interceptory: token, przełączanie serwerów
│   └── repository/   SessionManager, EntityRepository, AttachmentRepository, Collection-, Admin-, ServerRepository
├── domain/model/     modele, budowanie drzewa, łączenie zmian (scalanie trójstronne), parser kodów, formaty etykiet
├── di/               moduły Hilt (OkHttp, Retrofit, Coil, DataStore, Room)
├── ui/
│   ├── login/ items/ locations/ detail/ edit/ scanner/ settings/
│   ├── offline/      pastylka trybu offline i lista zmian
│   ├── labels/       panel „Etykiety do druku” (podgląd, drukowanie, udostępnianie)
│   ├── move/         tryb przenoszenia („Przenieś tutaj”)
│   ├── admin/        administracja serwera (konto, kolekcja, powiadomienia, typy, tagi, narzędzia)
│   ├── navigation/   trasy + układ z pływającym paskiem
│   ├── components/   wspólne elementy UI
│   └── theme/        kolory, motyw jasny/ciemny
└── util/             komunikaty błędów, wybór języka (Texts, AppLanguage), sortowanie po polsku

app/src/main/res/values/strings.xml      teksty angielskie (domyślne)
app/src/main/res/values-pl/strings.xml   teksty polskie
```

Testy jednostkowe uruchomisz poleceniem `./gradlew testDebugUnitTest`. Testy na emulatorze obejmują też migrację bazy i kolejkę zmian offline.

## Endpointy API (HomeBox 0.27, zweryfikowane na żywym serwerze)

| Cel | Endpoint |
|---|---|
| Stan serwera | `GET /api/v1/status` |
| Logowanie | `POST /api/v1/users/login` `{username, password, stayLoggedIn}` → `{token: "Bearer …", expiresAt, attachmentToken}` |
| Odświeżenie tokena | `GET /api/v1/users/refresh` → `{raw, expiresAt}` (bez „Bearer”, stary token traci ważność) |
| Lista / wyszukiwanie | `GET /api/v1/entities?q=&page=&pageSize=&tags=&parentIds=&orderBy=&orderDirection=` |
| Pełna lista (kopia offline, drzewo) | `GET /api/v1/entities?pageSize=1000&includeArchived=true` + to samo z `isLocation=true` (`includeArchived` nie ma w Swaggerze) |
| Szczegóły | `GET /api/v1/entities/{id}`, ścieżka: `GET /api/v1/entities/{id}/path` (zawartość osobno przez `parentIds`) |
| Numer zasobu (skaner) | `GET /api/v1/assets/{assetId}` |
| Typy, tagi | `GET /api/v1/entity-types`, `GET /api/v1/tags`, `POST /api/v1/tags` |
| Dodaj / zapisz | `POST /api/v1/entities`, `PUT /api/v1/entities/{id}` (pełna podmiana – aplikacja łączy zmiany z aktualnym stanem) |
| Zmiana ilości / przeniesienie | `PATCH /api/v1/entities/{id}` |
| Usunięcie | `DELETE /api/v1/entities/{id}` (serwer NIE usuwa zawartości pudełka – aplikacja proponuje ją przenieść) |
| Zdjęcie / załącznik | `GET /api/v1/entities/{id}/attachments/{attachmentId}` (z nagłówkiem Authorization) |
| Wysłanie zdjęcia | `POST /api/v1/entities/{id}/attachments` (multipart: file, type=photo, primary, name; limit ok. 11 MB) |
| Zdjęcie główne | `PUT /api/v1/entities/{id}/attachments/{attachmentId}` `{title, type, primary: true}` |
| Usunięcie załącznika | `DELETE /api/v1/entities/{id}/attachments/{attachmentId}` (po usunięciu głównego aplikacja wybiera nowe) |
| Administracja – konto | `GET/PUT/DELETE /api/v1/users/self`, `PUT /users/change-password`, `POST /users/logout/all`, `GET/POST/DELETE /users/self/api-keys` |
| Administracja – kolekcja | `GET/PUT /api/v1/groups`, `GET /groups/all`, `/groups/statistics`, `/groups/members`, `/groups/invitations`, `GET /currencies` (inną kolekcję wybiera nagłówek `X-Tenant`) |
| Administracja – reszta | `/notifiers` (+ `POST /notifiers/test?url=`), `/entity-types`, `/tags/{id}`, `/actions/*`, `/group/exports`, `GET /entities/export`, `GET /reporting/bill-of-materials` |

## Licencja

Copyright (C) 2026 HomeBox Android Client contributors

Program jest wolnym oprogramowaniem na licencji **GNU Affero General Public License w wersji 3**
(lub dowolnej późniejszej) – tej samej co [HomeBox](https://github.com/sysadminsmedia/homebox).
Jest rozpowszechniany BEZ JAKIEJKOLWIEK GWARANCJI. Pełna treść: [LICENSE](LICENSE) (oficjalnie tylko po angielsku).

W skrócie: możesz używać, zmieniać i rozpowszechniać aplikację; jeśli rozpowszechniasz ją (także zmienioną),
musisz udostępnić jej kod źródłowy na tej samej licencji.

Ikona aplikacji (`art/logo.svg`, generowana skryptem `art/make_icon.py`) wykorzystuje pudełko z logo HomeBox
autorstwa [@lakotelman](https://github.com/lakotelman) (AGPL-3.0); robocik to własny rysunek tego projektu.
