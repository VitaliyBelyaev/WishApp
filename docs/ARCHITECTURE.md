# Архитектура WishApp («Хотелки»)

Полная карта проекта: модули, экраны, модель данных, навигация, DI, бэкапы,
аналитика, сборка и правила работы. Используй этот документ, когда нужен
глубокий контекст; краткая инструкция для агентов лежит в `AGENTS.md`.

---

## 1. Что это за проект

**WishApp / «Хотелки»** — мобильное приложение для ведения списка желаний:

- желания можно группировать тегами (метками);
- списком можно делиться текстом или PDF (Android);
- к желанию можно прикреплять ссылки, комментарий и изображения (изображения сейчас только Android);
- данные хранятся локально в SQLite;
- Android умеет делать бэкап в Google Drive, iOS — в iCloud;
- проект — **Kotlin Multiplatform**: общая бизнес-логика и БД в `shared`, UI отдельно на Android и iOS.

Публикации:

- Google Play: `ru.vitaliy.belyaev.wishapp`
- App Store: `id6450624836` (приложение сейчас отсутствует в App Store)
- Сайт: https://wishapp.info/

Текущие версии в репозитории:

- Android: `versionName = "2.0.0"`, `versionCode = 27`
- iOS: `MARKETING_VERSION = 1.1.0`, `CURRENT_PROJECT_VERSION = 7`

### 1.1 Статус платформ

- **Android** — активная разработка и поддержка.
- **iOS** — активная разработка и поддержка приостановлены; приложение сейчас
  отсутствует в App Store, дальнейшее развитие на паузе.
- При этом `shared` используется обеими платформами. Изменения в общем коде
  **не должны ломать компиляцию модуля под iOS-таргеты**.
- Новые iOS-only фичи не приоритет. Приложение в Xcode на каждое изменение не
  собираем, команда проверки ниже, в разделе про iOS.

---

## 2. Быстрая карта репозитория

```text
WishApp/
├── app/                  # Android-приложение (Compose, Hilt, Navigation3)
├── shared/               # Kotlin Multiplatform: БД, домен, репозитории
├── iosApp/               # iOS-приложение (SwiftUI, Combine)
├── docs/                 # Архитектура, бэклог, UX-заметки, скриншоты
├── gradle/
│   └── libs.versions.toml
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── README.md
```

Если нужно понять проект за 5 минут, прочитай:

1. `shared/src/commonMain/kotlin/ru/vitaliy/belyaev/wishapp/shared/data/WishAppSdk.kt` — точка входа в общую БД.
2. `shared/src/commonMain/kotlin/ru/vitaliy/belyaev/wishapp/shared/data/repository/DatabaseRepository.kt` — вся работа с БД.
3. `app/src/main/java/ru/vitaliy/belyaev/wishapp/ui/AppActivity.kt` — Android-точка входа и навигация.
4. `app/src/main/java/ru/vitaliy/belyaev/wishapp/navigation/old/Navigation.kt` — карта Android-экранов.
5. `iosApp/WishApp/WishApp.swift` — iOS-точка входа.
6. `iosApp/WishApp/View/Main/Components/MainContentView.swift` — карта iOS-экранов.

---

## 3. Технологический стек

### shared

- Kotlin `2.4.21`
- Kotlin Coroutines `1.11.0`
- kotlinx-datetime `0.8.0`
- SQLDelight `2.4.1`
- Koin `4.2.2` (используется на iOS и как общий DI-модуль)
- KMP-NativeCoroutines `1.0.6`
- UUID (`com.benasher44:uuid`)
- Napier (логирование)

### Android

- Android Gradle Plugin `9.4.0`
- JVM target `11`, `minSdk 24`, `targetSdk 37`, `compileSdk 37`
- Jetpack Compose + Material 3 (Material You, dynamic colors на Android 12+)
- Navigation 3 (`androidx.navigation3`) — актуальная навигация
- Hilt `2.60.1` + KSP
- DataStore Preferences
- Google Drive API (бэкап), Google Sign-In, Google Play Review
- Firebase Analytics / Crashlytics / Performance
- Amplitude
- Coil + Telephoto (изображения)
- Timber, LeakCanary (debug)
- Kotlin Serialization

### iOS

- SwiftUI, Combine
- iOS deployment target `16.0`, Swift 5
- SPM-зависимости (см. `iosApp/WishApp.xcodeproj/project.xcworkspace/xcshareddata/swiftpm/Package.resolved`):
  - KMP-NativeCoroutines
  - Amplitude iOS
  - DeviceKit
  - SwiftUIFlowLayout
  - SwiftUIIntrospect
  - SwiftUISnackbar
- Общий Kotlin-фреймворк `shared` собирается Gradle-скриптом из Xcode
- Firebase на iOS фактически отключён (код закомментирован), аналитика идёт в Amplitude

---

## 4. Общая архитектура

```text
┌────────────────────────────── Android ──────────────────────────────┐
│ Compose Screen → ViewModel (Hilt) → Repository interface (shared)    │
│                                      ↓                              │
│                        DatabaseRepository (shared)                   │
│                                      ↓                              │
│                              SQLDelight → SQLite                    │
│                                                                      │
│ Дополнительно: DataStore, Google Drive, Firebase, Amplitude          │
└──────────────────────────────────────────────────────────────────────┘

┌─────────────────────────────── iOS ─────────────────────────────────┐
│ SwiftUI View → ObservableObject ViewModel → KMP-NativeCoroutines     │
│                                      ↓                              │
│                     WishAppSdk (Koin) → DatabaseRepository           │
│                                      ↓                              │
│                              SQLDelight → SQLite                    │
│                                                                      │
│ Дополнительно: iCloud (backup), Amplitude                            │
└──────────────────────────────────────────────────────────────────────┘
```

Ключевая идея: **бизнес-логика и работа с БД живут в `shared`**. Android и iOS — это
тонкие UI-слои + платформенные возможности (бэкап, аналитика, шаринг, изображения).

---

## 5. Модули и их зоны ответственности

### 5.1 `shared` — общая логика

Корневой пакет: `ru.vitaliy.belyaev.wishapp.shared`

```text
shared/src/
├── commonMain/
│   ├── kotlin/.../shared/
│   │   ├── data/
│   │   │   ├── Config.kt                    # имя БД
│   │   │   ├── WishAppSdk.kt                # фасад доступа к БД + restore
│   │   │   ├── NapierProxyKt.kt             # debug-логирование
│   │   │   ├── coroutines/                  # expect DispatcherProvider
│   │   │   ├── database/                    # expect DatabaseDriverFactory
│   │   │   ├── mapper/                      # DTO → domain
│   │   │   └── repository/DatabaseRepository.kt
│   │   ├── domain/
│   │   │   ├── entity/                      # WishEntity, TagEntity, ImageEntity...
│   │   │   ├── repository/                  # интерфейсы репозиториев
│   │   │   ├── LinksAdapter.kt              # сериализация ссылок через "|"
│   │   │   ├── ShareWishListTextGenerator.kt  # текст прежнего вида и iOS
│   │   │   └── ShareText.kt                 # текст нового вида, чистка ссылок, ShareItem
│   │   ├── utils/                           # DateTimeExt, PrivacyPolicy, SampleDataGenerator
│   │   └── di/Koin.kt                       # initKoin + wishAppSdkModule
│   └── sqldelight/
│       ├── .../database/Wish.sq, Tag.sq, Image.sq, WishTagRelation.sq
│       ├── .../database/migrations/1.sqm, 2.sqm, 3.sqm
│       └── databases/1.db … 4.db            # snapshot-файлы для verifyMigrations
├── androidMain/                             # AndroidSqliteDriver, dispatcher, Koin platform module
├── iosMain/                                 # NativeSqliteDriver, dispatcher, Koin helper
└── commonTest/                              # LinksAdapterTest
```

Ответственность:

- схема БД и SQL-запросы;
- доменные сущности и мапперы;
- репозитории и реактивные Flow;
- общая генерация текста для «поделиться»;
- `WishAppSdk` — единая точка создания/доступа к БД;
- восстановление БД из бэкапа на уровне строк.

Чего здесь быть не должно:

- Android Context, Intent, Compose, Hilt;
- SwiftUI, Combine, UIKit;
- платформенные Google Drive / iCloud / Amplitude.

### 5.2 `app` — Android-приложение

Корневой пакет: `ru.vitaliy.belyaev.wishapp`

