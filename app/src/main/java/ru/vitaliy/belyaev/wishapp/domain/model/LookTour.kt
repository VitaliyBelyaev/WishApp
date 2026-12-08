package ru.vitaliy.belyaev.wishapp.domain.model

/**
 * Знал ли человек прежний вид: [UPDATED], если приложение ставили поверх старой версии, иначе
 * [NEW_INSTALL]. Решается один раз, при первом запуске. Им выбирается тур, и он уходит свойством
 * пользователя `user_kind`.
 */
enum class UserKind(val value: String) {
    NEW_INSTALL("new_install"),
    UPDATED("updated"),
    ;

    companion object {
        fun fromValue(value: String?): UserKind? = entries.firstOrNull { it.value == value }

        /** `installedOverOldVersion` — время обновления пакета позже времени установки. */
        fun fromInstall(installedOverOldVersion: Boolean): UserKind =
            if (installedOverOldVersion) UPDATED else NEW_INSTALL
    }
}

/**
 * Тур нового вида. Обновившимся — что изменилось, последним шагом «Вернуть прежний / Оставить
 * новый». Новой установке и «Показать подсказки» — без отсылок к прошлому.
 */
enum class LookTour(val value: String) {
    NEW_INSTALL("new_install"),
    UPDATE("update"),
}

/** Тур, который новый вид показывает сам при первом открытии. */
fun autoLookTour(userKind: UserKind): LookTour = when (userKind) {
    UserKind.NEW_INSTALL -> LookTour.NEW_INSTALL
    UserKind.UPDATED -> LookTour.UPDATE
}

/** Откуда начался тур: сам при первом открытии нового вида или из настроек. */
enum class LookTourTrigger(val value: String) {
    AUTO("auto"),
    SETTINGS("settings"),
}

data class LookTourRequest(val tour: LookTour, val trigger: LookTourTrigger)

/** Чем закончился тур: `answer` события `Look Tour - Finished`. */
enum class LookTourAnswer(val value: String) {
    /** «Оставить новый» на шаге про возврат. */
    KEEP("keep"),

    /** «Вернуть прежний». */
    RETURN("return"),

    /** Тур без шага про возврат дошли до конца или закрыли «назад». */
    NONE("none"),
}

/** Откуда открыли вид: `source` события `Look Changed`. */
enum class LookChangeSource(val value: String) {
    SETTINGS("settings"),
    TOUR("tour"),
    COMPARE_SHEET("compare_sheet"),
}
