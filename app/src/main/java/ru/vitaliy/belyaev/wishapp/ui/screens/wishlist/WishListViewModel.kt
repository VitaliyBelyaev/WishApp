package ru.vitaliy.belyaev.wishapp.ui.screens.wishlist

import android.content.Intent
import androidx.lifecycle.viewModelScope
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.Collator
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import ru.vitaliy.belyaev.wishapp.data.repository.datastore.DataStoreRepository
import ru.vitaliy.belyaev.wishapp.domain.model.DoneSortMode
import ru.vitaliy.belyaev.wishapp.domain.model.ListLayout
import ru.vitaliy.belyaev.wishapp.domain.use_case.ReviewTrigger
import ru.vitaliy.belyaev.wishapp.domain.use_case.ScreenTracking
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.TagEntity
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.WishEntity
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.WishSortMode
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.isEmpty
import ru.vitaliy.belyaev.wishapp.shared.domain.repository.WishesRepository
import ru.vitaliy.belyaev.wishapp.ui.components.wish.toWishCardModel
import ru.vitaliy.belyaev.wishapp.ui.core.viewmodel.BaseViewModel
import ru.vitaliy.belyaev.wishapp.ui.screens.tags.TagDeleteQueue
import ru.vitaliy.belyaev.wishapp.ui.screens.wish.WishScreenResult
import ru.vitaliy.belyaev.wishapp.ui.screens.wish.WishWriteQueue
import timber.log.Timber

/** Формат шеринга из меню. */
enum class ShareFormat { TEXT, PDF, IMAGE }

/** Разовые события для экрана. */
sealed interface WishListEvent {
    data class ShareFailed(val format: ShareFormat) : WishListEvent

    /** Готовое окно «Поделиться». Запускает экран: ViewModel не держит `Context` активити. */
    class Share(val intent: Intent) : WishListEvent

    /**
     * Снэкбар с «Вернуть». [onUndo] возвращает хотелки в раздел, [onConfirm] записывает действие
     * в базу, когда снэкбар закрылся сам или его сменило другое сообщение.
     *
     * [wish] есть у действия с экрана хотелки: снэкбар называет её. У пустой хотелки, удалённой
     * при выходе, [isEmptyWish].
     */
    class Undoable(
        val action: BulkAction,
        val count: Int,
        val onUndo: () -> Unit,
        val onConfirm: () -> Unit,
        val wish: WishEntity? = null,
        val isEmptyWish: Boolean = false,
    ) : WishListEvent
}

/**
 * Список нового вида: разделы «Хотелки», «Сбылось» и ярлык, сортировка, вид и поиск.
 *
 * Поиск фильтрует в памяти уже загруженный раздел по названию и комментарию. Запрос живёт здесь,
 * поэтому он сохраняется, когда открыли хотелку и вернулись.
 */