```text
app/src/main/java/ru/vitaliy/belyaev/wishapp/
├── WishApplication.kt          # @HiltAndroidApp, dynamic colors, Coil, Amplitude
├── ui/
│   ├── AppActivity.kt          # single activity, выбор вида, deep link ACTION_SEND
│   ├── AppActivityViewModel.kt # вид, тема, снэкбар, in-app review, удаление пустых желаний
│   ├── AppRoot.kt              # корни старого и нового вида: тема, навигация, снэкбар
│   ├── core/viewmodel/         # BaseViewModel, общий для старого и нового вида
│   ├── core/snackbar/          # AppSnackMessage и единственный снэкбар нового вида
│   ├── theme/                  # тема нового вида: токены, Onest/Unbounded, формы, «Как обои»
│   ├── components/             # компоненты нового вида; wish/ — общее для хотелки, wish/card — WishCard, wish/row — WishRow, dock/ — FloatingDock, header/ — плавающие шапки и PageHeader, reveal/ — смена темы кругом (спецификации в артефакте дизайн-системы)
│   ├── screens/                # экраны нового вида; wishlist/ — список: шапка, док, сетка, шторки, поиск; wish/ — хотелка; photos/ — просмотр фото
│   └── old/                    # прежний вид, удаляется после перехода на новый
│       ├── core/               # переиспользуемые Compose-компоненты
│       ├── screens/            # экраны (см. раздел 6)
│       ├── theme/              # цвета, типографика, WishAppTheme
│       └── model/              # UI-модели
├── navigation/                 # AppNavigation нового вида: список и пока экраны прежнего вида в старой теме
├── navigation/old/             # Navigation3 прежнего вида: Routes, NavigationState, Navigator, Navigation
├── di/                         # Hilt-модули
├── data/
│   ├── repository/datastore/   # DataStoreRepository
│   ├── repository/backup/      # Google Drive + Google Sign-In
│   └── repository/analytics/   # Firebase + Amplitude + Log composite
├── domain/
│   ├── repository/             # AnalyticsRepository, BackupRepository, BackupAuthRepository
│   ├── use_case/               # сценарии бэкапа/восстановления
│   ├── model/                  # Theme, BackupInfo, ShareData, ImageData, AppFeedback...
│   └── model/analytics/        # AnalyticsEvent + события
└── utils/                      # Intent, PDF, Snackbar, TrackScreenShow, Context...
```

### 5.3 `iosApp` — iOS-приложение (разработка на паузе)

Приложение сейчас отсутствует в App Store; новые iOS-only фичи не приоритет.
Модуль всё равно важен как потребитель `shared`: не ломай его сборку и базовую
работоспособность.

```text
iosApp/WishApp/
├── WishApp.swift               # @main, AppDelegate, Koin, Amplitude
├── AppViewModel.swift          # глобальные действия: complete/delete wish, snackbar
├── Navigation/
│   ├── NavigationModel.swift   # персистентный NavigationPath в AppStorage
│   └── MainNavSegment.swift    # WishList / WishDetailed / UpdateWishTags
├── View/
│   ├── Main/                   # корневой экран: All, Completed, теги
│   ├── WishList/               # список желаний
│   ├── WishDetailed/           # карточка желания
│   ├── UdpateWishTags/         # выбор/создание тегов (опечатка в имени папки)
│   ├── Settings/               # настройки
│   ├── Backup/                 # iCloud backup/restore
│   └── Common/                 # WebView, Snackbar, FullscreenLoading
├── Domain/
│   ├── Analytics/              # события и отправка в Amplitude
│   └── Entity/                 # ошибки, UserDefaultsKeys, расширения WishEntity
├── Utils/                      # Bundle, Date, FileManager, NavigationLink, URL...
└── Resources/                  # Assets, en.lproj, ru.lproj
```

Важно:

- iOS получает общий код через **Koin**: `WishAppSdkDiHelper().wishAppSdk`.
- `KoinKt.doInitKoin()` вызывается в `AppDelegate`.
- Swift-обёртки Flow/Future создаются KMP-NativeCoroutines: `createPublisher`, `createFuture`.

---

## 6. Экраны Android

Навигация описана в `app/src/main/java/ru/vitaliy/belyaev/wishapp/navigation/old/`.

| Экран | Файлы | ViewModel | Что делает |
|---|---|---|---|
| Wish List (главный) | `ui/old/screens/wish_list/WishListScreen.kt` + `components/` | `WishListViewModel` | Список желаний, фильтры All / Completed / By Tag, сортировка, редактирование, удаление, перемещение, шаринг, переход к бэкапу |
| Wish Detailed | `ui/old/screens/wishdetailed/WishDetailedScreen.kt` + `components/` | `WishDetailedViewModel` | Создание/редактирование желания: title, comment, links, images, tags, complete/delete |
| Wish Tags | `ui/old/screens/wishtags/WishTagsScreen.kt` + `components/` | `WishTagsViewModel` | Привязка/создание тегов для конкретного желания |
| Edit Tags | `ui/old/screens/edittags/EditTagsScreen.kt` + `components/` | `EditTagsViewModel` | Переименование и удаление тегов |
| Wish Images Viewer | `ui/old/screens/wish_images/WishImagesViewerScreen.kt`, `WishImagesViewerRoute.kt` | `WishImagesViewerViewModel` | Полноэкранный просмотр изображений с zoom и удалением |
| Settings | `ui/old/screens/settings/SettingsScreen.kt` + `components/` | `SettingsViewModel` | Тема, Backup, Rate app, Share app, About |
| Backup & Restore | `ui/old/screens/backup/BackupScreen.kt` + `components/` | `BackupViewModel` | Google Sign-In, проверка бэкапа, создание, восстановление, управление аккаунтом |
| About App | `ui/old/screens/aboutapp/AboutAppScreen.kt` | `AboutAppViewModel` | Версия, feedback по email, OSS-лицензии, privacy policy. Новый вид — `ui/screens/about` |
| Privacy Policy | `ui/old/screens/aboutapp/privacypolicy/PrivacyPolicyScreen.kt` | `PrivacyPolicyViewModel` | WebView с политикой конфиденциальности |

Особенности Wish List:

- фильтр `WishesFilter`: `All`, `Completed`, `ByTag`;
- сортировка `WishSortMode`: `Default`, `CreatedDateNewest`, `CreatedDateOldest`, `TitleAZ`, `TitleZA`;
  - `TitleAZ/TitleZA` сортируются только в Kotlin по `lowercase()`,
    потому что SQLite `COLLATE NOCASE` не учитывает регистр кириллицы;
- режим множественного выбора по long press + удаление выбранных;
- перемещение вверх/вниз доступно только в `Default`-сортировке;
- шаринг: текст (`ShareWishListTextGenerator`) или PDF (`ShareWishListPdfGenerator`);
- нижняя панель: tags sheet, sort sheet, share sheet, add wish;
- при пустом списке показывается заглушка + вход в Backup.

Особенности Wish Detailed:

- при создании нового желания запись сразу вставляется в БД (пустая), а при выходе
  удаляется, если осталась пустой (`AppActivityViewModel.onWishScreenExit`);
- title/comment сохраняются по мере ввода;
- ссылки хранятся в одном поле и сериализуются через `|` (`LinksAdapter`);
- изображения выбираются через `PickMultipleVisualMedia`, максимум 5, сжимаются до
  большей стороны 1280 px и JPEG quality 75;
- теги открываются отдельным экраном;
- выполненное желание показывается зачёркнутым.

---

## 7. Экраны iOS

> iOS сейчас на паузе и отсутствует в App Store. Таблица ниже — справочная:
> она нужна, чтобы при изменениях `shared` понимать, что может сломаться.

| Экран | Файлы | ViewModel | Что делает |
|---|---|---|---|
| Main | `View/Main/MainView.swift`, `Components/MainContentView.swift` | `MainViewModel` | Корневой список: All, Completed, теги с количеством; rename/delete тегов; settings; add wish |
| Wish List | `View/WishList/WishListView.swift`, `Components/WishListContentView.swift` | `WishListViewModel` | Список по режиму All / Completed / ByTag, шаринг текстом, редактирование, удаление, reorder |
| Wish Detailed | `View/WishDetailed/WishDetailedView.swift`, `Components/LinkView.swift` | `WishDetailedViewModel` | Title, comment, links, tags, complete/delete |
| Update Wish Tags | `View/UdpateWishTags/UpdateWishTagsView.swift` | `UpdateWishTagsViewModel` | Выбор/создание тегов для желания |
| Settings | `View/Settings/SettingsView.swift` | — (локальное состояние) | Support email, rate, privacy, backup, app info |
| Backup & Restore | `View/Backup/BackupAndRestoreView.swift` | `BackupAndRestoreViewModel` | Бэкап/восстановление через iCloud |
| Common | `View/Common/` | — | WebView, snackbar, fullscreen loader |

