package ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events

import ru.vitaliy.belyaev.wishapp.domain.model.analytics.AnalyticsEvent

/**
 * «Вернуть» в снэкбаре нового вида: ошибаются ли без диалогов. Одно событие на все экраны,
 * что отменили — в `action`, сколько хотелок вернули — в `count`.
 */
data class UndoClickedEvent(val action: UndoAction, val count: Int = 1) : AnalyticsEvent {

    override val name: String = "Undo Clicked"

    override val params: Map<String, Any?> = mapOf("action" to action.value, "count" to count)
}

enum class UndoAction(val value: String) {
    DELETE_TAG("delete_tag"),
    DELETE_WISH("delete_wish"),
    DONE("done"),
    WISH_AGAIN("wish_again"),

    /** Пустая хотелка, удалённая при выходе с её экрана. */
    EMPTY_WISH("empty_wish"),
    DELETE_IMAGE("delete_image"),
    DELETE_LINK("delete_link"),

    /** Ярлык, снятый с хотелки на её экране. */
    REMOVE_TAG("remove_tag"),
}
