package ru.vitaliy.belyaev.wishapp.screenshots

import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.google.firebase.Firebase
import com.google.firebase.analytics.analytics
import com.google.firebase.crashlytics.crashlytics
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import ru.vitaliy.belyaev.wishapp.R
import ru.vitaliy.belyaev.wishapp.data.repository.analytics.AmplitudeWrapper
import ru.vitaliy.belyaev.wishapp.domain.model.UiLook
import ru.vitaliy.belyaev.wishapp.shared.data.WishAppSdk
import ru.vitaliy.belyaev.wishapp.shared.data.database.DatabaseDriverFactory
import ru.vitaliy.belyaev.wishapp.testing.closeLookTour
import ru.vitaliy.belyaev.wishapp.ui.AppActivity
import ru.vitaliy.belyaev.wishapp.ui.AppActivityViewModel
import ru.vitaliy.belyaev.wishapp.ui.screens.about.AboutTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.about.LicensesTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.newwish.NewWishTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.photos.PhotoViewerTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.settings.SettingsTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.wish.WishScreenTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.wishlist.WishListTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.wishlist.WishListTourTags

/**
 * Снимает скриншоты экранов нового вида на демо-данных: для `docs/screenshots` и для страницы
 * в Google Play. Запускается через `LOOK=new scripts/take_screenshots.sh`, снимки ложатся
 * в `docs/screenshots/<устройство>/new-<locale>-<theme>`. Прежний вид снимает [ScreenshotsTest].
 *
 * Тест стирает базу приложения, поэтому без аргумента `-e screenshots true` он пропускается.
 */
@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalComposeUiApi::class,
    ExperimentalMaterialApi::class,
)
internal class NewLookScreenshotsTest {

    val rule = createAndroidComposeRule<AppActivity>()

    private val targetContext: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private val demoData = DemoData(language = InstrumentationRegistry.getArguments().getString("locale").orEmpty())

