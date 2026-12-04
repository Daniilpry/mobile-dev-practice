# PW02 — Меню, форми, MVVM, локальне сховище даних

Варіант 17: «Підстанція з автоматизованим управлінням». Практичні заняття 5–8 в одному застосунку
(Kotlin, Jetpack Compose, Material 3, Navigation Compose, ViewModel + StateFlow, Room).

- ПЗ 5 — головне меню та навігація: `NavHost` зі стартовим екраном-меню, аргументи маршрутів
  (`info/{station}`, `form?station=`, `monitor/{station}`, `detail/{id}`), екран з поточним back stack
  (`ui/nav/AppNavigation.kt`, `ui/nav/Routes.kt`, `ui/screens/MenuScreen.kt`, `InfoScreen.kt`)
- ПЗ 6 — форма вимірювання (напруга, струм, температура, коментар) з валідацією, підказками,
  попередженнями та станом збереження (`logic/MeasurementValidator.kt`, `ui/screens/FormScreen.kt`)
- ПЗ 7 — MVVM: «реактивний» екран моніторингу телеметрії, стани Loading / Error / Success
  (`viewmodel/MonitoringViewModel.kt`, `ui/screens/MonitorScreen.kt`); також `FormViewModel`
- ПЗ 8 — Room: таблиці `stations` і `measurements` (зв'язок один-до-багатьох), DAO з `Flow`, транзакції,
  агрегація GROUP BY, репозиторій, фільтрація/сортування, додавання/читання/видалення
  (`data/*`, `viewmodel/MeasurementsViewModel.kt`, `ui/screens/StorageScreen.kt`, `DetailScreen.kt`)

Для реактивності використано StateFlow (LiveData не застосовується).

Збірка: `./gradlew assembleDebug` (JDK 17, Android SDK 35). Тести: `./gradlew test`
(валідація, аналіз телеметрії, фільтрація/сортування, ViewModel-и з фейковим репозиторієм — 34 тести).
Скриншоти — у теці `screenshots/`, звіт — `Звіт_PW02.docx`.
