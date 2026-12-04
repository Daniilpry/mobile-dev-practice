# PW6 — Substation PW6 (варіант 17 «Підстанція з автоматизованим управлінням»)

Практична робота № 6 (заняття 21–27) з дисципліни «Розробка ПЗ мобільних пристроїв».
Тема: робота з CSV і JSON, фотографіями та документами, PDF, unit- та UI-тести, моніторинг ресурсів пристрою,
збірка APK/AAB, публікація у Google Play та презентація проєкту.

Студент: Прудкогляд Данііл Олексійович, ТВ-32. Kotlin + Jetpack Compose (Material 3), minSdk 26, targetSdk 35.

## Структура застосунку

Сім розділів не вміщаються у нижню навігацію, тому застосунок починається з **екрана-меню** (список карток,
Navigation Compose). У кожному розділі є кнопка «Назад» (стрілка у верхній панелі та системна кнопка).

| Заняття | Розділ | Що реалізовано |
|---|---|---|
| 21 | Анімація та візуалізація даних | `animate*AsState` (дугові індикатори U/I/T), `AnimatedVisibility` (аварійний банер), `AnimatedContent` (статус і лічильник), `rememberInfiniteTransition` (пульсація тривоги), `Animatable` (домальовування графіка), `animateDpAsState` (масштаб графіка); дані з `StateFlow`; вибір рядів, кольорової схеми та масштабу |
| 22 | CSV і JSON | форма додавання вимірювання з перевіркою; власний парсер CSV (лапки, коми, помилкові рядки); JSON через `org.json`; збереження у `filesDir/data`; перегляд тексту файлу; експорт/імпорт через SAF (`CreateDocument`/`OpenDocument`); відбір за періодом і класом напруги, сортування, графік середнього добового навантаження |
| 23 | Фото та документи | `PickVisualMedia` (галерея), `TakePicture` + `FileProvider` (камера), `OpenDocument` (PDF/DOCX/TXT); файли копіюються у приватне сховище, індекс `index.json`; прив'язка до підстанції, перейменування, видалення, сортування за датою/типом/назвою; мініатюри з `inSampleSize`; перегляд фото та першої сторінки PDF (`PdfRenderer`) |
| 24 | PDF-звіт | `android.graphics.pdf.PdfDocument`: заголовок, показники, стовпчастий графік, таблиця з повтором шапки на новій сторінці, висновки, коментар оператора; багатосторінковий документ з нумерацією; збереження у `filesDir/reports`, відкриття та «Поділитися» через `FileProvider`, додавання звіту до документів об'єкта |
| 25 | Тестування | 62 unit-тести, 12 Compose UI-тестів, самоперевірка логіки на пристрої, покриття JaCoCo |
| 26 | Моніторинг ресурсів | батарея (`BroadcastReceiver` → `callbackFlow`), мережа (`NetworkCallback` → `callbackFlow`), RAM (`ActivityManager.MemoryInfo`), купа (`Runtime`), сховище (`StatFs`), CPU процесу (`Process.getElapsedCpuTime`); `combine` + `flowOn(Default)`; анімовані індикатори, адаптивна сітка плиток, тема системна/світла/темна зі збереженням |
| 27 | Реліз і презентація | `signingConfigs` через `keystore.properties`, R8 (`minify` + `shrinkResources`), версіювання (`versionCode 3`, `versionName 1.2.0`), екран зі зчитаними даними збірки (версія, підпис SHA-256, debug/release, розмір APK), кроки публікації, презентація проєкту (8 слайдів, `HorizontalPager`) |

Пакети: `logic/` — чиста бізнес-логіка (тестується без Android), `data/` — ViewModel, PDF, моніторинг,
`ui/` — Compose-екрани.

## Збірка і тести

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools

./gradlew test assembleDebug                      # unit-тести + debug APK
./gradlew connectedDebugAndroidTest               # UI-тести на емуляторі/пристрої
./gradlew createDebugUnitTestCoverageReport       # покриття JaCoCo
./gradlew assembleRelease bundleRelease           # підписані release APK та AAB
```

Результати запусків — у [docs/test-results.md](docs/test-results.md): 62 unit-тести пройдено, 12 UI-тестів пройдено
на емуляторі Android 15; покриття логіки (`logic`) — 90 % інструкцій.

## Підпис релізу

Release підписується локальним **тестовим** keystore, згенерованим `keytool` (RSA 2048, придатний 10 000 днів).
Файли `release-test.keystore` та `keystore.properties` лежать у теці проєкту, але виключені з git (`.gitignore`);
пароль у репозиторії відсутній. Шаблон — `keystore.properties.example`:

```bash
keytool -genkeypair -v -keystore release-test.keystore -alias substation \
        -keyalg RSA -keysize 2048 -validity 10000
# створіть keystore.properties за зразком keystore.properties.example
```

Перевірка підпису: `apksigner verify --print-certs release/app-release.apk` (build-tools 35.0.0) — підпис
APK Signature Scheme v2 коректний, `zipalign` пройдено. Розмір: debug APK 16,4 МБ, release APK 1,36 МБ
(R8 + видалення ресурсів), AAB 3,2 МБ. Готові артефакти: `release/app-release.apk`, `release/app-release.aab`.

Публікацію у Google Play **не виконано** (потрібен платний акаунт розробника); процес описано у звіті та у
розділі 27 застосунку.

## Скриншоти та приклад звіту

Скриншоти екранів — у теці `screenshots/`; приклад згенерованого PDF — `docs/sample_report.pdf`.
Звіт з практичної роботи: `Звіт_PW06.docx`.

## Обмеження

- Вимірювання підстанції — демонстраційні (генеруються детерміновано), реальної телеметрії немає.
- Глобальне завантаження CPU недоступне застосункам з Android 8, тому показано частку CPU, спожиту процесом застосунку.
- Покриття JaCoCo враховує лише unit-тести (UI-тести покриття не вимірювалися).
- Build flavors не налаштовувалися.
