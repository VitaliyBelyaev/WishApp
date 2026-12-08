package ru.vitaliy.belyaev.wishapp.ui.screens.newwish

import android.content.Context
import android.net.Uri
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.Collator
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import ru.vitaliy.belyaev.wishapp.data.image.PickedImageReader
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.ErrorKind
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.ErrorScreen
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.NewLookEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.TagCreatedSource
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.WishCreatedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.errorShownEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.tagCreatedEvent
import ru.vitaliy.belyaev.wishapp.domain.repository.AnalyticsRepository
import ru.vitaliy.belyaev.wishapp.domain.use_case.PositiveActionRecorder
import ru.vitaliy.belyaev.wishapp.domain.use_case.ReviewTrigger
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.NewWish
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.TagEntity
import ru.vitaliy.belyaev.wishapp.shared.domain.repository.TagsRepository
import ru.vitaliy.belyaev.wishapp.shared.domain.repository.WishesRepository
import ru.vitaliy.belyaev.wishapp.ui.IncomingShare
import ru.vitaliy.belyaev.wishapp.ui.core.viewmodel.BaseViewModel
import ru.vitaliy.belyaev.wishapp.utils.coroutines.DispatcherProvider

sealed interface NewWishEvent {
    /** Хотелка записана. [keepOpen]: создана галочкой клавиатуры, панель ждёт следующую. */
    data class Created(val keepOpen: Boolean) : NewWishEvent

    /** Шторку закрыли без галочки, черновик можно вернуть. */
    data object NotCreated : NewWishEvent

    /** Ни одно из выбранных фото не прочиталось. */
    data object ImagesFailed : NewWishEvent

    /** Из другого приложения прислали больше фото, чем влезло, или часть не прочиталась. */
    data class ImagesPartlyAdded(val added: Int, val sent: Int) : NewWishEvent
}

/** Всё, что человек делает в шторке и в выборе ярлыков. */
sealed interface NewWishAction {
    data class TitleChanged(val value: String) : NewWishAction
    data object CommentOpened : NewWishAction
    data class CommentChanged(val value: String) : NewWishAction
    data object LinkFieldOpened : NewWishAction
    data class LinkInputChanged(val value: String) : NewWishAction

    /** Enter в поле ссылки: ссылка уходит в чипы, ошибка видна сразу. */
    data object LinkInputDone : NewWishAction

    /** Чип «Вставить ссылку» или кнопка «Вставить»: текст буфера прочитан по нажатию. */
    data class Pasted(val text: String?) : NewWishAction
    data class LinkRemoved(val link: String) : NewWishAction
    data class ImagesPicked(val uris: List<Uri>) : NewWishAction
    data class ImageRemoved(val imageId: String) : NewWishAction
    data class TagToggled(val tagId: String) : NewWishAction
    data class TagCreated(val title: String) : NewWishAction
    data object Cleared : NewWishAction

    /** Кнопка-галочка создаёт и закрывает. Галочка клавиатуры в названии создаёт и ждёт следующую. */
    data class Create(val keepOpen: Boolean) : NewWishAction

    /** Свайп вниз, нажатие мимо или «назад»: хотелка не создаётся, черновик остаётся. */
    data object Dismissed : NewWishAction
}

/**
 * Шторка новой хотелки. Черновик живёт, пока жив список, то есть до перезапуска: закрытая без
 * галочки шторка открывается с ним снова. Хотелка пишется в базу одним разом по галочке, на экране или на клавиатуре.
 */