Особенности:

- iOS-навигация — `NavigationStack` + `NavigationPath`, путь сохраняется в `@AppStorage("navigationData")`
  и восстанавливается после перезапуска.
- `SettingsView` открывается как sheet, а не как отдельный элемент `mainPath`.
- В iOS **нет** выбора темы, сортировки списка и работы с изображениями.
- Теги в Main можно переименовывать/удалять прямо в списке.

---

## 8. Модель данных и база

### 8.1 Доменные сущности

`shared/src/commonMain/kotlin/.../domain/entity/`

- `WishEntity` — `id`, `title`, `link`, `links`, `comment`, `isCompleted`,
  `createdTimestamp`, `updatedTimestamp`, `position`, `tags`, `images`,
  `completedTimestamp`, `shownTagId`.
- `TagEntity` — `id`, `title`, `color: TagColor`.
- `ImageEntity` — `id`, `wishId`, `rawData: ByteArray`.
- `TagWithWishCount` — тег + количество текущих (невыполненных) желаний.
- `WishSortMode` — режим сортировки.

### 8.2 SQLDelight-схема

Файлы: `shared/src/commonMain/sqldelight/ru/vitaliy/belyaev/wishapp/shared/data/database/`

- `Wish.sq` — таблица `Wish`
- `Tag.sq` — таблица `Tag`
- `Image.sq` — таблица `Image`
- `WishTagRelation.sq` — связь many-to-many `Wish ↔ Tag`

Ключевые правила:

- `Wish.link` — **не список**, а строка, где несколько ссылок разделены `|`.
  В доменную модель они разворачиваются через `LinksAdapter.getLinksListFromString`.
  Никогда не склеивай ссылки вручную — используй `LinksAdapter`.
- `Wish.position`:
  - обычные желания имеют позицию `>= 0`;
  - выполненные — `-1`;
  - сортировка по умолчанию — `ORDER BY position DESC`;
  - при удалении/завершении позиции пересчитываются;
  - новые желания получают `position = count(valid positions)`.
- `createdTimestamp` / `updatedTimestamp` — epoch millis (`kotlin.time.Clock`).
- `Image.rawData` — BLOB с уже сжатым JPEG. В `WishEntity.images` лежат только `ImageRef`
  (`id`, `wishId`): байты читаются по `id` через `getImageRawData`, в списках их не держим.
- Имя БД: `Config.DATABASE_NAME = "ru_vitaliy_belyaev_wishapp.db"`.

Поля редизайна (схема 4) ставит `shared`, а не экран: старый вид пишет в ту же базу.

- `Tag.color` — имя тона (`TagColor`). Новый ярлык получает самый редкий цвет, дальше цвет
  от названия не зависит.
- Дубли ярлыков запрещены: названия сравниваются через `normalizeTagTitle` (`trim().lowercase()`
  в Kotlin, SQLite `lower()` не знает кириллицу). `insertTag` с занятым названием возвращает id
  существующего ярлыка, `updateTagTitle` возвращает `false` и ничего не меняет.
- `Image.position` — порядок фото в хотелке, главное первое. Новые фото встают в конец.
- `WishTagRelation.isShown` — ярлык, выбранный «Показывать на карточке». Без выбора показан
  первый добавленный (меньший `rowid` связи), его считает `TagMapper.shownTagId`.
- `Wish.completedTimestamp` — когда отмечено «Сбылось», «Снова хочу» обнуляет. У старых
  сбывшихся `NULL`: настоящей даты нет.

### 8.3 Миграции

- Миграции лежат в `shared/src/commonMain/sqldelight/.../database/migrations/*.sqm`.
- Snapshot-файлы: `shared/src/commonMain/sqldelight/databases/1.db` … `4.db`.
- В `shared/build.gradle.kts` включён `verifyMigrations = true`.
- Data-миграции на Kotlin перечислены в `DatabaseMigrator.afterVersionCallbacks`, их берут
  драйверы Android и iOS. `AfterVersion(N)` срабатывает после `N.sqm`, то есть после
  перехода с версии N на N+1:
  - `AfterVersion(1)` — `updateWishPositionsAfterMigrationFrom1To2`;
  - `AfterVersion(3)` — `mergeDuplicateTagsAfterMigrationFrom3To4`, слияние «Дом» и «дом».
- Индексы в `bindLong`/`bindString` в SQLDelight 2 начинаются с 0.
- Тесты миграций: `shared/src/commonTest/.../DatabaseMigrationTest.kt`, база в памяти,
  старая схема создаётся в тесте.

**Если меняешь схему:**

1. Добавь/измени `.sq`.
2. Добавь `.sqm` с `ALTER TABLE ...`.
3. Обнови snapshot (`databases/N.db`) через Gradle/SQLDelight.
4. Пробегись по мапперам (`WishMapper`, `TagMapper`, `ImageMapper`) и всем запросам.
5. Добавь тест в `DatabaseMigrationTest` и прогони `./gradlew :shared:allTests`.
6. Проверь миграцию на обеих платформах.

### 8.4 Слои данных

- Интерфейсы: `domain/repository/WishesRepository`, `TagsRepository`,
  `WishTagRelationRepository`, `ImagesRepository`.
- Реализация одна: `data/repository/DatabaseRepository` — реализует все четыре.
- Мапперы: `data/mapper/WishMapper`, `TagMapper`, `ImageMapper`.
- Все публичные методы помечены `@NativeCoroutines` — без этой аннотации Swift
  не получит удобные `createPublisher`/`createFuture`.

---

## 9. Навигация

### Android

Используется **Navigation 3**:

- `navigation/old/Routes.kt` — `@Serializable` `NavKey`-классы:
  `MainRoute`, `WishDetailedRoute`, `SettingsRoute`, `BackupAndRestoreRoute`,
  `AboutAppRoute`, `PrivacyPolicyRoute`, `EditTagRoute`, `WishTagsRoute`,
  `WishImagesViewerRoute`.
- `navigation/old/Navigation.kt` — `NavDisplay` + `entryProvider`, здесь собираются экраны.
- `navigation/old/NavigationState.kt` — back stack-и, сохранение состояния.
- `navigation/old/Navigator.kt` — `navigate()` / `goBack()`.

Правило: для нового экрана добавь `NavKey`, `entry<>` в `Navigation.kt` и
навигационный callback в нужный экран.

Глубокие ссылки:

- `AppActivity` ловит `Intent.ACTION_SEND` с `text/plain`, а также `ACTION_SEND` и
  `ACTION_SEND_MULTIPLE` с `image/*`;
- разбирает тему и текст через `SharedTextParser` (`shared`). Старый вид открывает
  `WishDetailedRoute.fromSharedDraft(...)`, новый — шторку новой хотелки поверх списка;
  если шторка уже открыта, присланное дополняет её (`NewWishDraft.withShared`);
- `AppActivity` в режиме `singleTask`: окно всегда одно, повторный шаринг приходит
  в `onNewIntent`. С `singleTop` шеринг из браузера открывал новое окно в задаче браузера.

### iOS

- `NavigationModel` хранит `mainPath`, `settingsPath`, `isSettingPresented`.
- `MainNavSegment`: `WishList`, `WishDetailed`, `UpdateWishTags`.
- `NavigationStack(path:)` + `.navigationDestination(for: MainNavSegment.self)`.
- Путь сериализуется в `AppStorage` и восстанавливается после запуска.

---

## 10. Состояние, ViewModel и потоки

### Android

- Базовый класс: `ui/core/viewmodel/BaseViewModel.kt`.
- Все корутины запускаются через `launchSafe`:
  - в debug исключение пробрасывается;
  - в release уходит в Crashlytics + Timber.
- Состояние — `StateFlow` / `SharedFlow`; UI собирает через `collectAsStateWithLifecycle`.
- `ViewModel` обычно подписывается на Flow репозитория в `init`.
- Экраны получают ViewModel через `hiltViewModel()`.
- `WishDetailedViewModel` выполняет записи строго по очереди, а `prepareForExit()`
  ждёт их завершения перед очисткой пустого желания. Удаление наблюдаемого желания
  не приводит к падению: `observeWishById` просто перестаёт отдавать значения.

