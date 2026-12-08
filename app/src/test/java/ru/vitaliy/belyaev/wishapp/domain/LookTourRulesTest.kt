package ru.vitaliy.belyaev.wishapp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.vitaliy.belyaev.wishapp.domain.model.LookTour
import ru.vitaliy.belyaev.wishapp.domain.model.UserKind
import ru.vitaliy.belyaev.wishapp.domain.model.autoLookTour
import ru.vitaliy.belyaev.wishapp.domain.use_case.isReviewRequestDue

/** Какой тур показать, кто «обновившийся» и когда просить оценку. */
class LookTourRulesTest {

    @Test
    fun installedOverOldVersionIsUpdated() {
        assertEquals(UserKind.UPDATED, UserKind.fromInstall(installedOverOldVersion = true))
        assertEquals(UserKind.NEW_INSTALL, UserKind.fromInstall(installedOverOldVersion = false))
    }

    @Test
    fun tourFollowsUserKind() {
        assertEquals(LookTour.UPDATE, autoLookTour(UserKind.UPDATED))
        assertEquals(LookTour.NEW_INSTALL, autoLookTour(UserKind.NEW_INSTALL))
    }

    @Test
    fun reviewIsDueOnEveryFifthAction() {
        assertFalse(isReviewRequestDue(positiveActions = 0, shownAt = 0))
        assertFalse(isReviewRequestDue(positiveActions = 4, shownAt = 0))
        assertTrue(isReviewRequestDue(positiveActions = 5, shownAt = 0))
        assertFalse(isReviewRequestDue(positiveActions = 5, shownAt = 5))
        assertFalse(isReviewRequestDue(positiveActions = 9, shownAt = 5))
        assertTrue(isReviewRequestDue(positiveActions = 10, shownAt = 5))
    }

    @Test
    fun reviewIsNotLostWhenCounterPassesTheMultiple() {
        // Пока ждали закрытия шторки, действий стало 6 и 7: запрос всё ещё нужен
        assertTrue(isReviewRequestDue(positiveActions = 7, shownAt = 0))
        assertTrue(isReviewRequestDue(positiveActions = 11, shownAt = 5))
        // После показа на 7 следующий только с 10
        assertFalse(isReviewRequestDue(positiveActions = 8, shownAt = 7))
        assertTrue(isReviewRequestDue(positiveActions = 10, shownAt = 7))
    }
}
