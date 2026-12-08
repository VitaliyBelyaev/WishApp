package ru.vitaliy.belyaev.wishapp.ui.screens.newwish

/** Откуда открыли шторку новой хотелки: `source` событий `Quick Add` и `Wish Created`. */
enum class QuickAddSource(val value: String) {
    /** Плюс в доке. */
    PLUS("plus"),

    /** Кнопка пустого раздела. */
    EMPTY_STATE("empty_state"),

    /** «Создать «…»» в пустом результате поиска. */
    SEARCH("search"),

    /** «Поделиться» из другого приложения. */
    SHARE_IN("share_in"),

    /** «Вернуться» в снэкбаре «Хотелка не создана». */
    RETURN_TO_DRAFT("return_to_draft"),
}
