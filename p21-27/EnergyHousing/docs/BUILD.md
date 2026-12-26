# Збірка і підпис

## Варіанти

| | debug | release |
|---|---|---|
| **dev** | «ЕкоДім DEV», навчальні інструменти, без оптимізації | навчальні інструменти + R8 |
| **prod** | без навчальних інструментів | версія для користувачів: R8, підпис, без налагодження |

## Команди (Windows: `gradlew.bat`)

```
./gradlew :app:installDevDebug        # встановити версію для розробки
./gradlew qualityCheck                # тести, Lint, покриття
./gradlew :app:assembleProdRelease    # app/build/outputs/apk/prod/release/app-prod-release.apk
./gradlew :app:bundleProdRelease      # app/build/outputs/bundle/prodRelease/app-prod-release.aab
```

## Підпис

1. Ключ створюється один раз:
   `keytool -genkeypair -v -keystore ecodim-release.jks -alias ecodim -keyalg RSA -keysize 4096 -validity 10000`
2. У корені проєкту створюється `keystore.properties` (файл є в `.gitignore`):
   ```
   storeFile=D:/keys/ecodim-release.jks
   storePassword=...
   keyAlias=ecodim
   keyPassword=...
   ```
3. Перевірка підпису: `apksigner verify --verbose --print-certs app-prod-release.apk`

Без `keystore.properties` проєкт теж збирається, але release-файл буде непідписаним.
Ключ потрібно зберігати окремо від проєкту: без нього не можна оновити вже встановлений застосунок.

## Що перевірити перед випуском

1. Збільшити `versionCode` у `app/build.gradle.kts`.
2. Виконати `qualityCheck`.
3. Встановити саме release-версію, відкрити ПР27 → «Середній» і запустити перевірку.
4. Зберегти `app/build/outputs/mapping/prodRelease/mapping.txt`: без нього звіти про збої не прочитати.
