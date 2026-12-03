# SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
# SPDX-License-Identifier: AGPL-3.0-or-later

# Używane tylko przy homebox.scanner=mlkit (zob. app/build.gradle.kts).

# ML Kit (skaner kodów): komponenty są wyszukiwane przez refleksję. Bez tych reguł
# wersja release wywracała się przy otwarciu skanera (NPE w BarcodeScanning.getClient).
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode_bundled.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class com.google.android.gms.vision.** { *; }
-dontwarn com.google.mlkit.**
