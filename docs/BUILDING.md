# Building, Installing & Testing

**English** · [Polski](BUILDING.pl.md) · [Back to README](../README.md)

## Build from source

### Android Studio

1. Open the project folder (**File → Open**).
2. Wait for *Gradle sync* (the first run downloads dependencies and may take a few minutes). Install **Android SDK Platform 37.2** if prompted.
3. Choose **Build → Generate App Bundles or APKs → Build APK(s)**, or click **Run ▶** with a phone connected.
4. When *“APK(s) generated successfully”* appears in the bottom-right corner, click **locate** to open the output folder.
   - The default *debug* build works the same way, just slightly larger and slower. To build the recommended *release* variant, switch **Build → Select Build Variant…** to `release` and build again.

### Command line (Gradle)

Requires **JDK 17+** (Temurin 21 recommended) and the **Android SDK** with `platforms;android-37.2`.

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleRelease     # APKs in app/build/outputs/apk/release/
```

### Output APK files

Built APKs are placed in `app/build/outputs/apk/release/` (or `…/apk/debug/`):

| File | Use for |
|---|---|
| `app-arm64-v8a-release.apk` | Almost every modern phone (**recommended**, ~5 MB) |
| `app-universal-release.apk` | If the phone reports “app not compatible”, and older 32-bit phones (~7.5 MB) |
| `app-x86_64-release.apk` | x86-64 emulator (~5 MB) |

The scanner library is native code compiled separately per CPU architecture, which is why the universal APK is larger. Release and debug builds can coexist on the same device (debug uses the `.debug` application ID suffix).

## Installing an APK on a phone

### Without a cable

1. Copy or send the `.apk` file to your phone and open it in the *Files* app (e.g. in *Downloads*).
2. Allow **Install unknown apps** for that app when prompted.
3. Tap **Install**. If Play Protect warns about an unknown developer, choose **Install anyway**.

### Over USB (ADB)

1. On the phone, enable **Developer options** (*Settings → About phone → tap Build number 7 times*) and turn on **USB debugging**.
2. Connect the phone, accept the USB debugging prompt, and run:
   ```bash
   ~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/release/app-arm64-v8a-release.apk
   ```

## Release signing

Without configuration, release builds are signed with your local debug key (`~/.android/debug.keystore`) — fine for personal use.

To sign with your own key, copy `keystore.properties.example` to `keystore.properties` and fill it in, or set the CI environment variables:
- `HOMEBOX_KEYSTORE_FILE`
- `HOMEBOX_KEYSTORE_PASSWORD`
- `HOMEBOX_KEY_ALIAS`
- `HOMEBOX_KEY_PASSWORD`

Both `keystore.properties` and `*.jks` files are git-ignored.

> **Keep your key safe:** An update can only be installed over an existing app signed with the same key.

## Barcode scanner engine

The app is 100% free software by default:
- **Reading codes:** [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp) (Apache-2.0) — handles angled, small, and blurry labels much better than Java ZXing.
- **Generating label QR codes:** [ZXing](https://github.com/zxing/zxing) (Apache-2.0).

You can switch the reader to Google ML Kit (proprietary bundled model; slightly better in poor light or at a distance) in `gradle.properties`:

```properties
homebox.scanner=mlkit   # default: zxing
```

Or for a single build:

```bash
./gradlew assembleRelease -Phomebox.scanner=mlkit
```

The engines live in `app/src/scannerZxing` and `app/src/scannerMlkit` (both implement `BarcodeEngine`). ML Kit dependencies and ProGuard rules (`app/proguard-mlkit.pro`) are included only when selected.

## F-Droid build

Build an unsigned universal APK with:

```bash
./gradlew :app:assembleRelease -Phomebox.fdroid=true
```

This mode requires ZXing and skips local signing. The [packaging recipe](fdroid/pl.homebox.client.yml) strips optional ML Kit dependencies from the build tree before scanning. It is a draft for `fdroiddata` and does not imply store availability yet.

## Testing

### Unit tests

```bash
./gradlew testDebugUnitTest
```

### End-to-end screen tests (`androidTest`)

`app/src/androidTest` runs UI tests (password and API-key sign-in, wrong password, adding an item, adding an item offline and syncing later, language picker & locale resources, database migration, and queue recovery) against a **real HomeBox 0.27+ server**.

Requires a running emulator and a throw-away HomeBox server with registration enabled — the tests create `uitest@example.com`. **Never point them at a server with real data.**

```bash
# server on this computer, port 7745 (emulator sees it as 10.0.2.2)
./gradlew connectedDebugAndroidTest

# custom server address
./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.homeboxUrl=http://10.0.2.2:3100
```

GitHub Actions (`.github/workflows/build.yml`) runs unit tests, lint, SPDX header checks, translation checks, and screen tests against the official HomeBox 0.27.1 binary on every push.
