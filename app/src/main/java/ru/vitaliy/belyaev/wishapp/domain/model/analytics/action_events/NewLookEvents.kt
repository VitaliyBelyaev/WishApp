package ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events

import ru.vitaliy.belyaev.wishapp.domain.model.analytics.AnalyticsEvent

/**
 * Событие экранов нового вида. Имена и параметры — по документу «Аналитика Хотелок», разделы
 * «Экран списка», «События новых экранов» и «Экраны частей 2.3–2.10». Имена в стиле старых
 * «Экран - Действие», параметры в snake_case. Где действие то же, что в старом виде, имя то же:
 * вид различаем по свойству пользователя `ui_look`.
 *
 * Текст поиска, названия хотелок, ярлыков и ссылки не отправляем никогда, только длины и счётчики.
 */
data class NewLookEvent(
    override val name: String,
    override val params: Map<String, Any?> = emptyMap(),
) : AnalyticsEvent

/** Где показали ошибку: `kind` события `Error Shown`. */
enum class ErrorKind(val value: String) {
    IMAGE_ADD("image_add"),
    LINK_OPEN("link_open"),
    BACKUP("backup"),
    RESTORE("restore"),
    SHARE("share"),
}

/** Показали ошибку человеку: снэкбар или карточку. Одно событие на все экраны нового вида. */
fun errorShownEvent(kind: ErrorKind, screen: String): AnalyticsEvent = NewLookEvent(
    name = "Error Shown",
    params = mapOf("kind" to kind.value, "screen" to screen),
)

/** Значения `screen` у `Error Shown`. */
object ErrorScreen {
    const val WISH_LIST = "wish_list"
    const val NEW_WISH = "new_wish"
    const val WISH = "wish"
    const val PHOTO_VIEWER = "photo_viewer"
    const val BACKUP = "backup"
}

/** Откуда добавили фото: экран хотелки или просмотр. */
enum class ImagesSource(val value: String) {
    WISH_SCREEN("wish_screen"),
    VIEWER("viewer"),
}

/**
 * Выбрали фото в системной галерее, с экрана хотелки или из просмотра. Старый экран хотелки шлёт
 * своё `Wish Detailed Screen - Images Selected`, это событие только нового вида.
 */
fun imagesSelectedEvent(source: ImagesSource, count: Int): AnalyticsEvent = NewLookEvent(
    name = "Wish Images Viewer Screen - Images Selected",
    params = mapOf("source" to source.value, "count" to count),
)

/** Как добавили ссылку на экране хотелки: ввели в поле или кнопкой «Вставить». */
enum class LinkSource(val value: String) {
    FIELD("field"),
    PASTE("paste"),
}

/** Где создали ярлык из выбора ярлыков. Экран управления ярлыками шлёт своё `Edit Tags Screen - Tag Created`. */
enum class TagCreatedSource(val value: String) {
    WISH_SCREEN("wish_screen"),
    NEW_WISH("new_wish"),
}

fun tagCreatedEvent(source: TagCreatedSource): AnalyticsEvent = NewLookEvent(
    name = "Wish Tags Screen - Tag Created",
    params = mapOf("source" to source.value),
)