    /** Заполняет базу до запуска активности: иначе сетка удержит позицию на старых элементах. */
    private val screenshotsModeRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                assumeTrue(
                    "Запускайте через LOOK=new scripts/take_screenshots.sh",
                    InstrumentationRegistry.getArguments().getString("screenshots") == "true",
                )
                Firebase.analytics.setAnalyticsCollectionEnabled(false)
                Firebase.crashlytics.isCrashlyticsCollectionEnabled = false
                AmplitudeWrapper.amplitude?.configuration?.optOut = true
                val repository = WishAppSdk(DatabaseDriverFactory(targetContext)).getDatabaseRepository()
                runBlocking { demoData.seed(repository) }
                base.evaluate()
            }
        }
    }

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(screenshotsModeRule).around(rule)

    private val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /**
     * Новый вид без тура, карточками и в «Моём порядке». Вид списка и сортировка хранятся в DataStore
     * и переживают тест, поэтому возвращаем их каждый раз.
     */
    @Before
    fun openNewLook() {
        rule.runOnUiThread {
            rule.activity.getSystemService(ClipboardManager::class.java).clearPrimaryClip()
            val appViewModel = ViewModelProvider(rule.activity)[AppActivityViewModel::class.java]
            appViewModel.closeLookTour()
            appViewModel.onUiLookChosen(UiLook.NEW)
        }
        waitFor(wish(demoData.firstWishTitle))
        openMenu()
        if (exists(
                menuItem(R.string.menu_show_cards),
            )
        ) {
            click(menuItem(R.string.menu_show_cards))
        } else {
            device.pressBack()
        }
        waitUntilGone(menuItem(R.string.settings))
        if (exists(hasTestTag(WishListTestTags.SORT_DOT))) chooseSort(R.string.sort_my_order)
        waitFor(wish(demoData.firstWishTitle))
    }

    @Test
    fun wishList() {
        shot("01_wish_list")

        openMenu()
        shot("02_menu")
        click(menuItem(R.string.menu_sort))
        waitFor(sortRow(R.string.sort_my_order))
        shot("03_sort_sheet")
        device.pressBack()
        waitUntilGone(sortRow(R.string.sort_my_order))

        openMenu()
        click(menuItem(R.string.menu_show_list))
        waitFor(wish(demoData.firstWishTitle))
        shot("04_wish_list_rows")
        openMenu()
        click(menuItem(R.string.menu_show_cards))
    }

    @Test
    fun tagsDoneAndSearch() {
        click(tab(R.string.nav_tags))
        waitFor(tagRow(demoData.firstTagTitle))
        shot("05_tags_sheet")
        click(tagRow(demoData.firstTagTitle))
        waitFor(heading(demoData.firstTagTitle))
        shot("06_wish_list_by_tag")
        device.pressBack()
        waitFor(heading(string(R.string.nav_wishes)))

        click(tab(R.string.nav_done))
        waitFor(heading(string(R.string.nav_done)))
        shot("07_wish_list_done")
        device.pressBack()
        waitFor(heading(string(R.string.nav_wishes)))

        click(hasContentDescription(string(R.string.cd_search)))
        waitFor(hasSetTextAction())
        rule.onNode(hasSetTextAction()).performTextInput(demoData.firstWishTitle.take(SEARCH_LENGTH))
        shotWithKeyboard("08_search")
    }

    @Test
    fun selectionAndShare() {
        rule.onNode(wish(demoData.firstWishTitle)).performTouchInput { longClick() }
        waitFor(hasTestTag(WishListTestTags.SELECTION_COUNT))
        shot("09_selection")
        device.pressBack()
        waitUntilGone(hasTestTag(WishListTestTags.SELECTION_COUNT))

        openMenu()
        click(menuItem(R.string.menu_share))
        waitFor(hasTestTag(WishListTestTags.SHARE_MENU))
        shot("10_share_menu")
    }

    @Test
    fun newWishSheet() {
        click(hasContentDescription(string(R.string.cd_add_wish)) and hasClickAction())
        waitFor(hasTestTag(NewWishTestTags.TITLE))
        rule.onNode(hasTestTag(NewWishTestTags.TITLE)).performTextInput(demoData.newWishTitle)
        shotWithKeyboard("11_new_wish")
    }

    @Test
    fun wishAndPhotos() {
        click(wish(demoData.firstWishTitle))
        waitFor(hasTestTag(WishScreenTestTags.PHOTO))
        shot("12_wish")

        click(hasTestTag(WishScreenTestTags.PHOTO))
        waitFor(hasTestTag(PhotoViewerTestTags.COUNTER))
        shot("13_photo_viewer")
    }

    @Test
    fun settingsScreens() {
        openMenu()
        click(menuItem(R.string.settings))
        waitFor(hasTestTag(SettingsTestTags.CONTENT))
        waitFor(isSelectable() and hasText(string(R.string.theme_auto)))
        shot("14_settings")

        click(settingsRow(R.string.tags_manage_title))
        waitFor(heading(string(R.string.tags_manage_title)))
        shot("15_tags_manage")
        device.pressBack()
        waitFor(hasTestTag(SettingsTestTags.CONTENT))

        click(settingsRow(R.string.backup_title))
        waitFor(hasText(string(R.string.backup_in_drive)))
        shot("16_backup")
        device.pressBack()
        waitFor(hasTestTag(SettingsTestTags.CONTENT))

        val about = settingsRow(R.string.about_app)
        rule.onNode(hasTestTag(SettingsTestTags.CONTENT)).performScrollToNode(about)
        click(about)
        waitFor(hasTestTag(AboutTestTags.CONTENT))
        shot("17_about")
        val licenses = hasAnyAncestor(hasTestTag(AboutTestTags.CONTENT)) and
            hasText(string(R.string.licenses)) and
            hasClickAction()
        rule.onNode(hasTestTag(AboutTestTags.CONTENT)).performScrollToNode(licenses)
        click(licenses)
        waitFor(hasTestTag(LicensesTestTags.LIST))
        shot("18_licenses")
    }

    @Test
    fun tour() {
        openMenu()
        click(menuItem(R.string.settings))
        waitFor(hasTestTag(SettingsTestTags.CONTENT))
        val showTips = settingsRow(R.string.settings_show_tips)
        rule.onNode(hasTestTag(SettingsTestTags.CONTENT)).performScrollToNode(showTips)
        click(showTips)
        waitFor(hasTestTag(WishListTourTags.CARD))
        shot("19_tour")
    }

    @Test
    fun emptyStates() {
        // База активности: список не видит правок через отдельный WishAppSdk
        runBlocking {
            val repository = rule.activity.wishAppSdk.getDatabaseRepository()
            repository.clearAllWishes()
            repository.clearAllTags()
        }
        waitUntilGone(wish(demoData.firstWishTitle))
        shot("20_wish_list_empty")

        click(tab(R.string.nav_tags))
        waitFor(hasTestTag(WishListTestTags.TAGS_SHEET_CREATE))
        shot("21_tags_sheet_empty")
    }

    // region Помощники

    private fun openMenu() {
        click(hasContentDescription(string(R.string.cd_more)))
        waitFor(menuItem(R.string.settings))
    }

    private fun chooseSort(@StringRes mode: Int) {
        openMenu()
        click(menuItem(R.string.menu_sort))
        waitFor(sortRow(mode))
        click(sortRow(mode))
        waitUntilGone(sortRow(mode))
    }

    private fun click(matcher: SemanticsMatcher) {
        waitFor(matcher)
        rule.onNode(matcher).performClick()
        rule.waitForIdle()
    }

    private fun exists(matcher: SemanticsMatcher): Boolean =
        rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(WAIT_TIMEOUT_MILLIS) { exists(matcher) }
    }

    private fun waitUntilGone(matcher: SemanticsMatcher) {
        rule.waitUntil(WAIT_TIMEOUT_MILLIS) { !exists(matcher) }
    }

    private fun string(@StringRes resId: Int): String = rule.activity.getString(resId)

    /** Клавиатура открывается асинхронно, и waitForIdle её появления не ждёт. */
    private fun shotWithKeyboard(name: String) {
        rule.waitUntil(WAIT_TIMEOUT_MILLIS) {
            ViewCompat.getRootWindowInsets(rule.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        shot(name)
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        SystemClock.sleep(SETTLE_MILLIS)
        val directory = File(rule.activity.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        assertTrue("Не удалось снять $name", device.takeScreenshot(File(directory, "$name.png")))
    }

    // endregion

    // region Поиск элементов

    /** Карточка или строка хотелки: описание для TalkBack начинается с названия. */
    private fun wish(title: String): SemanticsMatcher = SemanticsMatcher("хотелка «$title»") { node ->
        val description = node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull().orEmpty()
        description == title || description.startsWith("$title,")
    } and hasClickAction()

    private fun heading(title: String): SemanticsMatcher =
        hasText(title) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun tab(@StringRes label: Int): SemanticsMatcher =
        hasText(string(label)) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun menuItem(@StringRes text: Int): SemanticsMatcher = hasText(string(text)) and hasClickAction()

    private fun sortRow(@StringRes text: Int): SemanticsMatcher =
        hasText(string(text)) and isSelectable() and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    private fun tagRow(title: String): SemanticsMatcher =
        hasText(title) and isSelectable() and !SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun settingsRow(@StringRes title: Int): SemanticsMatcher =
        hasAnyAncestor(hasTestTag(SettingsTestTags.CONTENT)) and hasText(string(title)) and hasClickAction()

    // endregion

    private companion object {
        const val WAIT_TIMEOUT_MILLIS = 10_000L
        const val SETTLE_MILLIS = 700L
        const val SEARCH_LENGTH = 4
    }
}