### iOS

- ViewModel — `@MainActor final class ...: ObservableObject`.
- Flow из Kotlin превращается в Combine-publisher через `createPublisher`.
- suspend-функции — через `createFuture`.
- Тяжёлые операции уходят в `DispatchQueue.global()`, UI-обновления — на main.
- Подписки хранятся в `subscriptions: [AnyCancellable]`.

---

## 11. Dependency Injection

### Android — Hilt

Модули в `app/src/main/java/ru/vitaliy/belyaev/wishapp/di/`:

| Модуль | Что даёт |
|---|---|
| `WishAppSdkModule` | `WishAppSdk` (создаёт `DatabaseDriverFactory`) |
| `DatabaseRepositoryModule` | 4 интерфейса репозиториев из `wishAppSdk.getDatabaseRepository()` |
| `DataStoreModule` | `DataStore<Preferences>` |
| `BackupRepositoryProvideModule` | `BackupRepository`, `BackupAuthRepository` (Google Drive) |
| `AnalyticsModule` | `AnalyticsRepositoryComposite` (Firebase + Amplitude [+ Log в debug]) |
| `NetworkModule` | `OkHttpClient` с кэшем и логгером |
| `DispatcherProviderModule` | `DispatcherProvider` |
| `UseCaseProvideModule` | пустой/закомментированный; use cases создаются через `@Inject` |

Как добавить зависимость:

- если это общий репозиторий — добавь интерфейс в `shared/domain/repository`,
  реализацию в `DatabaseRepository`, провайдер в `DatabaseRepositoryModule`;
- если Android-only — создай класс с `@Inject constructor` или Hilt-модуль.

### iOS — Koin

- `shared/commonMain/di/Koin.kt` — `initKoin()` и `wishAppSdkModule`.
- `shared/iosMain/di/WishAppSdkDiHelper.kt` — `WishAppSdk by inject()`.
- Вызов: `KoinKt.doInitKoin()` в `AppDelegate`.

**Важно:** Android **не вызывает** `initKoin()`. На Android `WishAppSdk` создаётся
Hilt-модулем. Не пытайся «починить» это, не разобравшись: это осознанная схема.

---

## 12. Бэкап и восстановление

### Android — Google Drive

Файлы:

- `data/repository/backup/GoogleBackupAuthRepository.kt`
- `data/repository/backup/GoogleDriveBackupRepository.kt`
- `domain/use_case/CreateBackupUseCase.kt`
- `domain/use_case/RestoreBackupUseCase.kt`
- `domain/use_case/GetExistingBackupInfoUseCase.kt`
- `domain/use_case/NeedToShowRestoreUseCase.kt`
- `ui/old/screens/backup/BackupViewModel.kt`

Как работает:

- OAuth scope: `DriveScopes.DRIVE_APPDATA`.
- Файл бэкапа: `wishapp.backup`, MIME `application/octet-stream`.
- Хранится в приватной папке `appDataFolder` (не видна пользователю в Drive).
- В `appProperties` пишутся версия приложения и устройство.
- Создание: загружает файл БД (`context.getDatabasePath(WishAppSdk.databaseName)`).
- Проверка копии до замены (`shared`, `BackupFileCheck`): `user_version` из заголовка
  SQLite-файла сравнивается с `WishAppDb.Schema.version`. Копия из более новой версии
  отклоняется, текущая база не трогается, на экране бэкапа снэкбар «Обновите приложение»
  с кнопкой в Google Play. Файл без заголовка SQLite тоже отклоняется. Версии до 2.1
  редизайна (1.9.0 и раньше) такой проверки не имеют.
- Восстановление (`RestoreBackupUseCase`, с 20 ноября 2026): копия скачивается во временный
  файл `<база>.restore` рядом с базой, проверяется (заголовок и версия схемы, потом
  `SqliteBackupFileVerifier`: открытие только на чтение и `PRAGMA quick_check`) и встаёт на место
  базы одним `rename()` в той же папке. До переименования старая база цела: обрыв скачивания,
  нехватка места, битая копия только удаляют временный файл. После переименования удаляются
  `-journal`, `-wal`, `-shm` прежней базы, затем приложение перезапускается через 3 секунды.
  Открытое соединение до перезапуска пишет в прежний, уже отвязанный файл. Тест —
  `RestoreBackupUseCaseTest`.
- Причина ошибки копии (`BackupFailureReason`): нет сети, в Drive нет места, нет доступа
  (не вошли или доступ отозван), другое. Ищется по цепочке `cause`, от неё зависит текст
  ошибки на экране нового вида.
- Флаги в DataStore:
  - `KEY_IS_BACKUP_WAS_CREATED`
  - `KEY_IS_RESTORE_FROM_BACKUP_WAS_SUCCEED`
  - используются в `NeedToShowRestoreUseCase`, чтобы решить, показывать ли «Restore»
    или «Force update app data».
- `android:allowBackup="false"` — системный Android-бэкап отключён, используется
  только ручной Drive-бэкап.
- DataStore (тема, счётчики) в бэкап **не входит** — переносится только БД.

### iOS — iCloud

Файлы:

- `View/Backup/DBICloudFilesManager.swift`
- `View/Backup/DBLocalFilesManager.swift`
- `View/Backup/BackupAndRestoreViewModel.swift`
- `WishApp/entitlements`: `iCloud.com.vitaliy.belyaev.WishApp`, `CloudDocuments`

Как работает:

- Копируются три файла SQLite: `backup.db`, `backup.db-wal`, `backup.db-shm`
  в iCloud-контейнер.
- Рядом пишется `backup_meta_info.json` (timestamp + имя устройства).
- Восстановление: копирует файлы из iCloud во временную папку, затем
  `WishAppSdk.copyContentFromBackupDatabase(...)` очищает текущие таблицы и
  переносит строки из backup-БД.
- `DBLocalFilesManager` — локальный (не iCloud) вариант, сейчас не основной.

Не путай: **Android — Google Drive, iOS — iCloud**. Общего кода бэкапа нет.

---

## 13. Аналитика

### Android

- Интерфейс: `domain/repository/AnalyticsRepository.kt`
- Событие: `domain/model/analytics/AnalyticsEvent.kt` (`name`, `params`)
- Реализации: Firebase, Amplitude, Log (debug)
- Композит: `AnalyticsRepositoryComposite` рассылает событие во все реализации.
- Показ экрана: `utils/TrackScreenShowExt.kt` + `viewModel.trackScreenShow()`.

Чтобы добавить событие:

1. Создай `object`/`data class` в `domain/model/analytics/...` с уникальным `name`
   и `params`.
2. Вызови `analyticsRepository.trackEvent(MyEvent(...))` из ViewModel.
3. Для screen show используй существующий паттерн `trackScreenShow`.

Новый вид шлёт события по документу «Аналитика Хотелок» (Claude Docs). Их имена строками,
событие одно — `NewLookEvent(name, params)` из `action_events/NewLookEvents.kt`, там же
`Error Shown`, `imagesSelectedEvent` и `tagCreatedEvent`. Список шлёт через `WishListTracker`:
он добавляет каждому событию `tab`, `layout` и `list_size` и держит то, что живёт дольше
события (визит на раздел, глубина прокрутки, длительность поиска и шторки ярлыков). События,
о которых знает только экран (меню, шторки, прокрутка), приходят в ViewModel как `ListUiEvent`.
Значения параметров пиши явными строками (`when` или `storedValue`), а не из имён классов:
R8 в релизе их переименует. `FirebaseEventNamesTest` проверяет, что все имена, вместе с собранными на экранах,
годятся для Firebase и не склеиваются. Свойства пользователя собирает
`UpdateAnalyticsUserPropertiesUseCase`: `ui_look` — настоящий вид (им же помечены падения
в Crashlytics), `user_kind`, `color_mode`, `list_layout`, `device_type` (`phone`, `tablet`,
`foldable` из `DeviceType`: шарнир — складной, иначе `sw600dp` — планшет) и счётчики. События
перехода (`Look Changed` с `source` settings, tour, compare_sheet; `Look Tour - …`, `Compare Sheet - Opened`,
`Compare Sheet - Closed` с `via` keep или dismiss, `Settings Screen - Show Tips Clicked`) шлёт
`AppActivityViewModel`, `InApp Review Requested` — с `trigger` и `positive_actions`.

### iOS

- `Domain/Analytics/Analytics.swift` — `WishAppAnalytics.logEvent(...)`.
- События — классы в `Domain/Analytics/*.swift`.
- Отправка только в Amplitude; Firebase-код закомментирован.

