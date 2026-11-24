package ru.vitaliy.belyaev.wishapp.testing

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.lifecycle.ViewModelProvider
import ru.vitaliy.belyaev.wishapp.domain.model.LookTour
import ru.vitaliy.belyaev.wishapp.domain.model.LookTourAnswer
import ru.vitaliy.belyaev.wishapp.domain.model.LookTourRequest
import ru.vitaliy.belyaev.wishapp.domain.model.LookTourTrigger
import ru.vitaliy.belyaev.wishapp.domain.model.UiLook
import ru.vitaliy.belyaev.wishapp.ui.AppActivity
import ru.vitaliy.belyaev.wishapp.ui.AppActivityViewModel

/**
 * Закрывает тур нового вида: иначе тур закрыл бы список в каждом тесте.
 * Тур в этом запуске больше не откроется сам, только из «Показать подсказки».
 */
fun AppActivityViewModel.closeLookTour() = onLookTourFinished(
    request = LookTourRequest(LookTour.NEW_INSTALL, LookTourTrigger.AUTO),
    answer = LookTourAnswer.NONE,
    returnMessage = "",
)

/**
 * Включает классический вид: по умолчанию открывается новый, а smoke-тест и снимки для магазина
 * проходят по прежнему. Ждёт, пока вид сменится.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class, ExperimentalMaterialApi::class)
internal fun AndroidComposeTestRule<*, AppActivity>.openClassicLook() {
    val appViewModel = ViewModelProvider(activity)[AppActivityViewModel::class.java]
    runOnUiThread {
        appViewModel.closeLookTour()
        appViewModel.onUiLookChosen(UiLook.OLD)
    }
    waitUntil(LOOK_SWITCH_TIMEOUT_MILLIS) { appViewModel.uiLook.value == UiLook.OLD }
    waitForIdle()
}

private const val LOOK_SWITCH_TIMEOUT_MILLIS = 5_000L
