package ru.vitaliy.belyaev.wishapp.ui.core.snackbar

/**
 * Сообщение, которое было на экране, когда активити пересоздалась: поворот, смена темы системы,
 * языка. Держит его ViewModel активити, новый хост показывает его первым. Так «Вернуть» не
 * пропадает вместе со старой активити, а действие не подтверждается раньше времени.
 */
class SnackCarryOver {
    private var message: AppSnackMessage? = null

    fun put(message: AppSnackMessage) {
        this.message = message
    }

    fun take(): AppSnackMessage? = message.also { message = null }
}