Имена событий на платформах могут отличаться (например, Android `Wish List Screen - Show`,
iOS `Wish List Screen - Show` с другим набором параметров). При добавлении нового
события по возможности синхронизируй имя и параметры.

---

## 14. Локализация, темы, ресурсы

### Android

- Языки: `values` (английский), `values-ru`, `values-uk`, `values-de`, `values-es`,
  `values-fr`, `values-pt`.
- Строки: `app/src/main/res/values*/strings.xml`.
- Названия приложения: `app_name.xml`.
- Тема прежнего вида: `ui/old/theme/WishAppTheme.kt`.
  - `Theme.SYSTEM / DARK / LIGHT`;
  - на Android 12+ используются dynamic colors (Material You);
  - выбранная тема хранится в DataStore.
- Тема нового вида: `ui/theme/AppTheme.kt`, цвета из токенов дизайн-системы, «Хурма» на всех версиях.
  - Настройка «Как обои» (`KEY_WALLPAPER_COLORS`, Android 12+): схема из обоев, тона `paper-*`
    и «Сбылось» подстраиваются под `primary` обоев одним поворотом, посчитанным по светлой теме.
  - Шрифты Onest и Unbounded лежат статическими файлами в `res/font`. Их лицензии OFL
    дописываются в экран лицензий задачей в `app/build.gradle.kts`, тексты в `app/licenses/`.
  - Значки Material Symbols Rounded: `res/drawable/ic_ms_*`, залитые варианты `*_filled`.
- Вид по умолчанию новый, классический — если человек сам его выбрал (`resolveUiLook` в
  `domain/model/UiLook.kt`, выбор в DataStore `KEY_UI_LOOK`). Флагов и Remote Config нет: убрать
  классический вид — отдельный релиз. Выбор есть в настройках обоих видов. В старых настройках это
  пункт «Вид приложения · Классический» с меткой «Новое» и окно сравнения с ползунком «Было / Стало»
  (`ui/screens/look`, код нового вида, вызванный из `ui/old`).
- Тур нового вида (часть 2.12) — `WishListTour.kt`: затемнение с вырезом вокруг кнопки и карточка
  с подсказкой, касания до списка не доходят. Цели (меню, поиск, плюс, «Ярлыки», первая карточка)
  пишут свои границы в `TourTargets` через `Modifier.tourTarget`. Какой тур, решает
  `AppActivityViewModel.lookTour`: обновившимся (`user_kind = updated`) про изменения, последним
  шагом «Вернуть прежний / Оставить новый»; новой установке — без отсылок к прошлому, он же из
  «Показать подсказки» в настройках. `user_kind` пишется в DataStore один раз, на первом запуске:
  `updated`, если приложение ставили поверх старой версии (`PackageInfo.lastUpdateTime >
  firstInstallTime`), иначе `new_install` (`domain/model/LookTour.kt`). После удаления и новой
  установки времена совпадают, человек считается новой установкой. Пройденный
  или закрытый тур (`KEY_LOOK_TOUR_DONE`) сам больше не открывается. В debug-сборке в новых настройках есть «Тур перехода заново (debug)»:
  сбрасывает этот флаг, и тур идёт сам, как при первом открытии, без очистки данных. UI-тесты закрывают его в
  `WishListUiTest` (`closeLookTour`), тест самого тура — `LookTourTest`.
- Запрос оценки (Google Play in-app review) общий для обоих видов: `PositiveActionRecorder` считает
  положительные действия в прежних ключах DataStore и помнит последнее (`trigger` события).
  +1 дают создание хотелки, «Сбылось» с экрана хотелки, массовое «Сбылось» (одно на действие),
  новый ярлык и шеринг текстом или PDF. Каждое 5-е действие просит оценку (`isReviewRequestDue`:
  запрос не теряется, если счётчик ушёл дальше кратного). Запрос ждёт, пока закроются шторки
  (`WishSheet`), панель новой хотелки, меню «Поделиться», тур и снэкбар с «Вернуть»: они держат
  его через `BlockReviewWhile` (`ui/core/review`), и ещё 800 мс после.
- Настройки нового вида — `ui/screens/settings` (`SettingsRoute` в `AppNavigation`), часть 2.7:
  «Вид приложения» плитками одной высоты со снимками 108 × 150 dp (`res/drawable-nodpi/look_preview_*`
  английские для всех языков, `drawable-ru-nodpi` русские; светлые и `_dark` по теме приложения), тема тремя сегментами (`KEY_THEME`, общая с прежним видом), цвет «Хурма»
  или «Как обои» (`KEY_WALLPAPER_COLORS`, блок только на Android 12+), «Данные» и
  «О приложении». Снимки снимает `screenshots/LookPreviewSnapshots` (демо-хотелки по-русски
  и по-английски, Android 13+) дважды, со светлой и тёмной темой эмулятора. Перед этим demo mode
  статус-бара: `clock -e hhmm 1200`, `battery -e level 100 -e plugged false`, `network -e wifi show
  -e level 4 -e fully true -e mobile hide -e airplane hide -e nosim hide -e satellite hide`,
  `notifications -e visible false` (без `fully true` и `mobile hide` видно два значка Wi-Fi с «!»).
  Затем `cwebp -q 85 -crop 0 0 1080 1500 -resize 756 1050` (Pixel 7; размер под окно сравнения 216 × 300 dp, плитки берут те же файлы). Под «Резервной копией» — дата последней
  копии: что проверено в этом запуске (`CurrentBackupInfoHolder.knownInfo`), иначе запомненная
  (`KEY_LAST_BACKUP_AT`); без аккаунта даты нет. Если копию в этом запуске не проверяли,
  настройки тихо спрашивают Drive сами (`SettingsViewModel`). Шапка плавающая, как на главной: «назад» в круглой капсуле, подложка
  проявляется с прокруткой; заголовок обычного размера (`Typography.pageTitle`, 22 sp) при
  прокрутке гаснет и возвращается у верха экрана. Это общая шапка вложенных экранов
  `components/header/PageHeader`, рядом `FloatingHeader.kt` с общими для всех шапок частями
  (затемнение у статус-бара, капсула, высоты). У экрана свой фон для предиктивного «назад».
  Смена темы и цвета расходится кругом от нажатой кнопки (`components/reveal/ThemeReveal`):
  корень нового вида (`NewLookRoot`) рисуется через слой, перед сменой экран снимается в
  картинку, тема меняется сразу, а снимок старой поверх открывается растущим кругом. Если вид
  не меняется (например, «Авто» вместо «Тёмной» при тёмной системе), анимации нет. Значки
  статус-бара переключаются, когда круг доходит до верха (`AppTheme(holdSystemBars)`). «Классический»
  меняет вид всего приложения через `AppActivityViewModel.onUiLookChosen`.
- «О приложении», политика и лицензии нового вида — `ui/screens/about`, часть 2.10. «О приложении»
  (`AboutAppRoute`): значок из слоёв адаптивного значка (фон и знак, видна середина 72 из 108 dp),
  название, версия, карточка «Открытый код» на `paper-mint`, «Написать разработчикам», «Лицензии»
  и «Политика». Политика (`PrivacyPolicyRoute`) — страница сайта в WebView под `PageHeader`; ошибка
  главной страницы (нет сети, ответ от 400) показывает «Политика не открылась» с «Повторить», и до
  «Повторить» WebView-страницу ошибки не показываем. Лицензии (`LicensesRoute`, `LicenseRoute(name)`) —
  свой список вместо `OssLicensesMenuActivity`: `OpenSourceLicenses` читает `third_party_license_metadata`
  и `third_party_licenses` от `oss-licenses-plugin` (смещения в байтах), повторы по названию убирает,
  кэширует на процесс; ссылки в тексте открываются в браузере. Лицензии шрифтов туда дописывает сборка.
  Прежний вид по-прежнему открывает `OssLicensesMenuActivity`. После 2.10 у навигации нового вида
  экранов прежнего вида не осталось.
