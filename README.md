# Wishapp / Хотелки

https://wishapp.info/<br/>

<a href='https://play.google.com/store/apps/details?id=ru.vitaliy.belyaev.wishapp'><img alt='Get it on Google Play' src='https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png' width='225'/></a>
<a href='https://apps.apple.com/app/id6450624836'><img alt='Download on the App Store' src='https://github-production-user-asset-6210df.s3.amazonaws.com/21678329/261083041-baac00dd-7f84-49dd-a358-17ea4dc089ad.png' width='205'/></a>

Multiplatform app for a wish list: photos, links, labels and comments to every wish.<br/>
Share the whole list or one label as text, a picture or a PDF, search by title and
comment, and set your own order by dragging wishes.

Written with Kotlin Multiplatform for Android and iOS platforms.<br/>

Wishes and labels stored in SQLite database through SQLDelight, that placed in shared module and used by both Android and iOS apps.<br/>

For access Flows from shared module in iOS app was used `KMP-NativeCoroutines` library with Swift Combine.<br/>

## Kotlin Multiplatform stack and libs:
- [SQLDelight](https://github.com/cashapp/sqldelight)
- [KMP-NativeCoroutines](https://github.com/rickclephas/KMP-NativeCoroutines)
- [kotlinx-datetime](https://github.com/Kotlin/kotlinx-datetime)
- [benasher44/uuid](https://github.com/benasher44/uuid)
- [Koin](https://github.com/InsertKoinIO/koin)
- [Napier](https://github.com/AAkira/Napier)


## Android app

<p align="center">
<img src="docs/screenshots/emulator_pixel_7_api36/new-en-light/01_wish_list.png" width="180" alt="Wish list"/>
<img src="docs/screenshots/emulator_pixel_7_api36/new-en-light/12_wish.png" width="180" alt="Wish screen"/>
<img src="docs/screenshots/emulator_pixel_7_api36/new-en-light/10_share_menu.png" width="180" alt="Sharing"/>
<img src="docs/screenshots/emulator_pixel_7_api36/new-en-light/06_wish_list_by_tag.png" width="180" alt="Filter by label"/>
</p>

Fully written with Jetpack Compose with Material You(Material 3) theming and dynamic colors support for Android 12 and higher.

### Tech stack:
- Jetpack Compose
- Material You
- MVVM (Android ViewModel)
- Navigation 3 for Compose
- Hilt
- Kotlin Coroutines
- Google Drive API for backup and restore user data
- Google Play in-app updates and reviews

## iOS app

<p align="center">
<img width="180" alt="ios_1" src="https://github.com/VitaliyBelyaev/WishApp/assets/21678329/e7c0ab9f-ae06-4838-b1a8-6f570041a19b">
<img width="180" alt="ios_2" src="https://github.com/VitaliyBelyaev/WishApp/assets/21678329/5aad8585-b8a3-4aaf-bada-21ebf2b00ecc">
<img width="180" alt="ios_3" src="https://github.com/VitaliyBelyaev/WishApp/assets/21678329/9d1b7425-1324-4921-8143-7267678a8d98">
<img width="180" alt="ios_4" src="https://github.com/VitaliyBelyaev/WishApp/assets/21678329/b91616c9-8fc9-4bd6-b40f-68e64f743c4c">
</p>

Written with SwiftUI with using new version of NavigationStack with NavPath values and persisting NavPath after app relaunch.

### Tech stack:
- SwiftUI
- Combine
- MVVM


