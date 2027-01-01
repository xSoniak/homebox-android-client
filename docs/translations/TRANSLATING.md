# Translate HomeBox

[Polski](TRANSLATING.pl.md)

Philip ([@Hellraiser28](https://github.com/Hellraiser28)) revised the AI-assisted German translation in [PR #5](https://github.com/xSoniak/homebox-android-client/pull/5). French, Spanish, Italian and Russian are preliminary machine translations. Translations may contain errors. Corrections are welcome. Missing entries use English.

To correct an existing translation, edit only the affected entries in its file. In your pull request, include the screen name, the original wording, your suggestion and the reason. You can also [report a translation issue](https://github.com/xSoniak/homebox-android-client/issues/new) without editing code.

`de` · Deutsch · `fr` · Français · `es` · Español · `it` · Italiano · `ru` · Русский

1. Use [the English source](../../app/src/main/res/values/strings.xml) as a reference. Keep the SPDX license header and add your own attribution if desired.
2. Create `app/src/main/res/values-de/strings.xml` for German. Replace `de` with a two- or three-letter lowercase language code. For a regional translation use a folder such as `values-pt-rBR`. Stick to one file per language. For scripts or other Android qualifiers, discuss support first.
3. Translate the text inside each element. Preserve key names, numbered arguments such as `%1$s` and `%2$d`, XML escapes, Android escapes and line breaks. Skip entries marked `translatable="false"`. Include the plural forms your language needs, always including `other`.
4. Omit unfinished entries entirely. The build supplies English for missing keys. English and Polish must be complete. Check existing translations when English wording changes.
5. Submit a pull request. GitHub checks the file automatically. Optionally run `python3 tools/translations.py` from the project root and build with `./gradlew assembleDebug`. Check the picker under **Settings → Appearance → Language** and try long labels on a narrow screen.

For example, a partial German file could start with the following content.

```xml
<!-- SPDX-FileCopyrightText: 2027 HomeBox Android Client contributors -->
<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
<resources>
    <string name="common_save">Speichern</string>
</resources>
```

Gradle discovers translations during the build. They ship inside the APK and work offline. The language picker uses native names. Store descriptions and screenshots in Fastlane are separate.
