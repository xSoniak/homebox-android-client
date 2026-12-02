# Biblioteki (Retrofit, kotlinx.serialization, OkHttp, Hilt) dostarczają własne reguły R8.
# Poniżej tylko uzupełnienia.

# Zachowaj atrybuty potrzebne Retrofitowi do odczytu typów generycznych i adnotacji.
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, AnnotationDefault

# Modele JSON (DTO) – bezpieczniej zachować nazwy klas, ułatwia diagnostykę błędów.
-keep,allowobfuscation,allowshrinking class pl.homebox.client.data.remote.dto.** { *; }

-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ML Kit (skaner kodów): komponenty są wyszukiwane przez refleksję. Bez tych reguł
# wersja release wywracała się przy otwarciu skanera (NPE w BarcodeScanning.getClient).
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode_bundled.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class com.google.android.gms.vision.** { *; }
-dontwarn com.google.mlkit.**
