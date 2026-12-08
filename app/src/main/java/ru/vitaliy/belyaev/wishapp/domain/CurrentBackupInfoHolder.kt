package ru.vitaliy.belyaev.wishapp.domain

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.vitaliy.belyaev.wishapp.domain.model.BackupInfo

/**
 * Что известно о копии, пока жив процесс. Экран копии показывает это сразу, без запроса в Drive:
 * проверить заново можно кнопкой «Обновить».
 */
@Singleton
internal class CurrentBackupInfoHolder @Inject constructor() {

    private val _knownInfo: MutableStateFlow<BackupInfo?> = MutableStateFlow(null)

    /** Ответ последней проверки, в том числе «копии нет»; `null` — в этом запуске не проверяли. */
    val knownInfo: StateFlow<BackupInfo?> = _knownInfo.asStateFlow()

    val backupInfo: BackupInfo
        get() = _knownInfo.value ?: BackupInfo.None()

    /** Копию в этом запуске уже проверяли: [backupInfo] — ответ, в том числе «копии нет». */
    val isKnown: Boolean
        get() = _knownInfo.value != null

    fun updateBackupInfo(backupInfo: BackupInfo) {
        _knownInfo.value = backupInfo
    }

    /** Вышли из аккаунта или доступ отозван: о копии снова ничего не известно. */
    fun clear() {
        _knownInfo.value = null
    }
}