// Обработчики экрана списка: разделы, поиск, вид, сортировка, шеринг, режим выбора и перенос
@Suppress("TooManyFunctions")
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WishListViewModel @Inject constructor(
    private val wishesRepository: WishesRepository,
    private val tagDeleteQueue: TagDeleteQueue,
    private val sharer: WishListSharer,
    private val dataStoreRepository: DataStoreRepository,
    private val wishWriteQueue: WishWriteQueue,
    tracking: ScreenTracking,
) : BaseViewModel() {

    private val positiveActions = tracking.positiveActions

    private val _uiState = MutableStateFlow(WishListUiState())
    val uiState: StateFlow<WishListUiState> = _uiState.asStateFlow()

    private val _events = Channel<WishListEvent>(capacity = Channel.BUFFERED)
    val events: Flow<WishListEvent> = _events.receiveAsFlow()

    /** Какой файл для «Поделиться» сейчас собирается: PDF или картинка; `null` — ничего. */
    private val _preparingShare = MutableStateFlow<ShareFormat?>(null)
    val preparingShare: StateFlow<ShareFormat?> = _preparingShare.asStateFlow()

    private val sectionFlow = MutableStateFlow<ListSection>(ListSection.Wishes)

    /**
     * Раздел, выбранный в доке, сразу по нажатию. Список приходит из базы позже, и если ждать его,
     * вкладка сначала отыгрывала нажатие и только потом заливалась цветом: выглядело как мигание.
     */
    val dockSection: StateFlow<ListSection> = sectionFlow.asStateFlow()

    /** `null`, пока поиск закрыт. */
    private val queryFlow = MutableStateFlow<String?>(null)

    private val selectedIdsFlow = MutableStateFlow<Set<String>>(emptySet())

    /** Хотелки, ушедшие из раздела по массовому действию, пока снэкбар даёт его отменить. */
    private val hiddenIdsFlow = MutableStateFlow<Set<String>>(emptySet())

    /**
     * Массовые «Сбылось» и «Снова хочу», которые ещё можно отменить. Их записываем раньше снэкбара,
     * если человек сам ушёл в другой раздел: иначе он не нашёл бы там только что отмеченные.
     */
    private val pendingMoves = mutableListOf<PendingBulk>()

    /** Порядок после переноса до того, как его вернёт база: без него карточка на миг прыгала назад. */
    private val movedWishesFlow = MutableStateFlow<List<WishEntity>?>(null)
    private var lastDbWishes: List<WishEntity>? = null

    /** Хотелки раздела без поиска и без скрытых: их же отправляет шеринг и по ним считается перенос. */
    private var sectionWishes: List<WishEntity> = emptyList()

    private val tracker = WishListTracker(
        analytics = tracking.analytics,
        scope = viewModelScope,
        state = { uiState.value },
        sectionSize = { sectionWishes.size },
        counts = {
            wishesRepository.getWishesCount(isCompleted = false) to wishesRepository.getWishesCount(isCompleted = true)
        },
    )

    init {
        launchSafe { observeList() }
    }

    /** Событие экрана, о котором ViewModel иначе не узнала бы: только для аналитики. */
    fun onUiEvent(event: ListUiEvent) = tracker.onUiEvent(event)

    fun onSectionSelected(section: ListSection, via: TabVia) {
        // Смена раздела в панели закрывает поиск и снимает выбор
        if (queryFlow.value != null) tracker.onSearchClosed(SearchCloseVia.TAB_SWITCH)
        tracker.onTabSelected(from = sectionFlow.value, to = section, via = via)
        queryFlow.value = null
        clearSelection()
        commitPendingMoves()
        sectionFlow.value = section
    }

    fun onTagPicked(pick: TagPick) {
        tracker.onTagPicked(pick)
        onSectionSelected(ListSection.Tag(pick.tagId), TabVia.TAGS_SHEET)
    }

    /** Открыли хотелку из списка. [keyboardOpen]: клавиатура поиска была открыта. */
    fun onWishOpened(wishId: String, keyboardOpen: Boolean) {
        val position = uiState.value.cards.indexOfFirst { it.id == wishId }
        val wish = sectionWishes.firstOrNull { it.id == wishId } ?: return
        tracker.onWishOpened(wish, position, keyboardOpen)
    }

    /** Нажатие в режиме выбора переключает карточку. Сняли последнюю — режим закрывается. */
    fun onWishToggled(wishId: String) {
        selectedIdsFlow.update { ids -> if (wishId in ids) ids - wishId else ids + wishId }
        if (selectedIdsFlow.value.isEmpty()) tracker.onSelectionCleared()
    }

    /** Долгое нажатие без переноса выбирает карточку и открывает режим выбора. */
    fun onWishLongPressed(wishId: String) {
        if (selectedIdsFlow.value.isEmpty()) tracker.onSelectionStarted(SelectionVia.LONG_PRESS)
        selectedIdsFlow.update { it + wishId }
    }

    /** «Все» в шапке выбора. */
    fun onSelectAllClicked() {
        selectAll()
        tracker.onSelectAllClicked(uiState.value.cards.size)
    }

    /** «Выбрать только часть» в меню «Поделиться»: выбор открывается со всеми отмеченными. */
    fun onPickPartClicked(via: ShareVia) {
        tracker.onUiEvent(ListUiEvent.SharePickPartClicked(via))
        tracker.onSelectionStarted(SelectionVia.PICK_PART)
        selectAll()
    }

    private fun selectAll() {
        selectedIdsFlow.value = uiState.value.cards.mapTo(mutableSetOf()) { it.id }
    }

    fun onSelectionCleared() = clearSelection()

    private fun clearSelection() {
        selectedIdsFlow.value = emptySet()
        tracker.onSelectionCleared()
    }

    /**
     * Карточку перенесли на место [toIndex] в разделе. В базу пишутся только пройденные хотелки
     * раздела: в ярлыке это хотелки ярлыка, остальные позиции не трогаются.
     */
    fun onWishMoved(wishId: String, toIndex: Int) = moveWish(wishId, toIndex, MoveVia.DRAG)

    private fun moveWish(wishId: String, toIndex: Int, via: MoveVia) {
        val wishes = sectionWishes
        val fromIndex = wishes.indexOfFirst { it.id == wishId }
        if (fromIndex < 0 || toIndex !in wishes.indices || fromIndex == toIndex) return
        val moved = wishes[fromIndex]
        val passed = if (toIndex > fromIndex) {
            wishes.subList(fromIndex + 1, toIndex + 1).toList()
        } else {
            wishes.subList(toIndex, fromIndex).asReversed().toList()
        }
        movedWishesFlow.value = wishes.withMove(fromIndex, toIndex, passed)
        tracker.onWishMoved(via)
        launchSafe {
            wishesRepository.swapMovedWishPositionWithPassedWishes(
                wishId = moved.id,
                wishPosition = moved.position,
                passedWishes = passed,
            )
        }
    }

    /** «Выше» и «Ниже» для TalkBack: перенос на одну карточку. */
    fun onWishMovedBy(wishId: String, step: Int) {
        val index = sectionWishes.indexOfFirst { it.id == wishId }
        if (index >= 0) moveWish(wishId, index + step, MoveVia.ACCESSIBILITY)
    }

    fun onBulkActionClicked(action: BulkAction) {
        val ids = selectedIdsFlow.value
        if (ids.isEmpty()) return
        tracker.onBulkAction(action, ids.size)
        // Массовое «Сбылось» даёт одно действие, сколько бы хотелок ни отметили
        if (action == BulkAction.CAME_TRUE) launchSafe { positiveActions.record(ReviewTrigger.BULK_CAME_TRUE) }
        clearSelection()
        startUndoable(action, ids, wish = null, isEmptyWish = false)
    }

    /**
     * Экран хотелки закрыт. Сначала правки с него доходят до базы, затем пустая хотелка удаляется,
     * а «Удалить», «Сбылось» и «Снова хочу» идут так же, как массовое действие над одной карточкой:
     * хотелка уходит из раздела сразу, база меняется после снэкбара.
     */
    fun onWishScreenResult(result: WishScreenResult) {
        val ids = setOf(result.wishId)
        // Хотелка с действием прячется сразу, ещё до записи: иначе мелькнёт на списке
        if (result.action != null) hiddenIdsFlow.update { it + ids }
        launchSafe {
            val wish = wishWriteQueue.finish(result.wishId)
            when {
                wish == null -> hiddenIdsFlow.update { it - ids }
                wish.isEmpty() -> startUndoable(BulkAction.DELETE, ids, wish = null, isEmptyWish = true)
                result.action != null -> {
                    tracker.onWishScreenAction(result.action, wish)
                    if (result.action == BulkAction.CAME_TRUE) positiveActions.record(ReviewTrigger.CAME_TRUE)
                    startUndoable(result.action, ids, wish = wish, isEmptyWish = false)
                }
            }
        }
    }

    private fun startUndoable(action: BulkAction, ids: Set<String>, wish: WishEntity?, isEmptyWish: Boolean) {
        hiddenIdsFlow.update { it + ids }
        val pending = PendingBulk(action, ids)
        if (action != BulkAction.DELETE) pendingMoves += pending
        launchSafe {
            _events.send(
                WishListEvent.Undoable(
                    action = action,
                    count = ids.size,
                    onUndo = {
                        tracker.onUndo(action, ids.size, isEmptyWish)
                        undoBulk(pending)
                    },
                    onConfirm = { commitBulk(pending) },
                    wish = wish,
                    isEmptyWish = isEmptyWish,
                ),
            )
        }
    }

    private fun commitBulk(pending: PendingBulk) {
        if (pending.isCommitted) return
        pending.isCommitted = true
        pendingMoves -= pending
        launchSafe {
            try {
                applyBulkAction(pending.action, pending.ids.toList())
            } finally {
                // База уже без этих хотелок в разделе, прятать их больше не нужно
                hiddenIdsFlow.update { it - pending.ids }
            }
        }
    }

    private fun undoBulk(pending: PendingBulk) {
        pendingMoves -= pending
        if (!pending.isCommitted) {
            pending.isCommitted = true
            hiddenIdsFlow.update { it - pending.ids }
            return
        }
        // Уже записано, потому что ушли в другой раздел: возвращаем обратным действием.
        // Место в «Моём порядке» при этом не восстанавливается, хотелка встаёт наверх
        val reverse = when (pending.action) {
            BulkAction.CAME_TRUE -> BulkAction.WISH_AGAIN
            BulkAction.WISH_AGAIN -> BulkAction.CAME_TRUE
            BulkAction.DELETE -> return
        }
        launchSafe { applyBulkAction(reverse, pending.ids.toList()) }
    }

    private fun commitPendingMoves() {
        pendingMoves.toList().forEach(::commitBulk)
    }

    private suspend fun applyBulkAction(action: BulkAction, ids: List<String>) {
        when (action) {
            BulkAction.DELETE -> wishesRepository.deleteWishesByIds(ids)
            BulkAction.CAME_TRUE -> ids.forEach { wishesRepository.updateWishIsCompleted(newValue = true, wishId = it) }
            BulkAction.WISH_AGAIN -> ids.forEach {
                wishesRepository.updateWishIsCompleted(newValue = false, wishId = it)
            }
        }
    }

    fun onSearchOpened() {
        if (queryFlow.value == null) {
            queryFlow.value = ""
            tracker.onSearchOpened()
        }
    }

    fun onSearchQueryChanged(query: String) {
        queryFlow.value = query
        tracker.onSearchQueryChanged(query)
    }

    fun onSearchClosed(via: SearchCloseVia) {
        if (queryFlow.value != null) tracker.onSearchClosed(via)
        queryFlow.value = null
    }

    /** Кнопка «В «Сбылось»» в пустом результате: тот же запрос в соседнем разделе. */
    fun onGoToOtherSectionClicked() {
        val query = queryFlow.value
        val from = sectionFlow.value
        val to = otherSection(from)
        tracker.onSearchOtherSectionClicked(to)
        tracker.onTabSelected(from = from, to = to, via = TabVia.SEARCH_OTHER)
        commitPendingMoves()
        sectionFlow.value = to
        queryFlow.value = query
    }

    fun onLayoutToggled() {
        val newLayout = when (uiState.value.layout) {
            ListLayout.CARDS -> ListLayout.LIST
            ListLayout.LIST -> ListLayout.CARDS
        }
        tracker.onLayoutChanged(newLayout)
        launchSafe { dataStoreRepository.updateListLayout(newLayout) }
    }

    fun onSortSelected(sort: SectionSort) {
        tracker.onSortSelected(previous = uiState.value.sort, sort = sort)
        launchSafe {
            when (sort) {
                is SectionSort.Main -> dataStoreRepository.updateSelectedSortMode(sort.mode)
                is SectionSort.Done -> dataStoreRepository.updateDoneSortMode(sort.mode)
            }
        }
    }

    fun onShareClicked(format: ShareFormat) {
        // В режиме выбора отправляются выбранные, в порядке раздела
        val selectedIds = selectedIdsFlow.value
        val wishes = if (selectedIds.isEmpty()) sectionWishes else sectionWishes.filter { it.id in selectedIds }
        val state = uiState.value
        tracker.onShareClicked(format, wishes, selected = selectedIds.isNotEmpty())
        when (format) {
            ShareFormat.TEXT -> launchSafe {
                _events.send(WishListEvent.Share(sharer.textIntent(state.section, wishes)))
                positiveActions.record(ReviewTrigger.SHARE)
            }
            ShareFormat.PDF, ShareFormat.IMAGE -> launchSafe {
                _preparingShare.value = format
                val intent = try {
                    if (format == ShareFormat.PDF) {
                        sharer.pdfIntent(state.section, wishes)
                    } else {
                        sharer.imageIntent(state.section, wishes)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Timber.e(error)
                    FirebaseCrashlytics.getInstance().recordException(error)
                    tracker.onShareFailed(format, wishes, error)
                    _events.send(WishListEvent.ShareFailed(format))
                    return@launchSafe
                } finally {
                    _preparingShare.value = null
                }
                _events.send(WishListEvent.Share(intent))
                // Картинка карточкой оценку не просит: по решению считаются текст и PDF
                if (format == ShareFormat.PDF) positiveActions.record(ReviewTrigger.SHARE)
            }
        }
    }

    private suspend fun observeList() {
        // Ярлык, удалённый с «Вернуть», пропадает из шторки сразу, хотя из базы уходит после снэкбара
        val tagsFlow = tagDeleteQueue.observeVisibleTags().map { tags ->
            val collator = Collator.getInstance()
            tags.map { TagSheetItem(it.tag, it.wishesCount) }.sortedWith(compareBy(collator) { it.tag.title })
        }
        val settingsFlow = combine(
            dataStoreRepository.selectedSortModeFlow,
            dataStoreRepository.doneSortModeFlow,
            dataStoreRepository.listLayoutFlow,
        ) { mainSort, doneSort, layout -> ListSettings(mainSort, doneSort, layout) }
            .distinctUntilChanged()

        val sectionWishesFlow = combine(sectionFlow, settingsFlow) { section, settings -> section to settings }
            .distinctUntilChanged()
            .flatMapLatest { (section, settings) ->
                observeSectionWishes(section, settings).map { wishes -> SectionData(section, settings, wishes) }
            }

        // Соседний раздел нужен только для пустого результата поиска, без поиска не подписываемся
        val otherSectionFlow = combine(sectionFlow, queryFlow.map { it != null }.distinctUntilChanged()) { s, open ->
            s to open
        }.flatMapLatest { (section, isSearchOpen) ->
            if (isSearchOpen) observeOtherSectionWishes(section) else flowOf(emptyList())
        }

        val searchFlow = combine(queryFlow, otherSectionFlow) { query, otherWishes -> SearchInput(query, otherWishes) }
        val localFlow = combine(selectedIdsFlow, hiddenIdsFlow, movedWishesFlow) { selected, hidden, moved ->
            LocalState(selected, hidden, moved)
        }

        combine(
            sectionWishesFlow,
            tagsFlow,
            wishesRepository.observeWishesCount(isCompleted = true),
            searchFlow,
            localFlow,
        ) { data, tags, doneCount, searchInput, local ->
            buildState(data, tags, doneCount, searchInput, local)
        }.collect { state ->
            // Ярлык удалили, пока он был выбран: возвращаемся в «Хотелки»
            if (state.section is ListSection.Tag && state.selectedTag == null) {
                onSectionSelected(ListSection.Wishes, TabVia.TAG_DELETED)
                return@collect
            }
            _uiState.value = state
            tracker.onState(state)
        }
    }

    private fun buildState(
        data: SectionData,
        tags: List<TagSheetItem>,
        doneCount: Long,
        searchInput: SearchInput,
        local: LocalState,
    ): WishListUiState {
        val query = searchInput.query
        val section = data.section
        val selectedTag: TagEntity? = (section as? ListSection.Tag)?.let { tagSection ->
            tags.firstOrNull { it.tag.id == tagSection.tagId }?.tag
        }
        // Новый список из базы уже с записанным порядком: свой порядок после переноса больше не нужен
        if (data.wishes !== lastDbWishes) {
            lastDbWishes = data.wishes
            movedWishesFlow.value = null
        }
        val wishes = (local.movedWishes ?: data.wishes).filterNot { it.id in local.hiddenIds }
        sectionWishes = wishes
        val visibleWishes = if (query.isNullOrBlank()) wishes else wishes.filter { it.matches(query) }
        val search = query?.let { q ->
            SearchState(
                query = q,
                otherSectionMatches = if (q.isBlank()) 0 else searchInput.otherWishes.count { it.matches(q) },
            )
        }
        return WishListUiState(
            section = section,
            selectedTag = selectedTag,
            cards = visibleWishes.map { it.toWishCardModel(filterTag = selectedTag) },
            isLoading = false,
            layout = data.settings.layout,
            sort = when (section) {
                ListSection.Done -> SectionSort.Done(data.settings.doneSort)
                else -> SectionSort.Main(data.settings.mainSort)
            },
            doneCount = doneCount,
            tags = tags,
            search = search,
            // Выбор живёт, пока хотелка в разделе: удалённые и ушедшие в другой раздел выпадают
            selectedIds = local.selectedIds.filterTo(mutableSetOf()) { id -> wishes.any { it.id == id } },
        )
    }

    private fun observeSectionWishes(section: ListSection, settings: ListSettings): Flow<List<WishEntity>> {
        return when (section) {
            ListSection.Wishes -> wishesRepository.observeAllWishesSorted(
                isCompleted = false,
                sortMode = settings.mainSort,
            )
            is ListSection.Tag -> wishesRepository.observeWishesByTagSorted(section.tagId, settings.mainSort)
            ListSection.Done -> when (settings.doneSort) {
                DoneSortMode.NEWEST -> wishesRepository.observeCompletedWishesByCompletionDate(newestFirst = true)
                DoneSortMode.OLDEST -> wishesRepository.observeCompletedWishesByCompletionDate(newestFirst = false)
                DoneSortMode.TITLE_AZ -> wishesRepository.observeAllWishesSorted(true, WishSortMode.TitleAZ)
                DoneSortMode.TITLE_ZA -> wishesRepository.observeAllWishesSorted(true, WishSortMode.TitleZA)
            }
        }
    }

    private fun observeOtherSectionWishes(section: ListSection): Flow<List<WishEntity>> {
        val isCompleted = otherSection(section) == ListSection.Done
        return wishesRepository.observeAllWishes(isCompleted = isCompleted)
    }

    private fun otherSection(section: ListSection): ListSection = when (section) {
        ListSection.Done -> ListSection.Wishes
        else -> ListSection.Done
    }

    private data class ListSettings(
        val mainSort: WishSortMode,
        val doneSort: DoneSortMode,
        val layout: ListLayout,
    )

    /** Запрос, `null` пока поиск закрыт, и хотелки соседнего раздела для пустого результата. */
    private class SearchInput(val query: String?, val otherWishes: List<WishEntity>)

    private class PendingBulk(val action: BulkAction, val ids: Set<String>) {
        var isCommitted: Boolean = false
    }

    private class LocalState(
        val selectedIds: Set<String>,
        val hiddenIds: Set<String>,
        val movedWishes: List<WishEntity>?,
    )

    private class SectionData(
        val section: ListSection,
        val settings: ListSettings,
        val wishes: List<WishEntity>,
    )
}

/**
 * Раздел после переноса карточки с [fromIndex] на [toIndex], с позициями как после
 * `swapMovedWishPositionWithPassedWishes`: каждая пройденная хотелка берёт позицию предыдущей,
 * перенесённая берёт позицию последней пройденной.
 */
internal fun List<WishEntity>.withMove(fromIndex: Int, toIndex: Int, passed: List<WishEntity>): List<WishEntity> {
    val moved = this[fromIndex]
    val newPositions = HashMap<String, Long>()
    var previousPosition = moved.position
    passed.forEach { wish ->
        newPositions[wish.id] = previousPosition
        previousPosition = wish.position
    }
    newPositions[moved.id] = previousPosition
    val reordered = toMutableList()
    reordered.add(toIndex, reordered.removeAt(fromIndex))
    return reordered.map { wish -> newPositions[wish.id]?.let { wish.copy(position = it) } ?: wish }
}

/** Поиск по названию и комментарию, без учёта регистра. Ссылки и ярлыки не входят. */
internal fun WishEntity.matches(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return title.contains(q, ignoreCase = true) || comment.contains(q, ignoreCase = true)
}
