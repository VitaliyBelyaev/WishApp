package ru.vitaliy.belyaev.wishapp.ui

import android.content.Context
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import ru.vitaliy.belyaev.wishapp.data.repository.datastore.DataStoreRepository
import ru.vitaliy.belyaev.wishapp.domain.model.LookChangeSource
import ru.vitaliy.belyaev.wishapp.domain.model.LookTour
import ru.vitaliy.belyaev.wishapp.domain.model.LookTourAnswer
import ru.vitaliy.belyaev.wishapp.domain.model.LookTourRequest
import ru.vitaliy.belyaev.wishapp.domain.model.LookTourTrigger
import ru.vitaliy.belyaev.wishapp.domain.model.Theme
import ru.vitaliy.belyaev.wishapp.domain.model.UiLook
import ru.vitaliy.belyaev.wishapp.domain.model.UserKind
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.InAppUpdateDownloadedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.InAppUpdateRestartClickedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.InAppUpdateRestartDismissedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.NewLookEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.WishCreatedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.WishDetailedChangeWishCompletenessClickedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events.WishImagesViewerDeleteImageConfirmedEvent
import ru.vitaliy.belyaev.wishapp.domain.model.autoLookTour
import ru.vitaliy.belyaev.wishapp.domain.model.resolveUiLook
import ru.vitaliy.belyaev.wishapp.domain.model.storedValue
import ru.vitaliy.belyaev.wishapp.domain.repository.AnalyticsRepository
import ru.vitaliy.belyaev.wishapp.domain.use_case.AnalyticsSettings
import ru.vitaliy.belyaev.wishapp.domain.use_case.ReviewRequest
import ru.vitaliy.belyaev.wishapp.domain.use_case.ReviewTrigger
import ru.vitaliy.belyaev.wishapp.domain.use_case.ScreenTracking
import ru.vitaliy.belyaev.wishapp.domain.use_case.UpdateAnalyticsUserPropertiesUseCase
import ru.vitaliy.belyaev.wishapp.domain.use_case.isReviewRequestDue
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.WishEntity
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.isEmpty
import ru.vitaliy.belyaev.wishapp.shared.domain.repository.ImagesRepository
import ru.vitaliy.belyaev.wishapp.shared.domain.repository.WishesRepository
import ru.vitaliy.belyaev.wishapp.ui.core.snackbar.AppSnackMessage
import ru.vitaliy.belyaev.wishapp.ui.core.snackbar.SnackCarryOver
import ru.vitaliy.belyaev.wishapp.ui.core.viewmodel.BaseViewModel
import ru.vitaliy.belyaev.wishapp.utils.WISHLIST_PDF_DIR_NAME
import ru.vitaliy.belyaev.wishapp.utils.coroutines.DispatcherProvider
import timber.log.Timber

