# ЕкоДім – енергоефективний житловий комплекс (ПР5–ПР8)

Практична робота №2 (практичні заняття 5–8) з дисципліни «Розробка програмного забезпечення мобільних пристроїв».
Виконав: Найчук Дмитро, група ТВ-31. Варіант 11 – «Енергоефективний житловий комплекс».

Продовження проєкту з ПР1–ПР4: той самий застосунок, до якого додано заняття 5–8. Перемикач угорі екрана
вибирає заняття (ПР1–ПР8) і рівень складності.

| Заняття | Що реалізовано |
|---|---|
| ПР5 | Navigation Compose: NavHost, аргументи маршрутів, повернення результату, sealed class Screen, вхід, NavigationBar / NavigationRail |
| ПР6 | Форми з валідацією: помилки під полями, helper text, перевірка «на льоту», надійність пароля, асинхронна перевірка унікальності, стан завантаження |
| ПР7 | MVVM: ViewModel + LiveData (observeAsState), кілька StateFlow і combine, UiState Loading/Success/Error з корутинами |
| ПР8 | Room: Entity, DAO, Database, Repository; CRUD і пошук, зв'язки між таблицями, транзакції, агрегатні запити, кеш тарифу з «віддаленого» джерела, фільтрація і сортування |

## Структура

```
core/  – бізнес-логіка (Kotlin/JVM): energy/, auth/, housing/ (демо-дані), forms/ (правила валідації), monitoring/ (сервіс диспетчерської)
app/   – Android-застосунок:
         pr1..pr4/          – екрани ПР1–ПР4
         pr5/               – навігація (Screen.kt, components/)
         pr6/               – форми (components/FormComponents.kt)
         pr7/basic, medium, advanced/{ui,viewmodel} – MVVM
         pr8/               – екрани і ViewModel для Room
         data/db, data/remote, data/repository – шар даних (Room, віддалене джерело, репозиторії)
         EcoDimApplication.kt – контейнер залежностей
screenshots/ – знімки екранів ПР5–ПР8, отримані скріншот-тестами
```

## Збірка

- Android Studio: File → Open → тека проєкту.
- `./gradlew :app:assembleDebug` – APK у `app/build/outputs/apk/debug/`.
- `./gradlew :core:test` – unit-тести логіки; `./gradlew :app:testDebugUnitTest --tests '*RoomDaoTest*'` – тести Room.
- `./gradlew :app:recordRoborazziDebug` – скріншот-тести без емулятора (Robolectric + Roborazzi).

Тестовий мешканець для входу: квартира `12`, пароль `Eco2026!`.
