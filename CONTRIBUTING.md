# Contributing

Thanks for your interest! Bug reports, ideas and pull requests are welcome.

## Before you start

- For larger changes, open an issue first so we can agree on the approach.
- The app targets **HomeBox 0.27+**. If you rely on an API detail, verify it against a real server (see [Architecture & API Notes](docs/ARCHITECTURE.md#homebox-027-api-notes)) – the Swagger file does not always match reality.

## Development

See [Building & Testing](docs/BUILDING.md) for full setup, signing, scanner engine selection and E2E screen tests.

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest assembleDebug
```

- Kotlin official code style (`kotlin.code.style=official`).
- UI texts go to **both** `app/src/main/res/values/strings.xml` (English) and `app/src/main/res/values-pl/strings.xml` (Polish). Use `str(R.string.x)` / `plural(...)` from `util/Texts.kt`.
- See the [Translation guide](docs/translations/TRANSLATING.md) to review existing translations (`de`, `es`, `fr`, `it`, `ru`) or add a new language.
- Pure logic (tree building, merging, parsing) belongs in `domain/` and should have unit tests.
- Every source file starts with an SPDX header (CI checks it):
  ```kotlin
  // SPDX-FileCopyrightText: 2027 HomeBox Android Client contributors
  // SPDX-License-Identifier: AGPL-3.0-or-later
  ```
  (`#` comments in `.py`/`.pro`/`.yml`/`.toml`/`.properties`, `<!-- … -->` in XML).
- Never commit server addresses, credentials, tokens or signing keys. Use `example.com` / `192.168.1.10` in examples.

## Pull requests

- Keep them focused on one change and describe how you tested it (emulator/phone, HomeBox version).
- Make sure `./gradlew testDebugUnitTest` passes.

## License of contributions

By submitting a pull request you agree that your contribution is licensed under the [GNU Affero General Public License v3.0 or later](LICENSE), like the rest of the project.
