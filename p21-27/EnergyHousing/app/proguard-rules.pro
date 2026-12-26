# Правила R8/ProGuard для release-збірки
# Gson створює DTO через рефлексію, тому поля класів мережевого шару не можна перейменовувати
-keep class ua.kpi.energyhousing.core.net.dto.** { *; }
-keepattributes Signature, *Annotation*
# ПР22, ПР23: файли JSON – поля цих класів також читаються через рефлексію
-keep class ua.kpi.energyhousing.core.files.*Json { *; }
-keep class ua.kpi.energyhousing.core.media.MediaItem { *; }
-keepclassmembers enum ua.kpi.energyhousing.core.media.MediaKind { *; }
# Зрозумілі номери рядків у звітах про падіння (назви файлів приховано)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
