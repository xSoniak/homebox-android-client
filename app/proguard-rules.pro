# SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
# SPDX-License-Identifier: AGPL-3.0-or-later

# Biblioteki (Retrofit, kotlinx.serialization, OkHttp, Hilt) dostarczają własne reguły R8.
# Poniżej tylko uzupełnienia.

# Zachowaj atrybuty potrzebne Retrofitowi do odczytu typów generycznych i adnotacji.
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, AnnotationDefault

# Modele JSON (DTO) – bezpieczniej zachować nazwy klas, ułatwia diagnostykę błędów.
-keep,allowobfuscation,allowshrinking class pl.homebox.client.data.remote.dto.** { *; }

-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
