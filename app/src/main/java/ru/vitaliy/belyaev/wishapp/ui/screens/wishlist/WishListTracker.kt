package ru.vitaliy.belyaev.wishapp.ui.screens.wishlist

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.vitaliy.belyaev.wishapp.domain.model.ListLayout
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.WishListScreenShowEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.ErrorKind
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.ErrorScreen
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.NewLookEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.UndoAction
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.UndoClickedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.WishDetailedDeleteWishConfirmedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.errorShownEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.ageDays
import ru.vitaliy.belyaev.wishapp.domain.repository.AnalyticsRepository
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.WishEntity
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.WishSortMode

/** Ввод в поиске списка и шторки ярлыков считается законченным, когда замер на столько. */
internal const val QUERY_SETTLE_MILLIS = 1_500L

/** События списка, о которых знает только экран: шторки, меню, прокрутка. */
sealed interface ListUiEvent {
    /** Экран открылся: запуск или возврат с другого экрана. */
    data object Shown : ListUiEvent

    /** Ушли с экрана или свернули приложение: конец визита на раздел. */
    data object Left : ListUiEvent

    data class MenuOpened(val sortDotShown: Boolean) : ListUiEvent
    data object SettingsClicked : ListUiEvent
    data object SortSheetOpened : ListUiEvent
    data class ShareMenuOpened(val via: ShareVia) : ListUiEvent
    data class SharePickPartClicked(val via: ShareVia) : ListUiEvent
    data class TagsSheetOpened(val afterManage: Boolean) : ListUiEvent
    data class TagsQuerySettled(val queryLength: Int, val resultsCount: Int) : ListUiEvent
    data class TagsSheetClosed(val hadQuery: Boolean) : ListUiEvent
    data object TagsManageClicked : ListUiEvent
    data class EmptyActionClicked(val action: EmptyAction) : ListUiEvent
    data object SearchCreateClicked : ListUiEvent

    /** Последняя видимая карточка, когда раздел прокручен от начала. */
    data class Scrolled(val lastVisibleIndex: Int) : ListUiEvent
}

enum class ShareVia(val value: String) {
    MENU("menu"),
    HEADER_ICON("header_icon"),
    SELECTION_DOCK("selection_dock"),
}

enum class EmptyAction(val value: String) {
    FIRST_WISH("first_wish"),
    RESTORE("restore"),
}

/** Как сменился раздел: `via` события `Tab Selected`. */
enum class TabVia(val value: String) {
    DOCK("dock"),
    TAGS_SHEET("tags_sheet"),
    BACK("back"),
    SEARCH_OTHER("search_other"),

    /** Выбранный ярлык удалили, список сам вернулся в «Хотелки». */
    TAG_DELETED("tag_deleted"),
}

/** Как закрыли поиск: `via` события `Search - Closed`. */
enum class SearchCloseVia(val value: String) {
    ARROW("arrow"),
    BACK("back"),
    TAB_SWITCH("tab_switch"),
    CREATE("create"),
}

/** Как перенесли карточку: `via` события `Wish Moved`. */
enum class MoveVia(val value: String) {
    DRAG("drag"),
    ACCESSIBILITY("accessibility"),
}

/** Как вошли в режим выбора. */
enum class SelectionVia(val value: String) {
    LONG_PRESS("long_press"),
    PICK_PART("pick_part"),
}

/**
 * Аналитика экрана списка нового вида, по документу «Аналитика Хотелок», раздел «Экран списка».
 * У каждого события экрана есть `tab`, `layout` и `list_size` (хотелок в разделе без поиска).
 *
 * Здесь же то, что живёт дольше одного события: визит на раздел (пустое состояние раз за визит,
 * глубина прокрутки итогом), открытая шторка ярлыков и поиск (длительность, сколько открыли).
 *
 * [state] и [sectionSize] читают текущее состояние списка в момент события.
 */
