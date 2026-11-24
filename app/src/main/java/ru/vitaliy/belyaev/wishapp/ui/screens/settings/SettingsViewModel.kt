package ru.vitaliy.belyaev.wishapp.ui.screens.settings

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import ru.vitaliy.belyaev.wishapp.data.repository.datastore.DataStoreRepository
import ru.vitaliy.belyaev.wishapp.domain.CurrentBackupInfoHolder
import ru.vitaliy.belyaev.wishapp.domain.model.BackupInfo
import ru.vitaliy.belyaev.wishapp.domain.model.Theme
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.SettingsScreenShowEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.NewLookEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.SettingDataBackupClickedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.SettingRateAppClickedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.SettingShareAppClickedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.SettingsSelectAppThemeClickedEvent
import ru.vitaliy.belyaev.wishapp.domain.repository.AnalyticsRepository
import ru.vitaliy.belyaev.wishapp.domain.repository.BackupAuthRepository
import ru.vitaliy.belyaev.wishapp.domain.use_case.GetExistingBackupInfoUseCase
import ru.vitaliy.belyaev.wishapp.ui.core.viewmodel.BaseViewModel
import ru.vitaliy.belyaev.wishapp.utils.coroutines.DispatcherProvider
import timber.log.Timber

/** Тема и цвет на экране настроек. */
data class SettingsState(val theme: Theme, val useWallpaperColors: Boolean)

/**
 * Настройки нового вида. Тема общая с прежним видом (`KEY_THEME`), «Как обои» есть только в новом.
 * Выбор вида живёт в `AppActivityViewModel`: от него зависит всё дерево экранов.
 */
@HiltViewModel
class SettingsViewModel @Inject internal constructor(
    private val dataStoreRepository: DataStoreRepository,
    private val analyticsRepository: AnalyticsRepository,
    private val backupInfoHolder: CurrentBackupInfoHolder,
    private val backupAuthRepository: BackupAuthRepository,
    private val getExistingBackupInfo: GetExistingBackupInfoUseCase,
    private val dispatchers: DispatcherProvider,
) : BaseViewModel() {

    /** `null`, пока не прочитано из DataStore: экран не мигает выбором по умолчанию. */
    val state: StateFlow<SettingsState?> = combine(
        dataStoreRepository.selectedThemeFlow,
        dataStoreRepository.useWallpaperColorsFlow,
        ::SettingsState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /**
     * Дата последней копии под «Резервной копией». Что проверили в этом запуске, то и показываем;
     * не проверяли — дату, запомненную в прошлый раз. Без подключённого аккаунта даты нет.
     */
    val lastBackupDate: StateFlow<LocalDateTime?> = combine(
        backupInfoHolder.knownInfo,
        dataStoreRepository.lastBackupAtMillisFlow,
    ) { known, storedMillis ->
        lastBackupDate(backupAuthRepository.isSignedIn(), known, storedMillis, ZoneId.systemDefault())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    init {
        // Проверенное в этом запуске (здесь или на экране копии) запоминаем для следующих запусков
        launchSafe {
            backupInfoHolder.knownInfo.filterNotNull().collect { info ->
                dataStoreRepository.updateLastBackupAtMillis(info.modifiedAtMillis(ZoneId.systemDefault()))
            }
        }
        launchSafe {
            if (!backupAuthRepository.isSignedIn()) {
                dataStoreRepository.updateLastBackupAtMillis(null)
            } else if (!backupInfoHolder.isKnown) {
                refreshBackupInfo()
            }
        }
    }

    /** Тихая проверка копии в Drive: без сети или при ошибке остаётся запомненная дата. */
    private suspend fun refreshBackupInfo() {
        try {
            withContext(dispatchers.io()) { getExistingBackupInfo(forceRemote = false) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Quiet backup check from settings failed")
        }
    }

    fun trackScreenShow() {
        analyticsRepository.trackEvent(SettingsScreenShowEvent)
    }

    fun onThemeSelected(theme: Theme) {
        if (state.value?.theme == theme) return
        analyticsRepository.trackEvent(SettingsSelectAppThemeClickedEvent(theme.name))
        launchSafe { dataStoreRepository.updateSelectedTheme(theme) }
    }

    fun onWallpaperColorsSelected(useWallpaperColors: Boolean) {
        if (state.value?.useWallpaperColors == useWallpaperColors) return
        analyticsRepository.trackEvent(
            NewLookEvent(
                name = "Settings Screen - Select Color Clicked",
                params = mapOf("color" to if (useWallpaperColors) "wall" else "brand"),
            ),
        )
        launchSafe { dataStoreRepository.updateUseWallpaperColors(useWallpaperColors) }
    }

    fun onBackupClicked() {
        analyticsRepository.trackEvent(SettingDataBackupClickedEvent)
    }

    fun onRateClicked() {
        analyticsRepository.trackEvent(SettingRateAppClickedEvent)
    }

    fun onShareAppClicked() {
        analyticsRepository.trackEvent(SettingShareAppClickedEvent)
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/**
 * Какую дату копии показать в настройках: проверенное в этом запуске важнее запомненного, без
 * подключённого аккаунта даты нет.
 *
 * @param known ответ проверки в этом запуске, `null` — не проверяли.
 * @param storedMillis дата, запомненная в прошлый раз.
 */
internal fun lastBackupDate(
    isSignedIn: Boolean,
    known: BackupInfo?,
    storedMillis: Long?,
    zone: ZoneId,
): LocalDateTime? =
    when {
        !isSignedIn -> null
        known is BackupInfo.Value -> known.modifiedDateTime
        known is BackupInfo.None -> null
        else -> storedMillis?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }
    }

/** Что запомнить о копии для следующих запусков: время копии или `null`, если её нет. */
internal fun BackupInfo.modifiedAtMillis(zone: ZoneId): Long? =
    (this as? BackupInfo.Value)?.modifiedDateTime?.atZone(zone)?.toInstant()?.toEpochMilli()
