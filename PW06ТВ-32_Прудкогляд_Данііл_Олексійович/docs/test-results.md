# Результати тестування (PW6)

Запуски виконано командами `./gradlew test connectedDebugAndroidTest assembleRelease bundleRelease`
(емулятор Pixel API 35, Android 15, arm64).

## Unit-тести (JUnit 4, kotlinx-coroutines-test, org.json) — `./gradlew test`

| Набір | Тестів | Результат |
|---|---|---|
| CsvCodecTest | 12 | пройдено |
| JsonCodecTest | 7 | пройдено |
| MeasurementLogicTest | 17 | пройдено |
| ReportLogicTest | 9 | пройдено |
| ResourceLogicTest | 6 | пройдено |
| AttachmentLogicTest | 6 | пройдено |
| AnimationViewModelTest | 5 | пройдено |
| **Разом** | **62** | **0 помилок, 0 пропущено** (debug і release) |

## Instrumented / Compose UI-тести — `./gradlew connectedDebugAndroidTest`

| Набір | Тестів | Результат |
|---|---|---|
| MenuAndNavigationTest | 3 | пройдено |
| LessonScreensTest | 9 | пройдено |
| **Разом** | **12** | **0 помилок** (емулятор pixel_api35, Android 15) |

## Покриття коду (JaCoCo, лише unit-тести) — `./gradlew createDebugUnitTestCoverageReport`

Звіт: `app/build/reports/coverage/test/debug/index.html`.

| Пакет | Інструкції | Гілки |
|---|---|---|
| logic (чиста бізнес-логіка) | 90 % | 79 % |
| data (Android-залежний код: ViewModel, PDF, моніторинг) | 7 % | 3 % |
| ui (Compose-екрани) | 0 % (перевіряються UI-тестами) | 0 % |
| Разом | 13 % | 10 % |