@Suppress("TooManyFunctions")
internal class WishListTracker(
    private val analytics: AnalyticsRepository,
    private val scope: CoroutineScope,
    private val state: () -> WishListUiState,
    private val sectionSize: () -> Int,
    private val counts: suspend () -> Pair<Long, Long>,
) {
    private var emptyShownSection: ListSection? = null
    private var maxVisibleIndex = -1
    private var tagsSheetOpenedAt = 0L
    private var search: SearchVisit? = null
    private var settleJob: Job? = null
    private var afterPickPart = false

    fun onUiEvent(event: ListUiEvent) {
        when (event) {
            ListUiEvent.Shown -> trackShown()
            ListUiEvent.Left -> endVisit()
            is ListUiEvent.MenuOpened -> screen("Menu Opened", "sort_dot_shown" to event.sortDotShown)
            ListUiEvent.SettingsClicked -> screen("Settings Clicked")
            ListUiEvent.SortSheetOpened -> screen("Sort Sheet Opened", "sort" to state().sort.value())
            is ListUiEvent.ShareMenuOpened -> screen("Share Menu Opened", "via" to event.via.value)
            is ListUiEvent.SharePickPartClicked -> {
                afterPickPart = true
                screen("Share Pick Part Clicked", "via" to event.via.value, "wishes_count" to sectionSize())
            }
            is ListUiEvent.TagsSheetOpened,
            is ListUiEvent.TagsQuerySettled,
            is ListUiEvent.TagsSheetClosed,
            ListUiEvent.TagsManageClicked,
            -> onTagsSheetEvent(event)
            is ListUiEvent.EmptyActionClicked -> screen("Empty Action Clicked", "action" to event.action.value)
            ListUiEvent.SearchCreateClicked -> {
                searchEvent("Create Clicked", "query_length" to queryLength())
                onSearchClosed(SearchCloseVia.CREATE)
            }
            is ListUiEvent.Scrolled -> maxVisibleIndex = maxOf(maxVisibleIndex, event.lastVisibleIndex)
        }
    }

    private fun onTagsSheetEvent(event: ListUiEvent) {
        when (event) {
            is ListUiEvent.TagsSheetOpened -> {
                tagsSheetOpenedAt = SystemClock.elapsedRealtime()
                val via = if (event.afterManage) "after_manage" else "dock"
                tags(
                    "Opened",
                    "tags_count" to state().tags.size,
                    "has_selected" to (state().selectedTag != null),
                    "via" to via,
                )
            }
            is ListUiEvent.TagsQuerySettled -> tags(
                "Query Settled",
                "query_length" to event.queryLength,
                "results_count" to event.resultsCount,
                "tags_count" to state().tags.size,
            )
            is ListUiEvent.TagsSheetClosed -> tags(
                "Closed",
                "had_query" to event.hadQuery,
                "duration_s" to secondsSince(tagsSheetOpenedAt),
            )
            ListUiEvent.TagsManageClicked -> tags("Manage Clicked", "tags_count" to state().tags.size)
            else -> Unit
        }
    }

    /** Новое состояние списка: пустой раздел считаем раз за визит. */
    fun onState(state: WishListUiState) {
        if (state.sectionIsEmpty && emptyShownSection != state.section) {
            emptyShownSection = state.section
            screen("Empty Shown")
        }
    }

    fun onTabSelected(from: ListSection, to: ListSection, via: TabVia) {
        if (from == to) return
        endVisit()
        screen("Tab Selected", "from_tab" to from.value(), "via" to via.value, "tab" to to.value())
    }

    fun onTagPicked(pick: TagPick) {
        val item = state().tags.firstOrNull { it.tag.id == pick.tagId }
        tags(
            "Tag Selected",
            "position" to pick.position,
            "tags_count" to state().tags.size,
            "tag_wishes_count" to item?.wishesCount,
            "with_query" to pick.withQuery,
            "was_selected" to (state().selectedTag?.id == pick.tagId),
        )
    }

    fun onWishOpened(wish: WishEntity, position: Int, keyboardOpen: Boolean) {
        val inSearch = search != null
        screen(
            "Wish Opened",
            "position" to position,
            "in_search" to inSearch,
            "has_images" to wish.images.isNotEmpty(),
            "links_count" to wish.links.size,
            "tags_count" to wish.tags.size,
            "age_days" to wish.ageDays(System.currentTimeMillis()),
        )
        search?.let { visit ->
            visit.resultsOpened++
            searchEvent(
                "Result Opened",
                "query_length" to queryLength(),
                "results_count" to state().cards.size,
                "position" to position,
                "keyboard_open" to keyboardOpen,
            )
        }
    }

    fun onSortSelected(previous: SectionSort, sort: SectionSort) {
        screen(
            "Sort Selected",
            "sort" to sort.value(),
            "previous_sort" to previous.value(),
            "changed" to (sort != previous),
        )
    }

    fun onLayoutChanged(layout: ListLayout) = screen("Layout Changed", "layout" to layout.storedValue)

    fun onShareClicked(format: ShareFormat, wishes: List<WishEntity>, selected: Boolean) {
        screen(
            "Share Clicked",
            "share_type" to format.value(),
            "wishes_count" to wishes.size,
            "total_images_count" to wishes.sumOf { it.images.size },
            "selected" to selected,
            "after_pick_part" to (selected && afterPickPart),
        )
    }

    fun onShareFailed(format: ShareFormat, wishes: List<WishEntity>, error: Throwable) {
        screen(
            "Share Pdf Failed",
            "share_type" to format.value(),
            "wishes_count" to wishes.size,
            "total_images_count" to wishes.sumOf { it.images.size },
            "error" to error.javaClass.simpleName,
        )
        analytics.trackEvent(errorShownEvent(ErrorKind.SHARE, ErrorScreen.WISH_LIST))
    }

    fun onSearchOpened() {
        search = SearchVisit(openedAt = SystemClock.elapsedRealtime())
        searchEvent("Opened")
    }

    /** Запрос изменился: считаем его, когда ввод замрёт. Пустой результат — раз на запрос. */
    fun onSearchQueryChanged(query: String) {
        settleJob?.cancel()
        val length = query.trim().length
        if (length == 0) return
        search?.hadQuery = true
        settleJob = scope.launch {
            delay(QUERY_SETTLE_MILLIS)
            val results = state().cards.size
            searchEvent("Query Settled", "query_length" to length, "results_count" to results)
            if (results == 0) {
                searchEvent("Empty Shown", "query_length" to length, "other_count" to otherCount())
            }
        }
    }

    fun onSearchOtherSectionClicked(to: ListSection) {
        searchEvent("Other Section Clicked", "to_tab" to to.value(), "other_count" to otherCount())
    }

    fun onSearchClosed(via: SearchCloseVia) {
        val visit = search ?: return
        settleJob?.cancel()
        searchEvent(
            "Closed",
            "via" to via.value,
            "had_query" to visit.hadQuery,
            "results_opened" to visit.resultsOpened,
            "duration_s" to secondsSince(visit.openedAt),
        )
        search = null
    }

    fun onSelectionStarted(via: SelectionVia) = screen("Selection Started", "via" to via.value)

    fun onSelectAllClicked(count: Int) = screen("Select All Clicked", "count" to count)

    fun onSelectionCleared() {
        afterPickPart = false
    }

    fun onBulkAction(action: BulkAction, count: Int) {
        screen("Bulk Action", "action" to action.value(), "count" to count)
    }

    fun onWishMoved(via: MoveVia) = screen("Wish Moved", "via" to via.value)

    fun onUndo(action: BulkAction, count: Int, isEmptyWish: Boolean) {
        val undo = when {
            isEmptyWish -> UndoAction.EMPTY_WISH
            action == BulkAction.DELETE -> UndoAction.DELETE_WISH
            action == BulkAction.CAME_TRUE -> UndoAction.DONE
            else -> UndoAction.WISH_AGAIN
        }
        analytics.trackEvent(UndoClickedEvent(undo, count))
    }

    /** Действие с экрана хотелки. Удаление — то же событие, что в старом виде. */
    fun onWishScreenAction(action: BulkAction, wish: WishEntity) {
        val event = when (action) {
            BulkAction.CAME_TRUE -> NewLookEvent("Wish Detailed Screen - Came True Clicked")
            BulkAction.WISH_AGAIN -> NewLookEvent("Wish Detailed Screen - Wish Again Clicked")
            BulkAction.DELETE -> WishDetailedDeleteWishConfirmedEvent(
                wasDone = wish.isCompleted,
                ageDays = wish.ageDays(System.currentTimeMillis()),
                hasImages = wish.images.isNotEmpty(),
                hasLinks = wish.links.isNotEmpty(),
            )
        }
        analytics.trackEvent(event)
    }

    private fun trackShown() {
        val current = state()
        scope.launch {
            val (wishesCount, doneCount) = counts()
            val sort = (current.sort as? SectionSort.Main)?.mode
            analytics.trackEvent(
                WishListScreenShowEvent(
                    currentWishesCount = wishesCount,
                    completedWishesCount = doneCount,
                    tagsCount = current.tags.size,
                ).let { show ->
                    NewLookEvent(
                        name = show.name,
                        params = show.params + commonParams() + mapOf(
                            "sort" to sort?.analyticsValue(),
                            "done_sort" to (current.sort as? SectionSort.Done)?.mode?.storedValue,
                        ).filterValues { it != null },
                    )
                },
            )
        }
    }

    /** Конец визита на раздел: глубина прокрутки, если листали, и сброс счётчиков визита. */
    private fun endVisit() {
        if (maxVisibleIndex >= 0) {
            val size = sectionSize().coerceAtLeast(1)
            screen(
                "Scroll Depth",
                "max_index" to maxVisibleIndex,
                "max_share" to ((maxVisibleIndex + 1) * PERCENT / size).coerceAtMost(PERCENT),
            )
        }
        maxVisibleIndex = -1
        emptyShownSection = null
    }

    private fun queryLength(): Int = state().search?.query?.trim()?.length ?: 0

    private fun otherCount(): Int = state().search?.otherSectionMatches ?: 0

    private fun commonParams(): Map<String, Any?> {
        val current = state()
        return mapOf(
            "tab" to current.section.value(),
            "layout" to current.layout.storedValue,
            "list_size" to sectionSize(),
        )
    }

    private fun screen(action: String, vararg params: Pair<String, Any?>) =
        send("Wish List Screen - $action", params)

    private fun tags(action: String, vararg params: Pair<String, Any?>) = send("Tags Sheet - $action", params)

    private fun searchEvent(action: String, vararg params: Pair<String, Any?>) = send("Search - $action", params)

    private fun send(name: String, params: Array<out Pair<String, Any?>>) {
        // Свои параметры события важнее общих: у Tab Selected свой tab, раздел после смены
        analytics.trackEvent(NewLookEvent(name, commonParams() + params.toMap()))
    }

    private fun secondsSince(startMillis: Long): Long = (SystemClock.elapsedRealtime() - startMillis) / MILLIS_IN_SECOND

    private class SearchVisit(val openedAt: Long) {
        var hadQuery = false
        var resultsOpened = 0
    }

    private companion object {
        const val PERCENT = 100
        const val MILLIS_IN_SECOND = 1_000L
    }
}

private fun ListSection.value(): String = when (this) {
    ListSection.Wishes -> "wishes"
    ListSection.Done -> "done"
    is ListSection.Tag -> "tag"
}

private fun SectionSort.value(): String = when (this) {
    is SectionSort.Main -> mode.analyticsValue()
    is SectionSort.Done -> mode.storedValue
}

// Значения строками, а не из имён классов: R8 в релизе переименовывает классы. Те же, что в старом виде
private fun WishSortMode.analyticsValue(): String = when (this) {
    WishSortMode.Default -> "default"
    WishSortMode.CreatedDateNewest -> "created_newest"
    WishSortMode.CreatedDateOldest -> "created_oldest"
    WishSortMode.TitleAZ -> "title_az"
    WishSortMode.TitleZA -> "title_za"
}

private fun BulkAction.value(): String = when (this) {
    BulkAction.CAME_TRUE -> "came_true"
    BulkAction.WISH_AGAIN -> "wish_again"
    BulkAction.DELETE -> "delete"
}

private fun ShareFormat.value(): String = when (this) {
    ShareFormat.TEXT -> "text"
    ShareFormat.PDF -> "pdf"
    ShareFormat.IMAGE -> "image"
}
