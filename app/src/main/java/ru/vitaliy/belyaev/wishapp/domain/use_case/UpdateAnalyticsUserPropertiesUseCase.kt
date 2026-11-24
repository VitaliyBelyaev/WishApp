package ru.vitaliy.belyaev.wishapp.domain.use_case

import java.util.Locale
import javax.inject.Inject
import ru.vitaliy.belyaev.wishapp.data.device.DeviceTypeReader
import ru.vitaliy.belyaev.wishapp.domain.model.ListLayout
import ru.vitaliy.belyaev.wishapp.domain.model.Theme
import ru.vitaliy.belyaev.wishapp.domain.model.UiLook
import ru.vitaliy.belyaev.wishapp.domain.model.storedValue
import ru.vitaliy.belyaev.wishapp.domain.repository.AnalyticsRepository
import ru.vitaliy.belyaev.wishapp.shared.domain.repository.TagsRepository
import ru.vitaliy.belyaev.wishapp.shared.domain.repository.WishesRepository

/** Настройки, которые уходят свойствами пользователя. */
data class AnalyticsSettings(
    val theme: Theme,
    val isBackupCreated: Boolean,
    val uiLook: UiLook,
    val useWallpaperColors: Boolean,
    val listLayout: ListLayout,
    /** `new_install` или `updated`, `null` пока не решили: тогда свойство не отправляем. */
    val userKind: String? = null,
)

/**
 * Снимок свойств пользователя для аналитики. Отправляется при запуске и при смене любой из
 * [AnalyticsSettings]: так свойства есть у каждой сессии, а БД не читается на каждое изменение.
 */
class UpdateAnalyticsUserPropertiesUseCase @Inject constructor(
    private val wishesRepository: WishesRepository,
    private val tagsRepository: TagsRepository,
    private val analyticsRepository: AnalyticsRepository,
    private val deviceTypeReader: DeviceTypeReader,
) {

    suspend operator fun invoke(settings: AnalyticsSettings) {
        val currentWishes = wishesRepository.getAllWishes(isCompleted = false)
        val completedWishes = wishesRepository.getAllWishes(isCompleted = true)
        val hasImages = currentWishes.any { it.images.isNotEmpty() } ||
            completedWishes.any { it.images.isNotEmpty() }

        analyticsRepository.setUserProperties(
            buildMap {
                settings.userKind?.let { put("user_kind", it) }
                // Вид интерфейса: им делятся все графики редизайна и падения в Crashlytics
                put("ui_look", settings.uiLook.storedValue)
                put("color_mode", if (settings.useWallpaperColors) "wall" else "brand")
                put("list_layout", settings.listLayout.storedValue)
                put("wishes_count", currentWishes.size)
                put("completed_wishes_count", completedWishes.size)
                put("tags_count", tagsRepository.getAllTags().size)
                put("has_images", hasImages)
                put("app_theme", settings.theme.name.lowercase(Locale.ROOT))
                put("backup_created", settings.isBackupCreated)
                // Телефон, планшет или складной: решаем по ней про раскладку для больших экранов
                put("device_type", deviceTypeReader.read().analyticsValue)
            },
        )
    }
}
