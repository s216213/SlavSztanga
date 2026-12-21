# Gson serializuje DTO po nazwach pól — R8 nie może ich zmieniać.
-keep class pl.cksslavia.slavsztanga.data.** { *; }
# DTO trenera żyją w pakiecie trener (TrainerApi.kt), a część modeli UI
# w pakiecie ui — Gson czyta je po nazwach pól, R8 nie może ich zmieniać.
-keep class pl.cksslavia.slavsztanga.trener.** { *; }
-keep class pl.cksslavia.slavsztanga.ui.** { *; }
-keepattributes Signature, *Annotation*
