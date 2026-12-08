package ru.vitaliy.belyaev.wishapp.domain.model

/** Какой вид приложения показывать: прежний или новый после редизайна. */
enum class UiLook {
    OLD,
    NEW,
    ;

    companion object {
        fun fromStoredValue(value: String?): UiLook? = entries.firstOrNull { it.storedValue == value }
    }
}

val UiLook.storedValue: String
    get() = when (this) {
        UiLook.OLD -> "old"
        UiLook.NEW -> "new"
    }

/**
 * Вид, который увидит пользователь: новый, пока сам не выбрал классический в настройках или в туре.
 * Выбор есть всегда, в обоих видах.
 */
fun resolveUiLook(userChoice: UiLook?): UiLook = userChoice ?: UiLook.NEW
