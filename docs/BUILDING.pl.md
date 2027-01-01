# Budowanie, instalacja i testy

[English](BUILDING.md) · **Polski** · [Powrót do README](../README.pl.md)

## Budowanie ze źródeł

### Sposób A – Android Studio (z myszką)

1. Zainstaluj [Android Studio](https://developer.android.com/studio), uruchom je, kliknij **Open** i wskaż folder `homebox-android-client`.
2. Poczekaj na zakończenie *Gradle sync* (za pierwszym razem pobiera zależności i potrwa kilka minut). Jeśli pojawi się prośba o **Android SDK Platform 37.2**, zaakceptuj ją.
3. Wybierz **Build → Generate App Bundles or APKs → Build APK(s)** (albo **Run ▶** z podłączonym telefonem).
4. Gdy w prawym dolnym rogu pojawi się *„APK(s) generated successfully”*, kliknij **locate**, aby otworzyć folder z plikiem.
   - Domyślna wersja *debug* działa tak samo, tylko jest nieco większa i wolniejsza. Zalecaną wersję *release* zbudujesz, wybierając wcześniej **Build → Select Build Variant… → `release`** i powtarzając budowanie.

### Sposób B – linia poleceń (Gradle)

Wymaga **JDK 17+** (zalecany Temurin 21) oraz **Android SDK** z platformą `platforms;android-37.2`.

```bash
cd homebox-android-client
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest   # testy jednostkowe
./gradlew assembleRelease     # pliki APK w app/build/outputs/apk/release/
```

### Pliki wynikowe APK

Zbudowane pliki znajdziesz w `app/build/outputs/apk/release/` (albo `…/apk/debug/`):

| Plik | Dla kogo |
|---|---|
| `app-arm64-v8a-release.apk` | Prawie każdy telefon z ostatnich lat (**zalecany**, ok. 5 MB) |
| `app-universal-release.apk` | Gdy instalacja zgłosi „aplikacja niezgodna z urządzeniem” oraz dla starych telefonów 32-bit (ok. 7,5 MB) |
| `app-x86_64-release.apk` | Emulator x86-64 na komputerze (ok. 5 MB) |

Biblioteka skanera jest kodem natywnym kompilowanym osobno dla każdego procesora, stąd większy rozmiar pliku uniwersalnego. Wersje *release* i *debug* mogą być zainstalowane obok siebie (*debug* ma dopisek `.debug`).

## Instalacja pliku APK na telefonie

### Bez kabla (najprościej)

1. Prześlij plik `.apk` na telefon (np. komunikator, e-mail, dysk w chmurze) i otwórz go w aplikacji *Pliki* (np. w *Pobranych*).
2. Zezwól na **instalowanie nieznanych aplikacji** z tej aplikacji.
3. Kliknij **Zainstaluj**. Przy ostrzeżeniu Play Protect („nieznany deweloper”) wybierz **Zainstaluj mimo to** — to normalne dla aplikacji spoza Sklepu Play.

### Kablem USB (ADB)

1. Na telefonie włącz **Opcje programisty** (*Ustawienia → Informacje o telefonie → stuknij 7 razy w Numer kompilacji*) i włącz **Debugowanie USB**.
2. Podłącz telefon, zaakceptuj komunikat na ekranie i uruchom:
   ```bash
   ~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/release/app-arm64-v8a-release.apk
   ```

## Podpisywanie wydań (Release signing)

Bez konfiguracji wersja *release* jest podpisana lokalnym kluczem debug (`~/.android/debug.keystore`) — wystarczającym do użytku prywatnego.

Aby podpisywać własnym kluczem, skopiuj `keystore.properties.example` jako `keystore.properties` i uzupełnij dane albo ustaw zmienne środowiskowe w CI:
- `HOMEBOX_KEYSTORE_FILE`
- `HOMEBOX_KEYSTORE_PASSWORD`
- `HOMEBOX_KEY_ALIAS`
- `HOMEBOX_KEY_PASSWORD`

Zarówno `keystore.properties`, jak i pliki `*.jks` są wykluczone z repozytorium (`.gitignore`).

> **Pilnuj kopii klucza:** aktualizację „na wierzch” da się zainstalować tylko wtedy, gdy nowy APK ma ten sam podpis co obecna aplikacja.

## Silnik skanera kodów

Domyślnie cała aplikacja jest w 100% wolnym oprogramowaniem:
- **Odczyt kodów:** [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp) (Apache-2.0) — dużo lepiej niż ZXing w Javie radzi sobie z kodami pod kątem, małymi i rozmytymi.
- **Generowanie QR na etykietach:** [ZXing](https://github.com/zxing/zxing) (Apache-2.0).

Można przełączyć odczyt na Google ML Kit (zamknięta biblioteka z wbudowanym modelem; nieco lepsza w słabym świetle i z daleka) w pliku `gradle.properties`:

```properties
homebox.scanner=mlkit   # domyślnie: zxing
```

Albo dla jednego builda:

```bash
./gradlew assembleRelease -Phomebox.scanner=mlkit
```

Kod obu silników znajduje się w `app/src/scannerZxing` i `app/src/scannerMlkit` (implementują `BarcodeEngine`). Zależności ML Kit i reguły ProGuard (`app/proguard-mlkit.pro`) są dołączane tylko po jego wybraniu.

## Kompilacja dla F-Droida

Uniwersalny APK bez podpisu zbudujesz poleceniem:

```bash
./gradlew :app:assembleRelease -Phomebox.fdroid=true
```

Tryb wymaga silnika ZXing i pomija lokalne klucze. [Konfiguracja dla fdroiddata](fdroid/pl.homebox.client.yml) usuwa opcjonalne zależności ML Kit z drzewa źródeł przed skanowaniem. To projekt zgłoszenia — aplikacja nie jest jeszcze dostępna w F-Droidzie.

## Testy

### Testy jednostkowe

```bash
./gradlew testDebugUnitTest
```

### Testy ekranów (`androidTest`)

W `app/src/androidTest` znajdują się testy E2E klikające po aplikacji jak użytkownik (logowanie hasłem i kluczem API, złe hasło, dodanie przedmiotu, dodanie offline i synchronizacja, przełącznik języka i zasoby tłumaczeń, migracja bazy i kolejka zmian) przeciwko **prawdziwemu serwerowi HomeBox 0.27+**.

Wymagają uruchomionego emulatora i testowego serwera z włączoną rejestracją — testy same zakładają konto `uitest@example.com`. **Nigdy nie uruchamiaj ich na serwerze z prawdziwymi danymi.**

```bash
# serwer na tym komputerze, port 7745 (emulator widzi go jako 10.0.2.2)
./gradlew connectedDebugAndroidTest

# inny adres serwera
./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.homeboxUrl=http://10.0.2.2:3100
```

Na GitHubie (`.github/workflows/build.yml`) testy jednostkowe, lint, sprawdzanie nagłówków SPDX, testy tłumaczeń i testy ekranów uruchamiają się automatycznie przy każdej zmianie z oficjalnym serwerem HomeBox 0.27.1.
