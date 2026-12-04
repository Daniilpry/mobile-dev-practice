# Практична робота № 4 (ПЗ 13–16) — «Підстанція з автоматизованим управлінням» (варіант 17)

Тема: Flow та Coroutines, LazyColumn та використання мап, фільтрація, сортування та пошук даних, робота з GPS та мапами.

Застосунок (Kotlin, Jetpack Compose, Material 3) з нижньою навігацією на 4 вкладки:

| Вкладка | Заняття | Зміст |
|---|---|---|
| ПЗ 13 | Flow та Coroutines | Потік телеметрії підстанції: напруга («гарячий» SharedFlow), струм і температура («холодні» Flow), `combine`, `map`/`filter`, `catch`, `retryWhen` (автоповтор після збою датчика), `StateFlow` у ViewModel, `collectAsStateWithLifecycle`, скасування збору (кнопка «Зупинити») |
| ПЗ 14 | LazyColumn та мапи | Список карток підстанцій (`LazyColumn`, `key`), режим групування `Map<напруга, список>`, екран деталей, схематична мапа на Canvas з двосторонньою синхронізацією зі списком |
| ПЗ 15 | Фільтрація, сортування, пошук | Пошук за назвою/типом/описом, фільтри за станом, напругою та потужністю, сортування за назвою/навантаженням/напругою/потужністю (за зростанням і спаданням), реактивний `combine` у ViewModel |
| ПЗ 16 | GPS та мапи | Runtime-запит дозволу `ACCESS_FINE/COARSE_LOCATION`, `LocationManager` → `callbackFlow`, відстань через `Location.distanceBetween`, найближча підстанція, позиція користувача на мапі, geo:-посилання у зовнішні мапи |

Google Maps SDK **не використовується** (потрібен API-ключ): мапа намальована на Canvas (сітка, лінії електропередачі, кольорові маркери за станом, позиція користувача).

## Структура коду (`app/src/main/java/ua/kpi/substation/pw04`)
- `data/Substation.kt` — модель та імітаційні дані (10 підстанцій навколо Києва);
- `logic/` — чиста логіка без Android: `Telemetry.kt` (потоки), `SubstationFilter.kt` (пошук/фільтри/сортування/групування), `GeoMath.kt` (гаверсинус, найближча ПС, проєкція мапи, влучання по маркеру);
- `ui/` — екрани `Lesson13Screen…Lesson16Screen`, `SubstationMap` (Canvas-мапа), `LocationTracker`, ViewModel-и, тема;
- `MainActivity.kt` — точка входу з нижньою навігацією.

## Збірка та тести
```
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
./gradlew test assembleDebug
```
Unit-тести (32): `SubstationFilterTest` (фільтрація/сортування/пошук/групування), `GeoMathTest` (відстань, найближча ПС, проєкція, hit-test), `TelemetryTest` (холодний потік, `catch`, автоповтор, `combine`, скасування; віртуальний час `kotlinx-coroutines-test`).

## Перевірка на емуляторі
Позицію задають командою `adb emu geo fix 30.5234 50.4501` (Київ), дозвіл — через системний діалог застосунку або `adb shell pm grant ua.kpi.substation.pw04 android.permission.ACCESS_FINE_LOCATION`. Скриншоти — у теці `screenshots/`. Звіт — `Звіт_PW04.docx`.
