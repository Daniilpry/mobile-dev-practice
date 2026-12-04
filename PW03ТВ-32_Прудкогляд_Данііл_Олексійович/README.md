# Практична робота № 3 — Repository, REST API, JSON, автентифікація, обробка помилок

Студент: Прудкогляд Данііл Олексійович, група ТВ-32, варіант 17 «Підстанція з автоматизованим управлінням».
Курс: «Розробка програмного забезпечення мобільних пристроїв». Теми практичних занять 9–12.

Один Android-застосунок (Kotlin, Jetpack Compose, Material 3) з нижньою навігацією на 4 вкладки:

| Вкладка | Заняття | Що реалізовано |
|---|---|---|
| ПЗ 9  | Repository та Data Source | інтерфейси `RemoteDataSource` / `LocalDataSource`, `SubstationRepository` (об'єднання сервера й локальних записів, кеш, CRUD, пошук, агрегація), `StateFlow` у ViewModel |
| ПЗ 10 | REST API + JSON | Retrofit + Gson, DTO ↔ доменні моделі з валідацією, фільтр за напругою, сортування, перегляд «сирого» JSON |
| ПЗ 11 | Автентифікація | вхід → mock JWT (HMAC-SHA256), SharedPreferences, `AuthInterceptor` (заголовок Authorization), захищена телеметрія, ролі OPERATOR/VIEWER, термін дії токена, вихід |
| ПЗ 12 | Обробка помилок | таймаут, 401, 500, відсутність мережі, битий JSON, нестабільний сервер; `ApiCaller` (централізована обробка, retry), Loading/Success/Error, Snackbar, діалог 401, журнал помилок, кеш офлайн |

Реального сервера немає: `MockServerInterceptor` (OkHttp Interceptor) повертає JSON зі сталими даними та
імітує HTTP-коди й збої (перемикач «режим збою» на вкладці ПЗ 12). Жодних реальних мережевих запитів.

Тестові облікові записи: `operator / operator123` (роль OPERATOR), `viewer / viewer123` (роль VIEWER).

## Структура (`app/src/main/java/ua/kpi/substation/pw03`)
- `domain/` — моделі, `AppError`, `UiState`, тексти помилок;
- `data/remote/` — Retrofit-інтерфейс, DTO, `RemoteDataSource`, `AuthInterceptor`, перевірка мережі;
- `data/local/` — `LocalDataSource` (у пам'яті), `TokenStorage` (SharedPreferences);
- `data/mock/` — мок-сервер (`MockServerInterceptor`, `MockServerState`, `JwtCodec`);
- `data/repo/` — `SubstationRepository`, `AuthRepository`, `TelemetryRepository`, `ApiCaller` (retry, журнал, мапінг помилок);
- `ui/` — ViewModel-и та екрани `Lesson9Screen` … `Lesson12Screen`.

## Збірка і тести
```
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
./gradlew test assembleDebug
```
27 unit-тестів: JWT, DTO-валідація, мапінг помилок, retry/backoff, репозиторій із fake DataSource,
автентифікація, повний стек Retrofit + Gson + мок-інтерсептор у всіх режимах збою.
Скриншоти — у теці `screenshots/`, звіт — `Звіт_PW03.docx`.
