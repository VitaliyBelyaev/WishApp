package ru.vitaliy.belyaev.wishapp.domain.use_case

import javax.inject.Inject
import javax.inject.Singleton
import ru.vitaliy.belyaev.wishapp.data.repository.datastore.DataStoreRepository
import ru.vitaliy.belyaev.wishapp.domain.repository.AnalyticsRepository

/** Что дало положительное действие, после которого попросили оценку: `trigger` у `InApp Review Requested`. */
enum class ReviewTrigger(val value: String) {
    WISH_CREATED("wish_created"),
    CAME_TRUE("came_true"),
    BULK_CAME_TRUE("bulk_came_true"),
    TAG_CREATED("tag_created"),
    SHARE("share"),
}

/**
 * Запрос оценки: что его вызвало и на каком по счёту положительном действии. Число нужно, чтобы
 * видеть, как часто запрос ждал закрытия шторки или тура: тогда оно не кратно пяти.
 */
data class ReviewRequest(val trigger: ReviewTrigger?, val positiveActions: Int)

/** Каждое какое действие просит оценку. */
const val REVIEW_REQUEST_EVERY = 5

/**
 * Пора ли просить оценку. [shownAt] — счётчик действий, при котором просили в прошлый раз.
 * Запрос не теряется, если счётчик ушёл дальше кратного, пока ждали закрытия шторки или тура:
 * при 11 действиях и прошлом запросе на 5 он всё ещё нужен.
 */
fun isReviewRequestDue(positiveActions: Int, shownAt: Int): Boolean =
    positiveActions >= REVIEW_REQUEST_EVERY &&
        positiveActions / REVIEW_REQUEST_EVERY > shownAt / REVIEW_REQUEST_EVERY

/**
 * Счётчик положительных действий для запроса оценки, общий для обоих видов. Счётчики в DataStore
 * те же, что раньше, поэтому сбрасывать ничего не нужно. Последнее действие держим в памяти: оно
 * уходит параметром в событие запроса. После перезапуска его нет, тогда параметра не будет.
 */
@Singleton
class PositiveActionRecorder @Inject constructor(private val dataStoreRepository: DataStoreRepository) {

    @Volatile
    var lastTrigger: ReviewTrigger? = null
        private set

    suspend fun record(trigger: ReviewTrigger) {
        lastTrigger = trigger
        dataStoreRepository.incrementPositiveActionsCount()
    }
}

/** Аналитика и счётчик действий одной зависимостью: у ViewModel экранов не больше шести параметров. */
class ScreenTracking @Inject constructor(
    val analytics: AnalyticsRepository,
    val positiveActions: PositiveActionRecorder,
)
