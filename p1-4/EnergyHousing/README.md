# ЕкоДім – енергоефективний житловий комплекс

Практична робота №1 (практичні заняття 1–4) з дисципліни «Розробка програмного забезпечення мобільних пристроїв».
Виконав: Найчук Дмитро, група ТВ-31. Варіант 11 – «Енергоефективний житловий комплекс».

Android-застосунок на Kotlin + Jetpack Compose. Усередині один проєкт з перемикачем ПР1–ПР4 і рівнів складності
(базовий, середній, просунутий):

| Заняття | Що реалізовано |
|---|---|
| ПР1 | Hello World, моніторинг споживання, випадкове оновлення, анімація значень, MaterialTheme |
| ПР2 | Gradle Version Catalog, модуль `:core` з розрахунками, енергобаланс комплексу, графік Vico |
| ПР3 | Composable-функції, Image/Text/Button, режими роботи комплексу, адаптивний layout |
| ПР4 | Екрани входу та реєстрації мешканця, валідація, стан завантаження, адаптивність |

## Структура

```
app/   – Android-застосунок (UI на Compose): pr1/, pr2/, pr3/, pr4/, ui/theme, ui/common
core/  – чистий Kotlin-модуль: energy/ (EnergyCalculator, EnergySimulator, ModeAdvisor), auth/ (AuthValidator, ResidentRepository)
gradle/libs.versions.toml – централізовані версії залежностей
screenshots/ – знімки екранів, отримані скріншот-тестами
```

## Збірка

- Android Studio: File → Open → тека проєкту.
- Командний рядок: `./gradlew :app:assembleDebug` (APK у `app/build/outputs/apk/debug/`).
- Unit-тести логіки: `./gradlew :core:test`.
- Скріншоти без емулятора (Robolectric + Roborazzi): `./gradlew :app:recordRoborazziDebug`.

Тестовий мешканець для входу: квартира `12` (або `olena@ecocity.ua`), пароль `Eco2026!`.
