# Tłumaczenie HomeBox

[English](TRANSLATING.md)

1. Otwórz [angielski plik źródłowy](../../app/src/main/res/values/strings.xml). Zachowaj nagłówek licencji SPDX. Możesz dopisać informację o swoim autorstwie.
2. Dla niemieckiego utwórz `app/src/main/res/values-de/strings.xml`. Zamiast `de` możesz użyć dwu- lub trzyliterowego kodu języka zapisanego małymi literami. Przykład dla odmiany regionalnej to `values-pt-rBR`. Każde tłumaczenie umieszczamy w jednym pliku. Inne kwalifikatory Androida wymagają wcześniejszego uzgodnienia.
3. Tłumacz treść elementów. Zachowaj nazwy kluczy, argumenty takie jak `%1$s` i `%2$d`, znaki specjalne XML i Androida oraz podziały wierszy. Pomiń wpisy z `translatable="false"`. Przy liczbie mnogiej dodaj formy właściwe dla języka, w tym obowiązkowo `other`.
4. Pomiń całe nieprzetłumaczone wpisy. Podczas kompilacji brakujące klucze otrzymają angielską treść. Angielski i polski muszą być kompletne. Po zmianie treści angielskiej warto sprawdzić wcześniejsze tłumaczenia.
5. Otwórz pull request. GitHub automatycznie sprawdzi plik. Opcjonalnie uruchom w katalogu projektu `python3 tools/translations.py` oraz `./gradlew assembleDebug`. Sprawdź **Ustawienia → Wygląd → Język** i długie napisy na wąskim ekranie.

[Przykład pliku XML](TRANSLATING.md). Gradle wykrywa języki podczas kompilacji. Tłumaczenia są częścią APK i działają offline. Lista pokazuje nazwy we własnych językach. Opisy sklepowe i zrzuty w Fastlane są osobnymi materiałami.
