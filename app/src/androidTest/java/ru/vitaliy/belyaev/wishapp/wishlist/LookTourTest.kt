package ru.vitaliy.belyaev.wishapp.wishlist

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import org.junit.Test
import ru.vitaliy.belyaev.wishapp.R
import ru.vitaliy.belyaev.wishapp.domain.model.UiLook
import ru.vitaliy.belyaev.wishapp.ui.AppActivityViewModel
import ru.vitaliy.belyaev.wishapp.ui.screens.look.LookCompareTags
import ru.vitaliy.belyaev.wishapp.ui.screens.settings.SettingsTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.wishlist.WishListTourTags

/**
 * UI-тест перехода: тур из «Показать подсказки» и окно сравнения видов из старых настроек.
 * Сам тур при первом открытии нового вида [WishListUiTest] закрывает, здесь его открывают из настроек.
 *
 *     TEST_CLASS=ru.vitaliy.belyaev.wishapp.wishlist.LookTourTest scripts/run_smoke_test.sh
 */
@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalComposeUiApi::class,
    ExperimentalMaterialApi::class,
)
internal class LookTourTest : WishListUiTest() {

    @Test
    fun showTipsWalksThroughEveryStep() {
        openShowTips()
        // Тур новой установки: плюс, перенос, меню, ярлыки и «Всё сохраняется само»
        listOf(
            R.string.tip_plus_text,
            R.string.tip_move_text,
            R.string.tip_more_text,
            R.string.tip_tags_text,
        ).forEachIndexed { index, text ->
            waitUntilExists(tourText(text))
            waitUntilExists(tourText(R.string.tour_counter, index + 1, STEPS))
            screenshot("tour_step_${index + 1}")
            click(hasTestTag(WishListTourTags.NEXT))
        }
        waitUntilExists(tourText(R.string.tip_save_text))
        // На последнем шаге «Пропустить» нет, а «Дальше» становится «Понятно»
        check(!exists(hasTestTag(WishListTourTags.SKIP)))
        click(hasTestTag(WishListTourTags.NEXT) and hasText(string(R.string.tour_got_it)))
        waitUntilGone(hasTestTag(WishListTourTags.CARD))
        // Список снова откликается
        click(addButton())
        dispatchBack()
    }

    @Test
    fun skipClosesTourAndBackDoesToo() {
        openShowTips()
        waitUntilExists(tourText(R.string.tip_plus_text))
        click(hasTestTag(WishListTourTags.SKIP))
        waitUntilGone(hasTestTag(WishListTourTags.CARD))

        openShowTips()
        waitUntilExists(tourText(R.string.tip_plus_text))
        dispatchBack()
        waitUntilGone(hasTestTag(WishListTourTags.CARD))
        waitUntilExists(tab(R.string.nav_tags))
    }

    @Test
    fun classicSettingsCompareSheetTriesNewLook() {
        val appViewModel = ViewModelProvider(rule.activity)[AppActivityViewModel::class.java]
        try {
            rule.runOnUiThread { appViewModel.onUiLookChosen(UiLook.OLD) }
            waitUntilGone(tab(R.string.nav_tags))
            click(hasContentDescription("Settings") and hasClickAction())
            click(hasTestTag(LookCompareTags.ROW))
            waitUntilExists(hasTestTag(LookCompareTags.SLIDER))
            waitUntilExists(hasText(string(R.string.look_dialog_title)))
            screenshot("compare_sheet")

            // «Пока оставить как есть» закрывает окно и остаётся в прежнем виде
            click(hasTestTag(LookCompareTags.KEEP))
            waitUntilGone(hasTestTag(LookCompareTags.SLIDER))
            waitUntilExists(hasText(string(R.string.snack_look_where)))

            click(hasTestTag(LookCompareTags.ROW))
            click(hasTestTag(LookCompareTags.TRY))
            waitUntilExists(tab(R.string.nav_tags))
        } finally {
            rule.runOnUiThread { appViewModel.onUiLookChosen(UiLook.NEW) }
        }
        waitUntilExists(tab(R.string.nav_tags))
    }

    private fun openShowTips() {
        openMenu()
        click(menuItem(R.string.settings))
        waitUntilExists(hasTestTag(SettingsTestTags.CONTENT))
        val row = hasText(string(R.string.settings_show_tips)) and hasClickAction()
        rule.onNode(hasTestTag(SettingsTestTags.CONTENT)).performScrollToNode(row)
        click(row)
        waitUntilExists(hasTestTag(WishListTourTags.CARD))
    }

    private fun tourText(@StringRes text: Int, vararg args: Any): SemanticsMatcher =
        hasAnyAncestor(hasTestTag(WishListTourTags.CARD)) and hasText(string(text, *args))

    private companion object {
        const val STEPS = 5
    }
}