// Состояние уровня приложения для обоих видов: тема, вид, снэкбары, оценка, обновление из Google Play
@Suppress("TooManyFunctions")
@HiltViewModel
class AppActivityViewModel @Inject constructor(
    private val wishesRepository: WishesRepository,
    private val dataStoreRepository: DataStoreRepository,
    private val imagesRepository: ImagesRepository,
    tracking: ScreenTracking,
    private val dispatcherProvider: DispatcherProvider,
    private val updateAnalyticsUserProperties: UpdateAnalyticsUserPropertiesUseCase,
) : BaseViewModel() {

    private val analyticsRepository: AnalyticsRepository = tracking.analytics
    private val positiveActions = tracking.positiveActions

    // Запрос оценки с действием, после которого он понадобился: оно уходит параметром события
    private val _requestReviewFlow: MutableSharedFlow<ReviewRequest> = MutableSharedFlow(extraBufferCapacity = 13)
    val requestReviewFlow: SharedFlow<ReviewRequest> = _requestReviewFlow.asSharedFlow()

    // Что сейчас мешает запросу оценки: открытая шторка, снэкбар с отменой. Тур мешает сам, см. lookTour
    private val reviewBlockers = MutableStateFlow<Set<String>>(emptySet())

    // Тур из «Показать подсказки» и закрытый в этом запуске: закрытие пишется в DataStore не сразу,
    // и без флага тур открылся бы снова, пока запись не дошла
    private val requestedTour = MutableStateFlow<LookTourRequest?>(null)
    private val isTourClosed = MutableStateFlow(false)

    private val _lookTour = MutableStateFlow<LookTourRequest?>(null)

    /** Тур, который сейчас показывает список нового вида, или `null`. */
    val lookTour: StateFlow<LookTourRequest?> = _lookTour

    private val _selectedTheme: MutableStateFlow<Theme> = MutableStateFlow(Theme.SYSTEM)
    val selectedTheme: StateFlow<Theme> = _selectedTheme

    private val _showSnackOnMainFlow = Channel<AppSnackMessage>(capacity = Channel.BUFFERED)
    val showSnackOnMainFlow: Flow<AppSnackMessage> = _showSnackOnMainFlow.receiveAsFlow()

    /** Снэкбар, который был на экране при пересоздании активити: новый хост покажет его снова. */
    val snackCarryOver = SnackCarryOver()

    private val _uiLook: MutableStateFlow<UiLook?> = MutableStateFlow(null)

    /** Вид приложения, `null` пока не прочитан выбор пользователя: на это время держим сплэш. */
    val uiLook: StateFlow<UiLook?> = _uiLook

    private val _useWallpaperColors: MutableStateFlow<Boolean?> = MutableStateFlow(null)

    /** Настройка «Как обои» нового вида, `null` пока не прочитана: сплэш ждёт и её, чтобы не мелькнули другие цвета. */
    val useWallpaperColors: StateFlow<Boolean?> = _useWallpaperColors

    // Обновление из Google Play скачано и ждёт перезапуска: пока true, главный экран держит снэкбар
    // «Перезапустить». Сбрасывается, только когда человек сам закрыл снэкбар или перезапустил
    private val _isUpdateReadyToInstall = MutableStateFlow(false)
    val isUpdateReadyToInstall: StateFlow<Boolean> = _isUpdateReadyToInstall

    // Нажали «Перезапустить»: обновление ставит активити
    private val _completeUpdateFlow = Channel<Unit>(capacity = Channel.CONFLATED)
    val completeUpdateFlow: Flow<Unit> = _completeUpdateFlow.receiveAsFlow()

    private val countedNewWishIds: MutableSet<String> = mutableSetOf()

    private val _incomingShare = MutableStateFlow<IncomingShare?>(null)

    /**
     * «Поделиться» из другого приложения, которое ещё не открыло новую хотелку. Живёт здесь, а не
     * в активити: поворот экрана его не повторяет, а пока не выбран вид, оно ждёт.
     */
    val incomingShare: StateFlow<IncomingShare?> = _incomingShare

    fun onIncomingShare(share: IncomingShare) {
        _incomingShare.value = share
    }

    /** Забирает присланное один раз: второй вызов вернёт `null`. */
    fun consumeIncomingShare(): IncomingShare? = _incomingShare.getAndUpdate { null }

    init {
        launchSafe {
            try {
                // Выбор пользователя меняет вид сразу
                dataStoreRepository.uiLookChoiceFlow
                    .map(::resolveUiLook)
                    .distinctUntilChanged()
                    .collect {
                        FirebaseCrashlytics.getInstance().setCustomKey(CRASHLYTICS_KEY_UI_LOOK, it.storedValue)
                        _uiLook.value = it
                    }
            } finally {
                // Сплэш ждёт вид: при любом сбое показываем прежний, а не висим на сплэше
                if (_uiLook.value == null) _uiLook.value = UiLook.OLD
            }
        }

        launchSafe {
            try {
                dataStoreRepository.useWallpaperColorsFlow.collect { _useWallpaperColors.value = it }
            } finally {
                if (_useWallpaperColors.value == null) _useWallpaperColors.value = false
            }
        }

        launchSafe {
            dataStoreRepository
                .selectedThemeFlow
                .collect {
                    _selectedTheme.value = it
                }
        }

        launchSafe(dispatcherProvider.io()) {
            // Вид ждём: свойства без него записали бы ui_look по умолчанию поверх настоящего
            combine(
                dataStoreRepository.selectedThemeFlow,
                dataStoreRepository.isBackupWasCreated,
                dataStoreRepository.useWallpaperColorsFlow,
                dataStoreRepository.listLayoutFlow,
                combine(_uiLook.filterNotNull(), dataStoreRepository.userKindFlow, ::Pair),
            ) { theme, isBackupCreated, useWallpaperColors, listLayout, (look, userKind) ->
                AnalyticsSettings(
                    theme = theme,
                    isBackupCreated = isBackupCreated,
                    uiLook = look,
                    useWallpaperColors = useWallpaperColors,
                    listLayout = listLayout,
                    userKind = userKind,
                )
            }
                .distinctUntilChanged()
                .collectLatest { updateAnalyticsUserProperties(it) }
        }

        launchSafe {
            // Запрос ждёт, пока закроются шторки, тур и снэкбар с отменой, и ещё немного после:
            // окно Google Play поверх только что закрытой шторки выглядит случайным
            combine(
                dataStoreRepository.positiveActionsCountFlow,
                dataStoreRepository.reviewRequestShownCountFlow,
                reviewBlockers,
                _lookTour,
            ) { positiveActionsCount, shownAt, blockers, tour ->
                positiveActionsCount.takeIf { isReviewRequestDue(it, shownAt) && blockers.isEmpty() && tour == null }
            }
                .distinctUntilChanged()
                .collectLatest { positiveActionsCount ->
                    if (positiveActionsCount == null) return@collectLatest
                    delay(REVIEW_REQUEST_DELAY_MILLIS)
                    _requestReviewFlow.emit(ReviewRequest(positiveActions.lastTrigger, positiveActionsCount))
                    dataStoreRepository.updateReviewRequestShownCount(positiveActionsCount)
                }
        }

        launchSafe {
            combine(
                _uiLook,
                dataStoreRepository.isLookTourDoneFlow,
                dataStoreRepository.userKindFlow,
                requestedTour,
                isTourClosed,
            ) { look, isDone, kind, requested, isClosed ->
                when {
                    look != UiLook.NEW || isClosed -> null
                    requested != null -> requested
                    isDone -> null
                    else -> UserKind.fromValue(kind)?.let {
                        LookTourRequest(autoLookTour(it), LookTourTrigger.AUTO)
                    }
                }
            }
                .distinctUntilChanged()
                .collect { _lookTour.value = it }
        }
    }

    fun onWishScreenExit(wishId: String, isNewWish: Boolean) {
        // Повторный «назад» во время анимации выхода не должен считаться вторым действием
        val isFirstExitOfNewWish = isNewWish && countedNewWishIds.add(wishId)
        launchSafe(dispatcherProvider.io()) {
            val wish: WishEntity = wishesRepository.getWishByIdOrNull(wishId) ?: return@launchSafe
            if (wish.isEmpty()) {
                wishesRepository.deleteWishesByIds(listOf(wishId))
                return@launchSafe
            }

            if (isFirstExitOfNewWish) {
                analyticsRepository.trackEvent(
                    WishCreatedEvent(
                        source = WishCreatedEvent.SOURCE_WISH_SCREEN,
                        hasTitle = wish.title.isNotBlank(),
                        linksCount = wish.links.size,
                        imagesCount = wish.images.size,
                        hasComment = wish.comment.isNotBlank(),
                        tagsCount = wish.tags.size,
                    ),
                )
                positiveActions.record(ReviewTrigger.WISH_CREATED)
            }
        }
    }

    /** Убирает пустые желания, когда WishDetailed закрылся без обычного выхода с экрана. */
    fun deleteEmptyWishes(): Job {
        return launchSafe(dispatcherProvider.io()) {
            val emptyWishIds = wishesRepository
                .getAllWishes(isCompleted = false)
                .filter { it.isEmpty() }
                .map { it.id }
            if (emptyWishIds.isNotEmpty()) {
                wishesRepository.deleteWishesByIds(emptyWishIds)
            }
        }
    }

    fun onDeleteWishConfirmed(wishId: String) {
        launchSafe {
            wishesRepository.deleteWishesByIds(listOf(wishId))
        }
    }

    fun onDeleteWishImageConfirmed(wishImageId: String) {
        analyticsRepository.trackEvent(WishImagesViewerDeleteImageConfirmedEvent)
        launchSafe {
            imagesRepository.deleteImageById(wishImageId)
        }
    }

    fun onCompleteWishButtonClicked(wishId: String, oldIsCompleted: Boolean) {
        analyticsRepository.trackEvent(WishDetailedChangeWishCompletenessClickedEvent)
        launchSafe {
            wishesRepository.updateWishIsCompleted(!oldIsCompleted, wishId)
            if (!oldIsCompleted) {
                positiveActions.record(ReviewTrigger.CAME_TRUE)
            }
        }
    }

    // Состояние во ViewModel, а не в активити: поворот и возврат из фона снэкбар не возвращают,
    // если его уже закрыли
    private var updateDownloadedReported = false

    fun onUpdateDownloaded() {
        if (updateDownloadedReported) return
        updateDownloadedReported = true
        analyticsRepository.trackEvent(InAppUpdateDownloadedEvent)
        _isUpdateReadyToInstall.value = true
    }

    fun onUpdateDownloadStarted(message: String) {
        showSnackMessageOnMain(message)
    }

    fun onUpdateSnackbarDismissed() {
        analyticsRepository.trackEvent(InAppUpdateRestartDismissedEvent)
        _isUpdateReadyToInstall.value = false
    }

    fun onRestartForUpdateClicked() {
        analyticsRepository.trackEvent(InAppUpdateRestartClickedEvent)
        _isUpdateReadyToInstall.value = false
        _completeUpdateFlow.trySend(Unit)
    }

    fun showSnackMessageOnMain(message: String) {
        showSnack(AppSnackMessage(text = message))
    }

    fun showSnack(message: AppSnackMessage) {
        launchSafe(Dispatchers.Main) {
            val result = _showSnackOnMainFlow.trySend(message)
            if (!result.isSuccess) {
                val throwable =
                    result.exceptionOrNull() ?: IllegalStateException("Unknown send message on main exception")
                FirebaseCrashlytics.getInstance().recordException(throwable)
                Timber.e(
                    throwable,
                    "Failed to send message on main ${message.text}",
                )
            }
        }
    }

    fun onCreateWithoutSavedInstanceState(context: Context) {
        launchSafe(dispatcherProvider.io()) {
            clearPdfFilesForShare(context)
        }
    }

    private fun clearPdfFilesForShare(context: Context) {
        val pdfDir = File(context.filesDir, WISHLIST_PDF_DIR_NAME)
        if (pdfDir.exists()) {
            pdfDir.listFiles()?.forEach {
                it.delete()
            }
        }
    }

    /** Пользователь выбрал вид: в настройках, в туре или в окне сравнения старых настроек. */
    fun onUiLookChosen(uiLook: UiLook, source: LookChangeSource = LookChangeSource.SETTINGS) {
        val from = _uiLook.value
        if (from != null && from != uiLook) {
            analyticsRepository.trackEvent(
                NewLookEvent(
                    name = "Look Changed",
                    params = mapOf("from" to from.storedValue, "to" to uiLook.storedValue, "source" to source.value),
                ),
            )
        }
        launchSafe { dataStoreRepository.updateUiLookChoice(uiLook) }
    }

    /**
     * Активити сообщает, ставили ли приложение поверх старой версии. Признак пишется один раз, при
     * первом запуске, и больше не меняется: по нему выбирается тур.
     */
    fun onInstallInfo(isInstalledOverOldVersion: Boolean) {
        launchSafe { dataStoreRepository.setUserKindIfAbsent(UserKind.fromInstall(isInstalledOverOldVersion).value) }
    }

    /** Шторка, тур или снэкбар с отменой открылись ([blocked]) или закрылись: запрос оценки их ждёт. */
    fun setReviewBlocked(key: String, blocked: Boolean) {
        reviewBlockers.update { if (blocked) it + key else it - key }
    }

    /** Окно сравнения видов из старых настроек. */
    fun onCompareSheetOpened() {
        analyticsRepository.trackEvent(NewLookEvent("Compare Sheet - Opened"))
    }

    /** Окно сравнения закрыли без перехода: кнопкой «Пока оставить как есть» или смахнули. */
    fun onCompareSheetClosed(byButton: Boolean) {
        analyticsRepository.trackEvent(
            NewLookEvent(name = "Compare Sheet - Closed", params = mapOf("via" to if (byButton) "keep" else "dismiss")),
        )
    }

    /**
     * Только для отладки: тур снова покажется сам, как при первом открытии нового вида. `user_kind`
     * не сбрасывается, в отладочной сборке это почти всегда `updated`, то есть тур обновления.
     */
    fun onDebugRepeatLookTour() {
        isTourClosed.value = false
        requestedTour.value = null
        launchSafe { dataStoreRepository.updateLookTourDone(false) }
    }

    /** «Показать подсказки» в настройках: тур для новой установки, сколько бы раз его ни видели. */
    fun onShowTipsClicked() {
        analyticsRepository.trackEvent(NewLookEvent("Settings Screen - Show Tips Clicked"))
        isTourClosed.value = false
        requestedTour.value = LookTourRequest(LookTour.NEW_INSTALL, LookTourTrigger.SETTINGS)
    }

    fun onLookTourStarted(request: LookTourRequest) {
        analyticsRepository.trackEvent(
            NewLookEvent(
                name = "Look Tour - Started",
                params = mapOf("tour" to request.tour.value, "trigger" to request.trigger.value),
            ),
        )
    }

    /** Показан шаг тура. [viaSkip] — к шагу про возврат пришли «Пропустить», а не «Дальше». */
    fun onLookTourStepShown(
        request: LookTourRequest,
        step: String,
        index: Int,
        isReturnStep: Boolean,
        viaSkip: Boolean,
    ) {
        analyticsRepository.trackEvent(
            NewLookEvent(
                name = "Look Tour - Step Shown",
                params = mapOf("tour" to request.tour.value, "step" to step, "index" to index),
            ),
        )
        if (isReturnStep) {
            analyticsRepository.trackEvent(
                NewLookEvent(
                    name = "Look Tour - Return Step Shown",
                    params = mapOf("via" to if (viaSkip) "skip" else "next"),
                ),
            )
        }
    }

    fun onLookTourSkipped(request: LookTourRequest, step: String) {
        analyticsRepository.trackEvent(
            NewLookEvent(name = "Look Tour - Skipped", params = mapOf("tour" to request.tour.value, "step" to step)),
        )
    }

    /**
     * Тур закончился. Сам он больше не откроется. «Вернуть прежний» сразу переключает вид, а
     * [returnMessage] показывает уже прежний вид.
     */
    fun onLookTourFinished(request: LookTourRequest, answer: LookTourAnswer, returnMessage: String) {
        analyticsRepository.trackEvent(
            NewLookEvent(
                name = "Look Tour - Finished",
                params = mapOf("tour" to request.tour.value, "answer" to answer.value),
            ),
        )
        isTourClosed.value = true
        requestedTour.value = null
        launchSafe { dataStoreRepository.updateLookTourDone(true) }
        if (answer == LookTourAnswer.RETURN) {
            onUiLookChosen(UiLook.OLD, LookChangeSource.TOUR)
            // Сообщение ловит снэкбар того вида, что на экране. Ждём прежний вид и его список:
            // иначе сообщение заберёт уходящий новый вид, и его никто не увидит
            launchSafe {
                _uiLook.first { it == UiLook.OLD }
                delay(LOOK_SWITCH_SETTLE_MILLIS)
                showSnackMessageOnMain(returnMessage)
            }
        }
    }

    private companion object {
        const val CRASHLYTICS_KEY_UI_LOOK = "ui_look"

        const val REVIEW_REQUEST_DELAY_MILLIS = 800L

        const val LOOK_SWITCH_SETTLE_MILLIS = 500L
    }
}
