# Правила R8/ProGuard для release-збірки
# Gson створює DTO через рефлексію, тому поля класів мережевого шару не можна перейменовувати
-keep class ua.kpi.energyhousing.core.net.dto.** { *; }
-keepattributes Signature, *Annotation*