- Резервная копия нового вида — `ui/screens/backup` (`BackupAndRestoreRoute`), часть 2.9, вход из
  настроек и из пустого списка. Сверху карточка статуса (не вошли, проверяем, не удалось проверить,
  копии нет, есть копия и здесь её не восстанавливали, всё в сохранности, сохраняем), ниже
  «Другие действия» и «Аккаунт»; «Возвращаем данные» на весь экран, «назад» на нём не работает.
  Окна подтверждения только для замены данных и новой копии поверх невосстановленной. «i» в шапке
  (`PageHeader(action)`) открывает шторку «Как работает копия». Ошибки — снэкбаром с «Повторить»,
  текст по причине; копия из более новой версии — снэкбар с «Обновить», висит до закрытия. Логика
  та же, что у прежнего `ui/old/screens/backup`: use case'ы общие. Карточка и блок под ней меняются
  через `AnimatedContent` (растворение и плавная высота), «Проверяем копию» держится не меньше
  0,5 с. Ответ о копии (и «копии нет») держит `CurrentBackupInfoHolder` до конца процесса: экран
  открывается без запроса в Drive, заново — «Обновить»; при выходе, отвязке и отозванном доступе
  `clear()`. Аккаунт — шапка блока с аватаром (фото Google через Coil, иначе первая буква), имя
  и почта, не строка-действие; сервис в шапке не называем, Google Drive упомянут в карточках
  статуса и в «Отвязать аккаунт». Профиль (фото) просим только при входе вручную: тихий вход с новой областью не
  прошёл бы у вошедших раньше.
- Управление ярлыками нового вида — `ui/screens/tags` (`TagsManageRoute`), часть 2.8, вход из
  настроек и из шторки ярлыков. Поиск «Найти или создать» с «Создать «…»», если точного совпадения
  нет (кружок строки — цвет, который даст `insertTag`). Название меняется на месте и сохраняется
  по галочке, «Готово», «назад», правке поиска или переходу к другому ярлыку; занятое название
  `shared` не пропускает, экран показывает «Такой ярлык уже есть». Кружок открывает цвета
  `paper-*`. Удаление без окна: `TagDeleteQueue` (синглтон, как `WishWriteQueue`) прячет ярлык,
  пока висит снэкбар «Вернуть», и удаляет из базы, когда снэкбар ушёл сам, даже если экран уже
  закрыт. Шторка ярлыков списка тоже не показывает спрятанные (`observeVisibleTags`). Прежний
  экран `EditTagsScreen` из нового вида больше не открывается.
- «Сбылось!» на весь экран (`ui/components/celebration/CameTrueCelebration.kt`). Праздник живёт в
  `AppNavigation` поверх `NavDisplay`, поэтому экран хотелки уходит на список под ним, ничего не
  дожидаясь, а касаний он не держит: «Вернуть» в снэкбаре нажимается сразу. С экрана хотелки:
  затемнение `#140C08` 0,8, кружок `tertiary` вырастает с поворотом и становится каплей, «Сбылось!»
  (строка `celebration_came_true`) и подпись хотелки (`WishScreenResult.label`), конфетти из
  кружка тремя волнами (60, 40 и 30 штук через 0,55 с), капля вздрагивает на каждой; затемнение
  гаснет к 2,7 с, последние конфетти к 3,4 с (по просьбе автора праздник одной хотелки длиннее
  макета вдвое). Из режима выбора только одна волна конфетти из центра, около 1,4 с, один раз на всех.
  Тактильный отклик `Confirm` всегда, при отключённых в системе анимациях
  (`ANIMATOR_DURATION_SCALE` 0) праздника нет. Цвета конфетти постоянные, из макета.
- Холодный старт: заставка «Загаданное сбылось» (Android 12+: значок рисуется
  `AnimatedVectorDrawable` `splash_icon_animated`: значок виден с первого кадра и растёт из значка
  на рабочем столе, за 500 мс верхняя точка увеличивается и в ней рисуется галочка «Сбылось»;
  ниже — неподвижный `splash_icon_static`). Стартовое окно одно на оба вида (`values/splash.xml`), его видят все, в том
  числе в прежнем виде. Значок приложения «Среднее» (выбран 24 ноября 2026 вместо «Спелой»): фон
  `drawable/ic_launcher_background` (градиент `#DB7031` → `#942C10`), фон заставки `#B84E21` — середина
  этого градиента, знак `ic_launcher_foreground`; значки для Android 7 в `mipmap-*` и
  `ic_launcher-playstore.png` отрисованы из тех же слоёв. Выход в `AppActivity.playSplashExit`: значок
  ждёт только конца галочки (не дольше 500 мс от появления заставки), без паузы увеличивается в 1,2
  раза и гаснет вместе с фоном за 200 мс. Других задержек нет. Debug-сборка холодно стартует
  2–3 с, сборка `autotest` (R8) около 0,4 с, скорость запуска меряй на ней. Хотелок заставка не
  ждёт: на Android 12+ они грузятся, пока рисуется значок, ниже 12 неподвижная заставка ждёт их не
  дольше 300 мс (`ReportDrawnWhen` в списке и `fullyDrawnReporter`). Не успели — список показывает
  заготовки карточек (`WishListSkeleton`).
- Для изображений экрана просмотра принудительно включается тёмная тема
  (`NavigationState.currentRoute is WishImagesViewerRoute` → `Theme.DARK`). Это прежний вид.
- Просмотр фото нового вида — `ui/screens/photos` (`PhotoViewerRoute` в `AppNavigation`),
  чёрный в любой теме. Показывается слоем: метаданные `OverlaySceneStrategy.overlay()` дают
  `OverlayScene`, хотелка под ним остаётся отрисованной, как под диалогом. Поэтому при свайпе
  фон гаснет и сквозь него видна хотелка. Навигация убирает слой сразу, вход и выход
  просмотр анимирует сам (`ViewerTransition`) и только потом снимает запись. Фото вырастает
  из своего места на хотелке и сжимается обратно, как в Telegram: `PhotoHeroLink` из
  `AppNavigation` передаёт просмотру место фото хотелки, а хотелке — открытое фото. Хотелка
  листается за просмотром. Тень и кнопки над фото она прячет сразу, как фото начало расти, и
  проявляет после сжатия. Само фото прячет, только когда просмотр открылся целиком: во время
  входа под растущим фото темнеет оно, а не мелькает фон шапки. Блок кнопок с запасом снизу
  под тень: полупрозрачный слой рисуется в буфер своего размера и обрезал бы её. Переход рисует `ViewerHeroLayer` картинкой из кэша хотелки
  (`heroCacheKey`), от обрезки по фото хотелки до фото целиком. Если места нет, просмотр
  проявляется и гаснет, а свайп уносит фото за край. «Назад» — `BackHandler` без
  предиктивной анимации, как в Telegram и Google Фото: жест ничего не двигает, на отпускание
  фото сжимается в хотелку. Зум — telephoto. Свайп свой (`draggable` по вертикали в `ViewerPage`):
  фото едет только вверх или вниз, не уменьшается, фон гаснет. За 15% высоты или при броске
  быстрее 1000 dp/с просмотр закрывается, фото сжимается в хотелку, иначе пружинит назад. Пока фото
  увеличено, свайп выключен. Сдвиг пишется прямо из жеста, а отпускание идёт своей корутиной:
  иначе опоздавший кадр жеста отменял анимацию и фото застывало. Если фото некуда сжиматься,
  оно улетает со скоростью пальца, но не быстрее 240 и не дольше 380 мс. Нажатие прячет кнопки и статус-бар
  (`WindowInsetsControllerCompat`), навигация остаётся, как в Telegram: «домой» и «назад»
  с края работают с первого жеста. Листают по центру, края — системный «назад». Сверху плавное затемнение
  от самого края экрана, вместе со статус-баром, как в Google Фото.
  «Сделать главным» — `ImagesRepository.setMainImage` в `shared`, главное фото первое
  по `Image.position`. Удаление с «Вернуть» прячет фото в `WishWriteQueue.hiddenImages`, пока
  виден снэкбар, и удаляет из базы, когда снэкбар ушёл: удаление переживает сам просмотр.
  Любой снэкбар с «Вернуть» по умолчанию висит 6 секунд (`AppSnackbarHost`), своё время —
  `AppSnackMessage.durationMillis`.