@HiltViewModel
class NewWishViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val wishesRepository: WishesRepository,
    private val tagsRepository: TagsRepository,
    private val dispatcherProvider: DispatcherProvider,
    private val analyticsRepository: AnalyticsRepository,
    private val positiveActions: PositiveActionRecorder,
) : BaseViewModel() {

    private val _draft = MutableStateFlow(NewWishDraft())
    val draft: StateFlow<NewWishDraft> = _draft.asStateFlow()

    private val _isOpen = MutableStateFlow(false)
    val isOpen: StateFlow<Boolean> = _isOpen.asStateFlow()

    /** Все ярлыки по алфавиту с учётом языка, как в шторке ярлыков. */
    val tags: StateFlow<List<TagEntity>> = tagsRepository.observeAllTags()
        .map { tags ->
            val collator = Collator.getInstance()
            tags.sortedWith { a, b -> collator.compare(a.title, b.title) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val eventChannel = Channel<NewWishEvent>(Channel.BUFFERED)
    val events: Flow<NewWishEvent> = eventChannel.receiveAsFlow()

    /** Ярлык фильтра, в котором открыта шторка: с него начинается и следующий черновик. */
    private var contextTagId: String? = null
    private var isCreating = false

    /** Откуда открыта шторка сейчас: для аналитики. */
    private var source = QuickAddSource.PLUS

    /** Плюс в доке, плюс пустого раздела или «Создать» из поиска с запросом в названии. */
    fun open(contextTagId: String?, title: String?, source: QuickAddSource) {
        this.contextTagId = contextTagId
        this.source = source
        _draft.update { it.openedIn(contextTagId, title) }
        _isOpen.value = true
        trackOpened(source)
    }

    private fun trackOpened(source: QuickAddSource, extra: Map<String, Any> = emptyMap()) {
        analyticsRepository.trackEvent(
            NewLookEvent(
                name = "Quick Add - Opened",
                params = mapOf("source" to source.value, "tag_preselected" to (contextTagId != null)) + extra,
            ),
        )
    }

    /**
     * «Поделиться» из другого приложения. Картинки читаем сразу, доступ к ним временный.
     *
     * - Шторка закрыта: открываем её с присланным, оно заменяет прежний черновик, человек пришёл
     *   с новой вещью.
     * - Шторка открыта: человек ушёл за ссылкой или фото и поделился ими, присланное дополняет
     *   черновик (см. [NewWishDraft.withShared]).
     *
     * Ничего не прочиталось и текста нет: шторка не меняется, только снэкбар.
     */
    fun openShared(contextTagId: String?, share: IncomingShare) {
        val intoOpen = _isOpen.value
        launchSafe {
            val free = if (intoOpen) MAX_DRAFT_IMAGES - _draft.value.images.size else MAX_DRAFT_IMAGES
            val images = readImages(share.imageUris.take(free.coerceAtLeast(0)))
            val text = share.text
            val sent = share.imageUris.size
            if (text == null && images.isEmpty()) {
                trackImagesFailed()
                eventChannel.send(NewWishEvent.ImagesFailed)
                return@launchSafe
            }
            if (intoOpen) {
                _draft.update { it.withShared(text, images) }
            } else {
                this@NewWishViewModel.contextTagId = contextTagId
                _draft.value = NewWishDraft.fresh(contextTagId).copy(
                    title = text?.title.orEmpty(),
                    comment = text?.comment?.takeIf { it.isNotBlank() },
                    links = text?.links.orEmpty(),
                    images = images,
                    isShared = true,
                )
                _isOpen.value = true
                source = QuickAddSource.SHARE_IN
            }
            trackOpened(
                source = QuickAddSource.SHARE_IN,
                extra = mapOf(
                    "has_text" to (text != null),
                    "images_sent" to sent,
                    "images_added" to images.size,
                    "into_open" to intoOpen,
                ),
            )
            when {
                sent == 0 -> Unit
                images.isEmpty() -> {
                    trackImagesFailed()
                    eventChannel.send(NewWishEvent.ImagesFailed)
                }
                images.size < sent -> eventChannel.send(NewWishEvent.ImagesPartlyAdded(images.size, sent))
            }
        }
    }

    /** «Вернуться» в снэкбаре «Хотелка не создана». */
    fun onReturnToDraft() {
        analyticsRepository.trackEvent(NewLookEvent("Quick Add - Draft Returned"))
        open(contextTagId, title = null, source = QuickAddSource.RETURN_TO_DRAFT)
    }

    fun onAction(action: NewWishAction) {
        when (action) {
            is NewWishAction.Pasted -> onPasted(action.text)
            is NewWishAction.ImagesPicked -> onImagesPicked(action.uris)
            is NewWishAction.TagCreated -> onTagCreated(action.title)
            NewWishAction.Cleared -> _draft.value = NewWishDraft.fresh(contextTagId)
            is NewWishAction.Create -> onCreate(action.keepOpen)
            NewWishAction.Dismissed -> onDismissed()
            else -> _draft.update { it.edited(action) }
        }
    }

    private fun onPasted(text: String?) {
        analyticsRepository.trackEvent(NewLookEvent("Quick Add - Paste Link Clicked"))
        if (text.isNullOrBlank()) return
        _draft.update { draft ->
            draft.withPastedLinks(text) ?: draft.copy(linkInput = text.trim(), isLinkInvalid = true)
        }
    }

    private fun onImagesPicked(uris: List<Uri>) {
        val free = MAX_DRAFT_IMAGES - _draft.value.images.size
        if (uris.isEmpty() || free <= 0) return
        launchSafe {
            val images = readImages(uris.take(free))
            if (images.isEmpty()) {
                trackImagesFailed()
                eventChannel.send(NewWishEvent.ImagesFailed)
            } else {
                _draft.update { it.copy(images = (it.images + images).take(MAX_DRAFT_IMAGES)) }
            }
        }
    }

    /** Оригиналы обрабатываем по одному, чтобы не держать их в памяти все сразу. Нечитаемые пропускаем. */
    private suspend fun readImages(uris: List<Uri>): List<DraftImage> = withContext(dispatcherProvider.io()) {
        uris.mapNotNull { uri ->
            runCatching { PickedImageReader.read(uri, context.contentResolver) }.getOrNull()
                ?.let { DraftImage(UUID.randomUUID().toString(), it) }
        }
    }

    /** «Создать «…»»: такой же ярлык второй раз не создаётся, а выбирается. */
    private fun onTagCreated(title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        analyticsRepository.trackEvent(tagCreatedEvent(TagCreatedSource.NEW_WISH))
        launchSafe {
            positiveActions.record(ReviewTrigger.TAG_CREATED)
            val tagId = tagsRepository.insertTag(trimmed)
            _draft.update { draft -> if (tagId in draft.tagIds) draft else draft.copy(tagIds = draft.tagIds + tagId) }
        }
    }

    private fun onDismissed() {
        if (!_isOpen.value) return
        _isOpen.value = false
        val hasDraft = _draft.value.isClearable
        val name = if (hasDraft) "Quick Add - Closed With Draft" else "Quick Add - Closed Empty"
        analyticsRepository.trackEvent(NewLookEvent(name = name, params = mapOf("source" to source.value)))
        if (hasDraft) eventChannel.trySend(NewWishEvent.NotCreated)
    }

    private fun trackImagesFailed() {
        analyticsRepository.trackEvent(errorShownEvent(ErrorKind.IMAGE_ADD, ErrorScreen.NEW_WISH))
    }

    private fun onCreate(keepOpen: Boolean) {
        // Текст, оставленный в поле ссылки, тоже сохраняется, даже если он не похож на ссылку
        val draft = _draft.value.withLinkInputSaved()
        if (!isCreating && draft.canCreate) create(draft, keepOpen)
    }

    private fun create(draft: NewWishDraft, keepOpen: Boolean) {
        isCreating = true
        launchSafe {
            try {
                wishesRepository.createWish(draft.toNewWish())
                trackCreated(draft, keepOpen)
                positiveActions.record(ReviewTrigger.WISH_CREATED)
                _draft.value = NewWishDraft.fresh(contextTagId)
                if (!keepOpen) _isOpen.value = false
                eventChannel.send(NewWishEvent.Created(keepOpen))
            } finally {
                isCreating = false
            }
        }
    }

    private fun trackCreated(draft: NewWishDraft, keepOpen: Boolean) {
        analyticsRepository.trackEvent(
            WishCreatedEvent(
                source = source.value,
                hasTitle = draft.title.isNotBlank(),
                linksCount = draft.links.size,
                imagesCount = draft.images.size,
                hasComment = !draft.comment.isNullOrBlank(),
                tagsCount = draft.tagIds.size,
                keepOpen = keepOpen,
                tagPreselected = draft.presetTagId != null,
            ),
        )
    }

    private fun NewWishDraft.toNewWish() = NewWish(
        title = title.trim(),
        comment = comment.orEmpty().trim(),
        links = links,
        tagIds = tagIds,
        images = images.map { it.data },
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
