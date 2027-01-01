# Poradnik użytkownika

[English](USER_GUIDE.md) · **Polski** · [Powrót do README](../README.pl.md)

Szczegółowa instrukcja korzystania z aplikacji HomeBox na Androida.

## Spis treści

- [Połączenie i logowanie](#połączenie-i-logowanie)
- [Nawigacja i interfejs](#nawigacja-i-interfejs)
- [Przedmioty, lokalizacje i tagi](#przedmioty-lokalizacje-i-tagi)
- [Dodawanie rzeczy, zdjęcia i PDF](#dodawanie-rzeczy-zdjęcia-i-pdf)
- [Laboratorium · Dodawanie ze zdjęcia (eksperymentalne)](#laboratorium--dodawanie-ze-zdjęcia-eksperymentalne)
- [Tryb offline i synchronizacja w tle](#tryb-offline-i-synchronizacja-w-tle)
- [Zmiany hurtem i przenoszenie](#zmiany-hurtem-i-przenoszenie)
- [Usuwanie pudełek i archiwum](#usuwanie-pudełek-i-archiwum)
- [Etykiety QR do druku (PDF)](#etykiety-qr-do-druku-pdf)
- [Skaner etykiet QR](#skaner-etykiet-qr)
- [Konserwacja i wartość inwentarza](#konserwacja-i-wartość-inwentarza)
- [Kolekcje, konta i zaproszenia](#kolekcje-konta-i-zaproszenia)
- [Administracja serwera](#administracja-serwera)
- [Język i bezpieczeństwo](#język-i-bezpieczeństwo)

---

## Połączenie i logowanie

### Dwa adresy serwera i automatyczne przełączanie

Możesz podać **Adres główny** (zwykle LAN, np. `http://192.168.1.10:3100`) i opcjonalny **Adres zapasowy** (zewnętrzny, np. `https://box.example.com`).

- Aplikacja najpierw łączy się z adresem, który ostatnio działał.
- Jeśli serwer nie odpowie w ciągu **4 sekund**, zapytanie idzie na drugi adres i od tego momentu to on jest aktywny.
- Po zmianie sieci (np. powrót do domowego Wi-Fi) aplikacja znów zaczyna od adresu głównego.
- Przełączenie następuje tylko przy braku połączenia — odpowiedź serwera z błędem (np. `500`) oznacza, że serwer działa, więc nie ma przełączenia.
- Zmiana domeny (np. z `.pl` na `.com`) to tylko edycja pola w **Ustawieniach** i **Zapisz**, bez przebudowy aplikacji. Dla IP aplikacja sama dopisuje `http://`, dla domeny `https://`, a końcówki `/api/v1` usuwa.

> **Android 17 i nowsze:** system może wymagać zgody na **dostęp do sieci lokalnej** dla adresu głównego lub zapasowego — dotyczy to też domen, które w domowym Wi-Fi wskazują na prywatny adres IP (split DNS). Jeśli HomeBox pokazuje tryb offline, przetestuj połączenie w tej sieci i zezwól na dostęp lub nadaj zgodę w uprawnieniach aplikacji w Androidzie.

### Hasło albo klucz API

Zaloguj się e-mailem i hasłem albo przełącz na **Klucz API** (osobna opcja na ekranie logowania) — przydatne przy kontach logowanych przez SSO (single sign-on), które nie mają hasła.

- Klucz utworzysz na stronie HomeBoxa (*Profil → Klucze API*) albo w **Administracja → Konto**.
- Klucza nie da się odświeżyć: gdy wygaśnie albo zostanie usunięty, aplikacja wyloguje i poprosi o nowy.
- Wylogowanie usuwa klucz tylko z telefonu — na serwerze unieważnij go osobno, jeśli nie jest już potrzebny.

---

## Nawigacja i interfejs

- **Pływający „szklany” pasek nawigacji:** w pionie na dole ekranu pływa półprzezroczysta kapsuła z zakładkami, a treść przewija się pod nią; okrągły przycisk 🔍 obok przenosi od razu do wyszukiwania w **Przedmiotach**. Poziomo i na tablecie kapsuła stoi pionowo przy lewej krawędzi.
- **Przeciąganie pastylki:** zaznaczoną zakładkę można przesunąć palcem wzdłuż kapsuły — telefon lekko „tyka” przy każdej zakładce, a po puszczeniu otwiera tę pod palcem. Zwykłe stuknięcie działa bez zmian.
- **Pływające nagłówki (edge-to-edge):** listy i formularze przewijają się pod nagłówkiem. Strzałka powrotu i tytuł zostają po lewej, a akcje (edycja, menu `⋮`) po prawej. W **Przedmiotach** filtr i sortowanie leżą obok wyszukiwarki.
- **Lokalizacje i Archiwum:** przeciągnij aktywną zakładkę lub stuknij nazwę — obie nazwy pozostają widoczne.
- **Wygląd:** motyw jasny i ciemny, kolory Material You, układ dla telefonów i tabletów.

---

## Przedmioty, lokalizacje i tagi

- **Przedmioty:** wyszukiwanie, przewijanie bez końca, sortowanie oraz filtrowanie po lokalizacji (razem z pudełkami w środku) i tagach (dowolny / wszystkie).
- **Lokalizacje:** drzewo pomieszczeń i pudełek z liczbą przedmiotów oraz wyszukiwaniem ignorującym polskie znaki.
- **Hierarchia tagów:** w formularzach i filtrach strzałka rozwija gałąź, a dotknięcie nazwy zaznacza tylko ten tag. Wyszukiwarka pokazuje pełną ścieżkę tagów nadrzędnych. Po zwinięciu gałęzi wybrane tagi nadal widać nad drzewem. Krótkie płaskie listy (do 8 tagów) wyświetlają się jako pastylki.
- **Szczegóły:** zdjęcia (powiększanie, zdjęcie główne, usuwanie), opis, szybka zmiana ilości, tagi, pola własne, zakup i gwarancja, załączniki.

---

## Dodawanie rzeczy, zdjęcia i PDF

### Szybkie katalogowanie

- **„+ Dodaj tutaj”:** w szczegółach dowolnego pokoju lub pudełka (także pustego) otwiera formularz z już wybranym miejscem. Typ (*Przedmiot* / *Pudełko* / *Lokalizacja*) zmienisz przyciskami na górze formularza.
- **„Zapisz i dodaj następny”:** na dole formularza nad klawiaturą — zapisuje i od razu czyści formularz, zachowując miejsce, typ i tagi, a kursor wraca do pola nazwy. U góry widać ostatnio dodaną rzecz i licznik serii.

### Zdjęcia i dokumenty PDF

- **Skąd:** systemowy aparat albo systemowy wybór zdjęć (do 10 naraz, bez dostępu do całej galerii).
- **Zmniejszanie:** domyślnie do 2560 px (ok. 1 MB) z poprawnym obrotem EXIF (do wyłączenia w **Ustawienia → Zdjęcia**). Pliki powyżej limitu serwera (ok. 11 MB) są zmniejszane zawsze.
- **Zarządzanie:** w podglądzie pełnoekranowym ⭐ ustawia zdjęcie główne (miniatura na liście), a 🗑 usuwa zdjęcie. Zdjęcia zrobione bez zasięgu widać w szczegółach jako czekające na wysłanie.
- **Dokumenty PDF:** dodawaj instrukcje, paragony i gwarancje z telefonu (tylko online), otwieraj je w zewnętrznej aplikacji, zapisuj w folderze **Pobrane** lub usuwaj.

---

## Laboratorium · Dodawanie ze zdjęcia (eksperymentalne)

Funkcja jest **domyślnie wyłączona**. Włącz ją w **Ustawienia → Laboratorium → Dodawanie ze zdjęcia · BETA**. W zakładce **Przedmioty** wybierz **Dodaj → Dodawanie ze zdjęcia** (albo zacznij od **Dodaj tutaj** w lokalizacji, pudełku lub przedmiocie, aby od razu ustawić miejsce dla całej serii).

1. Zrób zdjęcie lub wybierz je z galerii. Rozłóż rzeczy z odstępami na jednolitym tle.
2. Sprawdź do 20 ramek. Przeciągnij narożnik, przesuń ramkę lub dorysuj brakującą. Możesz cofnąć zmiany i ponowić wykrywanie. Szkło, odbicia i stykające się rzeczy mogą utrudniać wykrywanie.
3. Utwórz kolejkę, sprawdź miejsce i przejrzyj każdy kadr przed zapisem. Nazwy i liczby sztuk są podpowiedziami. Podobne rzeczy możesz połączyć lub zapisać osobno.

Analiza odbywa się na telefonie bez modelu AI. Aplikacja przechowuje roboczą kopię zdjęcia i szkice, aby można było wrócić do sesji. Przy zapisie na Twój serwer HomeBox trafia wybrany kadr ze wszystkim, co widać w ramce; zapisy offline czekają na synchronizację. Wyłączenie funkcji ukrywa sesję. **Usuń sesję** kasuje szkice i obrazy robocze z telefonu, zachowując zapisane rzeczy i pliki oczekujące na wysłanie.

---

## Tryb offline i synchronizacja w tle

- **Kopia lokalna:** telefon przechowuje kopię aktywnej kolekcji (listę, drzewo lokalizacji, tagi, szczegóły, a na Wi-Fi także miniatury zdjęć) i odświeża ją w tle. Przed zejściem w miejsce bez zasięgu (np. do piwnicy) użyj **Ustawienia → Tryb offline → Pobierz wszystko teraz** — szczególnie jeśli korzystasz z danych komórkowych.
- **Praca bez zasięgu:** u góry pojawia się pastylka **Tryb offline**. Działa przeglądanie, wyszukiwanie, filtry, skaner etykiet oraz zmiany (dodawanie, edycja, ilość, przenoszenie, zmiany hurtem, usuwanie, zdjęcia, nowe tagi). Oczekujące obiekty mają ikonkę `☁↑`, a pastylka pokazuje liczbę zmian. Nowe obiekty dostają tymczasowe ID podmieniane przy wysyłce — możesz offline założyć pudełko i od razu wkładać do niego rzeczy.
- **Scalanie trójstronne:** po powrocie sieci kolejka wysyła się w kolejności wykonania. Edycja zmienia na serwerze tylko faktycznie poprawione pola, więc nie nadpisze zmian zrobionych w innych polach np. z komputera.
- **Ochrona przed duplikatami:** dotknij pastylki, aby przejrzeć kolejkę. Po utracie odpowiedzi aplikacja blokuje automatyczne powtarzanie wysyłki pliku. Jeśli brakuje potwierdzenia utworzenia przedmiotu, tagu lub zdjęcia, sprawdź stan na serwerze przed kliknięciem *Ponów nieudane* (ponawia wszystkie wstrzymane zmiany i może utworzyć duplikaty).
- **Wysyłanie w tle:** domyślnie włączone (**Ustawienia → Tryb offline → Wysyłaj w tle**), wysyła kolejkę także przy zamkniętej aplikacji. Po wyłączeniu aplikacja nic nie robi w tle i wysyła zmiany tylko wtedy, gdy jest otwarta.
- **Czego nie zrobisz offline:** ustawiania zdjęcia głównego i usuwania zdjęć. Załączniki PDF działają offline tylko wtedy, gdy były wcześniej raz otwarte. Wylogowanie usuwa kopię i niewysłane zmiany (z ostrzeżeniem, jeśli coś czeka).

---

## Zmiany hurtem i przenoszenie

Przytrzymaj przedmiot na liście (albo dotknij ☑ obok „Zawartość” w pudełku/lokalizacji), zaznacz kolejne pozycje (ikona „zaznacz wszystko” u góry zaznacza całą listę; `✕` lub **Wstecz** kończy zaznaczanie) i otwórz menu `⋮`:

- **Przenieś:** jak w menedżerze plików. Aplikacja przechodzi do **Lokalizacji** z górnym paskiem „Przenoszenie: N obiektów” (*Anuluj* przerywa). Wejdź do pomieszczenia, pudełka (także pustego) lub innego przedmiotu i dotknij **Przenieś tutaj** u góry ekranu (umieszczone celowo wysoko, by nie kliknąć przypadkiem przy przewijaniu). Pudełka nie da się przenieść do niego samego ani do pudełka w środku. Pojedynczy obiekt przeniesiesz tak samo przez `⋮ → Przenieś`.
- **Tagi…:** lista trójstanowa — `✓` dodaje wszystkim, puste zdejmuje wszystkim, `–` zostawia bez zmian (mają go tylko niektóre). Można od razu utworzyć nowy tag.
- **Ilość…:** ustawia tę samą ilość wszystkim zaznaczonym.
- **Przenieś do archiwum:** z potwierdzeniem (przywracanie w **Lokalizacje → Archiwum**).
- **Etykiety:** otwiera arkusz etykiet QR do druku dla zaznaczonych pozycji.

Bez zasięgu zmiany hurtem trafiają do kolejki jako jedna pozycja i wysyłają się po powrocie połączenia.

---

## Usuwanie pudełek i archiwum

### Usuwanie pudełka lub lokalizacji z zawartością

Przy usuwaniu niepustego pudełka lub lokalizacji masz trzy opcje:
1. **Przenieść zawartość wyżej** (domyślnie),
2. **Zostawić zawartość bez miejsca**, albo
3. **Usunąć razem z całą zawartością** — obejmuje także zagnieżdżone pudełka i zarchiwizowane rzeczy (aplikacja wyświetla osobne ostrzeżenie z dokładną liczbą obiektów i usuwa je po kolei od najgłębszych).

### Archiwum

- **Zarchiwizowanie:** w szczegółach `⋮ → Przenieś do archiwum`. Obiekt znika z list, wyszukiwania i drzewa, ale nie zostaje usunięty.
- **Przywracanie:** w **Lokalizacje → Archiwum** (z wyszukiwarką) przycisk **Przywróć** odkłada obiekt na dawne miejsce (z krótkim *Cofnij*). Przywrócić można też z karty „W archiwum” w szczegółach. Działa offline.

---

## Etykiety QR do druku (PDF)

Otwórz z menu `⋮ → Etykieta do druku` (jeden obiekt) albo po zaznaczeniu wielu obiektów (`⋮ → Etykiety do druku`). Panel otwiera się do połowy ekranu — przesuń go w górę, aby rozwinąć ustawienia, podgląd PDF i drukowanie.

- **Treść etykiety:** kod QR, nazwa, numer zasobu (`#000-123`) i miejsce (np. „Garaż › Regał”).
- **Formaty:**
  - zwykła kartka A4 z dowolnymi rozmiarami (mała `50 × 25 mm`, średnia `70 × 37 mm`, duża `105 × 74 mm`, XL `148 × 105 mm`) i opcjonalnymi ramkami do wycinania,
  - arkusze naklejek A4 (`40 × 52,5 × 29,7 mm`, `24 × 70 × 37 mm`, `8 × 105 × 74 mm`),
  - drukarki etykiet (`62 × 29 mm`, `50 × 30 mm` — jedna etykieta na stronę).
- **Kopie i układ:** ustaw kopie globalnie lub osobno dla każdej etykiety (`0` = pomiń), pomiń zużyte pola na rozpoczętym arkuszu naklejek, włącz ramki do wycinania. Ostatnie ustawienia są zapamiętywane.
- **Format QR:** zgodny z HomeBox (`/item/<id>`, `/location/<id>`). Domyślnie zawiera adres serwera (preferowany `https://`), dzięki czemu zwykły aparat otworzy stronę przedmiotu; skaner aplikacji czyta obie wersje.
- **Wydruk:** **Drukuj** otwiera systemowe okno drukowania (drukarka w sieci lub *Zapisz jako PDF*); **Udostępnij PDF** wysyła plik np. do aplikacji drukarki etykiet. Przy formatach dla drukarki etykiet rozmiar papieru wybierz w oknie drukowania albo w aplikacji drukarki. Etykiety powstają z kopii offline (obiekty dodane offline dostaną etykietę po wysłaniu zmian).

---

## Skaner etykiet QR

- W zakładce **Skaner** skieruj aparat na kod QR z etykiety HomeBox (`/item/…`, `/location/…`, `/a/000-123`, z pełnym adresem dowolnej domeny albo sam numer zasobu) — otwiera obiekt także offline.
- **Sterowanie:** stuknięcie wyostrza, przyciski przybliżenia `1×`/`2×`/`3×` (gdy aparat obsługuje zoom), ikona latarki (szara = wył., biała = wł., widoczna w telefonach z lampą) oraz `⌨` do ręcznego wpisania numeru zasobu (np. `000-123`).
- **Inny kod:** po zeskanowaniu zwykłego kodu kreskowego produktu aplikacja proponuje wyszukanie go wśród przedmiotów.
- **Prywatność i silnik:** domyślny silnik **zxing-cpp** (Apache-2.0) działa wyłącznie na telefonie (obraz nigdzie nie jest wysyłany) i dobrze radzi sobie z kodami pod kątem, małymi i rozmytymi. (Własną kompilację można zbudować z ML Kit — zob. [Budowanie](BUILDING.pl.md#silnik-skanera-kodów).)

---

## Konserwacja i wartość inwentarza

### Konserwacja

- W szczegółach przedmiotu sekcja **Konserwacja** pokazuje najbliższy termin i ostatni wpis; dotknięcie otwiera dziennik przeglądów, serwisu i wymian (wpisy wykonane i zaplanowane, koszt, notatki).
- **„Wykonane”** przy zaplanowanym wpisie wpisuje dzisiejszą datę i pozwala jednym dotknięciem zaplanować kolejny termin (za **1, 3, 6 lub 12 miesięcy**).
- Wpisy po terminie lub wypadające w ciągu 7 dni pojawiają się jako karta nad listą przedmiotów; pełna lista terminów w kolekcji jest pod kartą lub w **Ustawienia → Funkcje → Zaplanowana konserwacja**.
- Serwer HomeBox może sam wysyłać przypomnienia w dniu terminu przez **Administracja → Powiadomienia**.
- Wymaga połączenia z serwerem. Całość można ukryć: **Ustawienia → Funkcje → Konserwacja**.

### Wartość inwentarza

Włącz w **Ustawienia → Funkcje → Wartość inwentarza** (domyślnie wyłączone). Nad listą przedmiotów pojawia się karta z łączną wartością (`cena zakupu × ilość`, bez archiwum — tak samo jak na serwerze HomeBox) i liczbą wycenionych przedmiotów. Po rozwinięciu pokazuje najcenniejsze miejsca (z zawartością pudełek); dotknięcie filtruje listę. Liczona na telefonie z kopii offline, więc działa bez zasięgu.

---

## Kolekcje, konta i zaproszenia

### Kolekcje (np. drugi dom)

Kolekcja to osobny „dom” w HomeBox: własne lokalizacje, przedmioty, tagi i typy.

- **Przełączanie:** w zakładce **Lokalizacje** nad drzewem dotknij nazwy kolekcji (np. `🏠 Dom ▾`). Wybór przełącza całą aplikację: listę, drzewo, skaner, formularze i Administrację.
- **Tworzenie i usuwanie:** w tym samym oknie; obie akcje wymagają podania hasła (usuwać może tylko właściciel, i nie jedyną kolekcję na koncie). Jeśli usuwasz aktualnie otwartą kolekcję, aplikacja przełącza się na domyślną. Nowa kolekcja przejmuje bieżącą walutę i podstawowe typy (*Lokalizacja*, *Przedmiot*, *Pudełko*). Kolekcja bez typów (np. utworzona na stronie) pokazuje kartę **Utwórz podstawowe typy**.
- **Offline i utrata dostępu:** kopia offline trzyma jedną aktywną kolekcję; przed przełączeniem trzeba wysłać lub odrzucić oczekujące zmiany. Po utracie dostępu do wybranej kolekcji aplikacja zachowuje kolejkę i zdjęcia lokalnie do czasu przywrócenia dostępu (wylogowanie je usuwa).

### Konta i zaproszenia

- **Nowe konto:** na ekranie logowania „Nie masz konta? Załóż je” (imię, e-mail, hasło min. 6 znaków, opcjonalnie kod zaproszenia). Bez kodu powstaje własna nowa kolekcja z walutą z regionu telefonu, podstawowymi typami i przetłumaczonymi domyślnymi pokojami/tagami. Z kodem konto od razu dołącza do kolekcji osoby zapraszającej. Przy wyłączonej rejestracji na serwerze (`HBOX_OPTIONS_ALLOW_REGISTRATION=false`) aplikacja to wykrywa i pozwala założyć konto z kodem.
- **Zaproszenie:** **Lokalizacje → nazwa kolekcji → Zaproś** (tylko właściciel) — liczba użyć i ważność (`1 / 7 / 30` dni) generuje jednorazowy kod, link (`adres-serwera/?token=KOD`) i kod QR.
- **Dołączenie:** **Lokalizacje → nazwa kolekcji → Dołącz kodem** (sam kod albo pełny link) lub zeskanowanie kodu QR zaproszenia w zakładce **Skaner**.

---

## Administracja serwera

Wejście: **Ustawienia → Administracja serwera → Otwórz administrację**. Wymaga ponownego podania hasła (przy sesji z kluczem API przyjmuje hasło lub ten sam klucz). Odblokowanie trwa **10 minut** od ostatniej czynności i znika po ponad **2 minutach** poza aplikacją; kłódka u góry blokuje od razu. Wymaga połączenia z serwerem.

| Sekcja | Co można zrobić |
|---|---|
| **Konto** | nazwa i e-mail, zmiana hasła (aktualizuje też zapamiętane hasło), klucze API (token widać tylko raz), wylogowanie ze wszystkich urządzeń, usunięcie konta (wymaga wpisania „USUŃ”) |
| **Kolekcja** | nazwa i waluta, statystyki, członkowie (usuwanie innych), zaproszenia (kod widać tylko raz), lista Twoich kolekcji |
| **Powiadomienia** | adresy Shoutrrr (ntfy, Telegram, Discord, Gotify, e-mail…): dodawanie, edycja, włącz/wyłącz, test, usuwanie |
| **Typy obiektów** | dodawanie, zmiana nazwy, oznaczenie jako lokalizacja, usuwanie |
| **Tagi** | nazwa, kolor, tag nadrzędny (drzewo tagów), usuwanie |
| **Narzędzia** | eksport CSV i zestawienie (bill of materials) do **Pobranych** (pod prawdziwą nazwą pliku, z *Otwórz* / *Pokaż w Pobranych*); kopie zapasowe ZIP (tworzenie, pobieranie do **Pobranych** — także w tle z powiadomieniem o postępie, przełącznik **Pobieranie i przywracanie w tle** — usuwanie, **przywracanie z pliku** do nowej kolekcji bez ruszania obecnych danych); naprawy danych (numery zasobu, miniatury, zdjęcia główne, daty, identyfikatory importu); wyczyszczenie inwentarza — usuwa wszystkie przedmioty **i lokalizacje** (wymaga wpisania „USUŃ” / „usun”) |

Na stronie HomeBox pozostają: import CSV i szablony.

---

## Język i bezpieczeństwo

- **Język:** w **Ustawienia → Wygląd → Język** wybierz *Systemowy* (domyślnie) lub jeden z języków dostępnych offline (działa od razu, bez restartu; na Androidzie 13+ również w ustawieniach systemu: **Aplikacje → HomeBox → Język**). Philip ([@Hellraiser28](https://github.com/Hellraiser28)) poprawił niemieckie tłumaczenie przygotowane z pomocą AI w [PR #5](https://github.com/xSoniak/homebox-android-client/pull/5). Francuski, hiszpański, włoski i rosyjski to wstępne tłumaczenia automatyczne. Wszystkie tłumaczenia mogą zawierać błędy. Zapraszamy do zgłaszania poprawek. Brakujące wpisy wyświetlają się po angielsku. [Instrukcja dla tłumaczy](translations/TRANSLATING.pl.md).
- **Bezpieczeństwo:** token sesji, klucz API i opcjonalne hasło (zapisywane do automatycznego ponownego logowania; brak hasła w kodzie źródłowym, wyłączenie *Zapamiętaj hasło* od razu je kasuje) są szyfrowane AES-256 w **Android Keystore**. Pola hasła i klucza API pokazują usługom ułatwień dostępu same kropki; skopiowany kod zaproszenia ma flagę poufności (Android 13+ ukrywa go w podglądzie schowka, a klawiatura nie podpowiada go później); kopia w chmurze i transfer na nowy telefon są wyłączone (`allowBackup=false` + reguły dla Androida 12+).
