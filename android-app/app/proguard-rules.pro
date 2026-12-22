# Gson DTO (także w :shared consumer-rules.pro) i atrybuty dla Retrofit/Hilt.
-keep class pl.cksslavia.slavsztanga.data.** { *; }
# DTO trenera żyją w pakiecie trener (TrainerApi.kt), a część modeli UI
# w pakiecie ui — Gson czyta je po nazwach pól, R8 nie może ich zmieniać.
-keep class pl.cksslavia.slavsztanga.trener.** { *; }
-keep class pl.cksslavia.slavsztanga.ui.** { *; }
-keep class pl.cksslavia.slavsztanga.update.** { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