- Шеринг нового вида (часть 2.6). Текст — `ShareText` в `shared`: заголовок отделяет «Сбылось»
  («Вот мой список хотелок:», «Вот что у меня сбылось:», одна хотелка — «Вот что я хочу:»).
  Ярлык не называется ни в заголовке, ни у пунктов: какие ярлыки у человека, получателю знать
  незачем. Часть списка берёт заголовок своего раздела. Ссылки при отправке без
  `utm_*`, `gclid`, `fbclid`, `yclid` (`ShareLinkCleaner`), в хотелке остаются как есть. Хотелка
  без названия получает первую строку комментария, домен ссылки или «Фото» (`ShareItem`).
  Формат текста переключает `ShareText.COMPACT`: компактный (пункты через пустую строку, комментарий
  и ссылки сразу под названием, ссылки без `https://` и `www.`, в конце «Сделано в Хотелках») или
  прежний, с чертами между пунктами. Прежний вид и iOS по-прежнему на `ShareWishListTextGenerator`. PDF — `utils/WishListPdf`: листы
  A4, всегда светлые, рисуются прямо на холсте по пункту. Все фото целиком, без обрезки: главное
  слева от текста, остальные рядами под ним; каждое декодируется уменьшенным перед отрисовкой
  и сразу освобождается. Пункты пронумерованы. Домен ссылки и полная ссылка мелко под ним, подчёркнутая;
  обе нажимаются: `PdfDocument` ссылок не умеет, поэтому `utils/PdfLinks` дописывает их в конец готового
  файла (пометки `/Link` на листах, новая таблица `xref` со ссылкой `/Prev`); не разобрал файл —
  PDF уходит без нажимаемых ссылок. Внизу листа строка «Сделано в Хотелках», без значка.
  «Картинкой» — `utils/WishListCover`: квадрат 1080 × 1080 (превью в WhatsApp квадратное, в Telegram
  близко к нему), всегда светлая, первые четыре хотелки сеткой два на два, фото целиком
  на подложке, внизу «и ещё N». Весь
  текст списка уходит подписью к картинке одним `ACTION_SEND` (`createShareImageWithTextIntent`);
  файл в `files/share_image`, прежний удаляется. Одна хотелка с фото из её «⋮» уходит так же:
  квадрат с её названием и фото (одно на всё место, два рядом, три и больше — главное слева,
  два справа, «+N» на последнем), текст подписью (`WishListSharer.wishIntent`). Без фото
  или если картинка не собралась — только текст. Пока PDF или картинка собираются, меню ждёт
  (`WishListViewModel.preparingShare`). Окно «Поделиться» собирает
  `WishListSharer` с контекстом приложения, а запускает экран по событию `WishListEvent.Share`.
  Прежний вид по-прежнему на `ShareWishListPdfGenerator`.

### iOS

- Локализации: только `en.lproj` и `ru.lproj`
  (`Localizable.strings`, `Localizable.stringsdict`, `InfoPlist.strings`).
- Тема — системная, отдельной настройки нет.
- Цвета/иконки — `Resources/Assets.xcassets`.

При добавлении строки добавляй её во все существующие локали или как минимум
в `values/strings.xml` (Android) и `en.lproj` + `ru.lproj` (iOS).

---

## 15. Сборка, запуск, проверки

### Требования

- JDK 17 для запуска Gradle (JVM target проекта — 11).
- Android Studio с поддержкой AGP 9.4 / compileSdk 37.
- Xcode с iOS 16+ SDK.
- `local.properties` с `sdk.dir` (не коммитится).
- `apikey.properties` в корне с `AMPLITUDE_API_KEY` (не коммитится).
- `app/google-services.json` и `iosApp/WishApp/GoogleService-Info.plist` для Firebase.
- `iosApp/WishApp/AppKeys.plist` с `AMPLITUDE_API_KEY` для iOS.

### Android

```bash
./gradlew :app:assembleDebug          # debug APK
./gradlew :app:assembleRelease        # release (подписан тестовым keystore!)
./gradlew :app:testDebugUnitTest      # unit-тесты app
./gradlew :app:lintDebug              # Android lint
./gradlew :shared:allTests            # тесты shared (KMP)
```

Полезно:

```bash
./gradlew :shared:tasks --all | grep -i test   # точные имена test-задач
```

### iOS

Активная разработка iOS на паузе, приложение отсутствует в App Store. После
изменений в `shared` проверяем только компиляцию и линковку модуля из Gradle, без
Xcode-проекта и симулятора. Swift-код `iosApp` эта проверка не покрывает:

```bash
./gradlew :shared:compileKotlinIosArm64 :shared:linkDebugFrameworkIosSimulatorArm64
```

Приложение собираем только по отдельной просьбе:

```bash
open iosApp/WishApp.xcodeproj
```

- Зависимости — через SPM, `Pods/` в репозиторий не входит (игнорируется).
- Перед сборкой Xcode сам запускает Run Script:
  `./gradlew :shared:embedAndSignAppleFrameworkForXcode`.
- Если фреймворк не собирается, проверь, что Gradle-задача проходит отдельно:

```bash
./gradlew :shared:embedAndSignAppleFrameworkForXcode
```

### CI

В репозитории **нет** CI-конфигурации (`.github` отсутствует). Все проверки нужно
запускать вручную. Не утверждай, что «CI пройдёт» — его нет.

---

## 16. Правила для изменений

1. **Сначала читай, потом меняй.** Особенно `DatabaseRepository`, `.sq`, `WishEntity`.
2. **Бизнес-логику — в `shared`.** Не дублируй SQL/правила в Android и iOS.
3. **Помни про iOS, даже если он на паузе.** Если меняешь публичный API `shared`,
   проверь, что вызовы в `iosApp` не сломаны, а для Swift-доступа обязательна
   `@NativeCoroutines`. Новые iOS-only фичи не приоритет.
4. **Меняешь схему БД — делай миграцию.** Без `.sqm` и обновлённого snapshot
   `verifyMigrations` упадёт.
5. **Не редактируй сгенерированное:** `build/`, `shared/build/`, `Pods/`.
6. **Не коммить секреты:** `local.properties`, `apikey.properties`, ключи keystore.
7. **Транзакции для нескольких записей.** Примеры — `DatabaseRepository`.
8. **Ссылки только через `LinksAdapter`.**
9. **Не используй старую навигацию.** Только Navigation3 и `NavKey`.
10. **Не ломай iOS при изменениях `shared`.** Полную проверку iOS делай, когда
    это не требует много времени; как минимум убедись, что общий код и
    iOS-фреймворк компилируются.
11. **Не добавляй лишние комментарии** без необходимости; существующий код местами
    содержит русские комментарии — это нормально.
12. **Соблюдай стиль:** `kotlin.code.style=official`, пакеты
    `ru.vitaliy.belyaev.wishapp.*`.

---

## 17. Частые задачи

### Добавить Android-экран

1. Создай пакет в `ui/old/screens/<name>/`.
2. Добавь `<Name>Screen.kt` и `<Name>ViewModel.kt` (наследник `BaseViewModel`).
3. Добавь `@Serializable data object/class <Name>Route : NavKey` в `navigation/old/Routes.kt`.
4. Зарегистрируй `entry<<Name>Route>` в `navigation/old/Navigation.kt`.
5. Добавь строки в `res/values*/strings.xml`.
6. Если нужен экран-показ — добавь analytics-событие и `trackScreenShow`.

### Добавить запрос/поле в БД

1. Измени `.sq` в `shared/src/commonMain/sqldelight/...`.
2. Добавь `.sqm` миграцию (если меняется схема).
3. Обнови snapshot-файл в `databases/`.
4. Обнови `DatabaseRepository`, мапперы и доменную модель.
5. Проверь `WishMapper`, `TagMapper`, `ImageMapper`.
6. Прогони `./gradlew :shared:allTests` и сборку `app`.

### Добавить метод в репозиторий

1. Добавь в интерфейс `domain/repository/*Repository.kt`.
2. Реализуй в `data/repository/DatabaseRepository.kt`.
3. Поставь `@NativeCoroutines` на публичный метод.
4. Проверь, что Android-вызовы и iOS-вызовы компилируются.

### Добавить iOS-экран

1. Создай `View/<Name>/<Name>View.swift` и `...ViewModel.swift`.
2. Если экран участвует в основной навигации — добавь кейс в `MainNavSegment`.
3. Добавь `.navigationDestination` в `MainContentView.swift` или нужный родитель.
4. Если нужен доступ к БД — используй `WishAppSdkDiHelper().wishAppSdk`.
5. Добавь строки в `en.lproj` и `ru.lproj`.

### Добавить analytics-событие

- Android: класс события в `domain/model/analytics/`, вызов из ViewModel.
- iOS: класс события в `Domain/Analytics/`, вызов `WishAppAnalytics.logEvent`.
- Проверь, что `name` и `params` не ломают существующие дашборды.

### Добавить строку

- Android: `app/src/main/res/values/strings.xml` + все существующие `values-*`.
- iOS: `Resources/en.lproj/Localizable.strings` + `ru.lproj`.
- Для строк с форматированием используй `strings.xml` и `stringResource(id, ...)`.

---

## 18. Известные особенности и техдолг

- **iOS на паузе:** активная разработка и поддержка остановлены, приложение
  отсутствует в App Store. Изменения в `shared` всё равно не должны ломать
  iOS-сборку и оставлять приложение нерабочим.
- **Разный функционал платформ:**
  - изображения (добавление/просмотр/удаление) — только Android;
  - сортировка списка — только Android;
  - выбор темы — только Android;
  - бэкап — Google Drive на Android, iCloud на iOS.
- **Мёртвый/легаси-код:**
  - старый `iosApp/WishApp/ui/MainScreen/` (не входит в Xcode-таргет);
  - закомментированные участки в `UseCaseProvideModule`, Firebase на iOS.
- **Две DI-системы:** Hilt на Android, Koin в `shared`/iOS. Android не вызывает Koin.
- **`Pods/` не в git** — iOS-зависимости через SPM.
- **Тестов мало:** `shared` — `LinksAdapterTest`, `DatabaseMigrationTest`,
  `DatabaseRepositoryRulesTest`, `app` — `BytesSizeFormatterTest`,
  `WishDetailedViewModelTest`, `DatabaseRepositoryDeleteTest`, `SmokeTest` и `NewLookSmokeTest` (успешный
  сценарий в классическом и новом виде, идут и на `autotest`), `WishListScreenTest`,
  `NewWishSheetTest` и `WishScreenTest` (UI-тесты экрана списка, шторки новой хотелки и экрана
  хотелки в новом виде, общая основа `WishListUiTest`: вкладки, шторки, меню, поиск, прокрутка,
  «назад», создание хотелки, «Сбылось» и удаление с «Вернуть»;
  только debug, снимки экрана в `app/build/wishlist-test-screenshots`). Не полагайся на тесты как на полное покрытие.
- **Release-подпись:** в `app/build.gradle.kts` для release используется тестовый
  keystore (`test_keystore`, пароль `notasecret`). Это не production-подпись.
- **Секреты:** `apikey.properties`, `local.properties` и keystore не коммить.
  `AppKeys.plist`, `google-services.json` и `GoogleService-Info.plist` уже лежат в
  репозитории — не добавляй туда новые секреты и не свети значения в логах.
- **iOS review flow** срабатывает каждые 7 положительных действий
  (`NeedToRequestReviewUseCase`), Android — сложнее: учитывает счётчик показов
  (`AppActivityViewModel`).
- **Android in-app review** запускается через Google Play Review API.
- **Android in-app update** (с 1.9.1): `ui/InAppUpdateController.kt`, гибкий режим Google Play.
  Проверка на каждом `onStart`, то есть и при развороте из фона. Предложение, если новая версия
  известна устройству не меньше суток, следующее не раньше чем через 5 дней
  (`KEY_UPDATE_PROMPT_SHOWN_AT` в DataStore). После согласия — снэкбар «скачивается в фоне».
  Скачанное обновление — снэкбар «Обновление загружено · Перезапустить»
  (`AppActivityViewModel.isUpdateReadyToInstall`). В прежнем виде он на главном экране и закрывается
  крестиком. В новом — на любом экране, это `sticky` в `CollectAppSnackMessages`
  (`AppRoot.rememberUpdateReadySnack`), закрывается смахиванием. В обоих видах держится, пока его не
  закроют или не перезапустят, обычные сообщения его только прячут. Закрытый в этом запуске больше не
  появляется. UI-тест `WishListScreenTest.updateSnackbarStaysUntilSwipedAway`.
  Снэкбар с «Вернуть» переживает пересоздание активити (поворот, смена темы системы или языка):
  если показ прервался, а активити `isChangingConfigurations`, `CollectAppSnackMessages` не
  подтверждает действие, а кладёт сообщение в `AppActivityViewModel.snackCarryOver`, и новый хост
  показывает его первым, с полным сроком. Колбэки сообщений ведут во ViewModel, поэтому работают
  и после пересоздания. UI-тест `WishListScreenTest.undoSnackbarSurvivesActivityRecreation`.
  Работает только у установки из Google Play.
  Жёсткого режима нет, Remote Config в приложении нет.
- **`WishDetailedViewModel`** создаёт пустое желание сразу; не забывай про очистку
  пустых записей при выходе.
- **Snackbar на главном экране** приходит из `AppActivityViewModel.showSnackOnMainFlow`.
- **PDF-файлы шаринга** лежат в `filesDir/wishlist_pdf` и очищаются при старте
  Activity без сохранённого состояния.
- **Coil:** disk cache отключён, memory cache включён. `ImageRefFetcher` читает картинки из базы.
  При ошибке показывается `ic_broken_image`, причина уходит в Crashlytics (`ImageLoadErrorReporter`).

---

## 19. Шпаргалка «где что искать»

| Что нужно | Куда смотреть |
|---|---|
| Точка входа Android | `app/src/main/java/ru/vitaliy/belyaev/wishapp/ui/AppActivity.kt` |
| Application Android | `app/src/main/java/ru/vitaliy/belyaev/wishapp/WishApplication.kt` |
| Точка входа iOS | `iosApp/WishApp/WishApp.swift` |
| Навигация Android | `app/.../navigation/old/Navigation.kt`, `Routes.kt`, `Navigator.kt`; новый вид `navigation/AppNavigation.kt` |
| Навигация iOS | `iosApp/WishApp/Navigation/NavigationModel.swift` |
| Главный экран Android | `app/.../ui/old/screens/wish_list/WishListScreen.kt` |
| Главный экран iOS | `iosApp/WishApp/View/Main/Components/MainContentView.swift` |
| Карточка желания Android | `app/.../ui/old/screens/wishdetailed/WishDetailedScreen.kt` |
| Карточка желания iOS | `iosApp/WishApp/View/WishDetailed/WishDetailedView.swift` |
| Схема БД | `shared/src/commonMain/sqldelight/.../*.sq` |
| Миграции | `shared/src/commonMain/sqldelight/.../migrations/*.sqm` |
| Работа с БД | `shared/.../data/repository/DatabaseRepository.kt` |
| Сущности | `shared/.../domain/entity/` |
| Интерфейсы репозиториев | `shared/.../domain/repository/` |
| Инициализация shared | `shared/.../data/WishAppSdk.kt` |
| DI Android | `app/.../di/` |
| DI iOS/shared | `shared/.../di/Koin.kt`, `shared/src/iosMain/.../di/` |
| Бэкап Android | `app/.../data/repository/backup/`, `app/.../domain/use_case/` |
| Бэкап iOS | `iosApp/WishApp/View/Backup/` |
| Аналитика Android | `app/.../domain/model/analytics/`, `app/.../data/repository/analytics/` |
| Аналитика iOS | `iosApp/WishApp/Domain/Analytics/` |
| Тема Android | `app/.../ui/old/theme/WishAppTheme.kt`, новый вид `app/.../ui/theme/AppTheme.kt` |
| Строки Android | `app/src/main/res/values*/strings.xml` |
| Строки iOS | `iosApp/WishApp/Resources/{en,ru}.lproj/Localizable.strings` |
| Версии зависимостей | `gradle/libs.versions.toml` |
| Настройки сборки | `app/build.gradle.kts`, `shared/build.gradle.kts`, `settings.gradle.kts` |

---

## 20. Мини-чеклист перед завершением задачи

- [ ] Изменения не дублируют логику между Android и iOS.
- [ ] Публичные методы `shared` помечены `@NativeCoroutines`, если нужны в Swift.
- [ ] При изменении схемы БД есть миграция и обновлён snapshot.
- [ ] Строки добавлены во все нужные локали.
- [ ] События аналитики добавлены, если появилось новое действие/экран.
- [ ] Сборка Android проходит: `./gradlew :app:assembleDebug`.
- [ ] Тесты проходят: `./gradlew :app:testDebugUnitTest` и `./gradlew :shared:allTests`.
- [ ] Если менялся `shared` или `iosApp` — по возможности проверено, что
  iOS-сборка не сломана (полная проверка iOS не обязательна, но рабочее
  состояние нужно сохранять).
- [ ] Не закоммичены секреты, keystore, `local.properties`, `apikey.properties`.

---

При изменении архитектуры, схемы БД, навигации или набора экранов — обнови этот
файл и при необходимости краткую инструкцию в `AGENTS.md`.
