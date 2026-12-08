package ru.vitaliy.belyaev.wishapp.smoke

import android.content.Context
import android.content.Intent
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
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import ru.vitaliy.belyaev.wishapp.R
import ru.vitaliy.belyaev.wishapp.data.repository.analytics.AmplitudeWrapper
import ru.vitaliy.belyaev.wishapp.screenshots.DemoData
import ru.vitaliy.belyaev.wishapp.shared.data.WishAppSdk
import ru.vitaliy.belyaev.wishapp.shared.data.database.DatabaseDriverFactory
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.createEmptyWish
import ru.vitaliy.belyaev.wishapp.ui.AppActivity
import ru.vitaliy.belyaev.wishapp.ui.components.celebration.CELEBRATION_TEST_TAG
import ru.vitaliy.belyaev.wishapp.ui.screens.about.AboutTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.about.LicensesTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.about.PolicyTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.look.LookCompareTags
import ru.vitaliy.belyaev.wishapp.ui.screens.newwish.NewWishTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.photos.PhotoViewerTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.settings.SettingsTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.tags.TagsManageTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.wish.WishScreenTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.wishlist.WishListTestTags
import ru.vitaliy.belyaev.wishapp.ui.screens.wishlist.WishListTourTags

/**
 * Smoke-тест нового вида: приложение запускается после чистой установки, тур, все экраны открываются,
 * основные действия доходят до базы. Один успешный сценарий без разбора состояний, подробности — в
 * UI-тестах экранов. Как и [SmokeTest], работает как пользователь: код приложения трогает только
 * заполнение базы, поэтому идёт и на сборке autotest (с R8). Тест-теги — константы, они
 * подставляются в тестовый APK при сборке.
 *
 *     TEST_CLASS=ru.vitaliy.belyaev.wishapp.smoke.NewLookSmokeTest scripts/run_smoke_test.sh
 *
 * Тест стирает базу приложения, поэтому без аргумента `-e smoke true` он пропускается.
 */
@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalComposeUiApi::class,
    ExperimentalMaterialApi::class,
)
internal class NewLookSmokeTest {

    val rule = createAndroidComposeRule<AppActivity>()

    private val targetContext: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private val demoData = DemoData(language = "en")

    /** База заполняется до запуска активности, иначе список удержит позицию на старых элементах. */
    private val smokeModeRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                assumeTrue(
                    "Запускайте через scripts/run_smoke_test.sh",
                    InstrumentationRegistry.getArguments().getString("smoke") == "true",
                )
                FirebaseAnalytics.getInstance(targetContext).setAnalyticsCollectionEnabled(false)
                FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = false
                AmplitudeWrapper.amplitude?.configuration?.optOut = true
                seedDatabase()
                base.evaluate()
            }
        }
    }

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(smokeModeRule).around(rule)

    private val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    private fun seedDatabase() = runBlocking {
        val repository = WishAppSdk(DatabaseDriverFactory(targetContext)).getDatabaseRepository()
        demoData.seed(repository)
        (1..FILLER_WISHES_COUNT).forEach { number ->
            repository.insertWish(createEmptyWish().copy(title = fillerTitle(number)))
        }
    }

    @Test
    fun mainFlow() {
        try {
            runMainFlow()
        } catch (e: Throwable) {
            // Снимок экрана в момент падения забирает scripts/run_smoke_test.sh
            val dir = File(targetContext.getExternalFilesDir(null), FAILURE_SCREENSHOTS_DIR).apply { mkdirs() }
            device.takeScreenshot(File(dir, "NewLookSmokeTest_failure.png"))
            throw e
        }
    }

    private fun runMainFlow() {
        walkThroughTour()
        scrollWishList()
        sortAndLayout()
        searchWishes()
        filterByTag()
        addWish()
        receiveSharedText()
        editWishAndComeTrue()
        wishAgain()
        viewPhotos()
        deleteSelectedWithUndo()
        shareWishes()
        manageTags()
        openSettingsScreens()
        switchToClassicAndBack()
    }

    // region Шаги

    /**
     * После чистой установки открывается новый вид, и тур открывается сам: проходим его кнопкой
     * «Дальше» до конца. Новой установке он кончается «Понятно», обновившимся — «Оставить новый»
     * (на эмуляторе приложение обычно стоит поверх старого). Если в этом же запуске раньше шёл
     * [SmokeTest], данные не стёрты: открыт классический вид, а тур уже пройден.
     */
    private fun walkThroughTour() {
        val card = hasTestTag(WishListTourTags.CARD)
        val classicSettings = hasContentDescription("Settings") and hasClickAction()
        // Вкладки появляются раньше тура, поэтому ждём именно карточку. Перешедшему из
        // классического вида тур показывается снова
        rule.waitUntil(WAIT_TIMEOUT_MILLIS) { exists(card) || exists(classicSettings) }
        if (exists(classicSettings)) {
            click(classicSettings)
            click(hasTestTag(LookCompareTags.ROW))
            click(hasTestTag(LookCompareTags.TRY))
            waitFor(card)
        }
        repeat(MAX_TOUR_STEPS) {
            if (!exists(card)) return@repeat
            click(hasTestTag(WishListTourTags.NEXT))
        }
        waitUntilGone(card)
        waitFor(wish(TOP_WISH))
    }

    private fun scrollWishList() {
        rule.onNode(list()).performScrollToNode(wish(LAST_WISH))
        waitFor(wish(LAST_WISH))
        rule.onNode(list()).performScrollToIndex(0)
        waitFor(wish(TOP_WISH))
    }

    private fun sortAndLayout() {
        chooseSort(R.string.sort_az)
        waitFor(hasTestTag(WishListTestTags.SORT_DOT))
        chooseSort(R.string.sort_my_order)
        waitUntilGone(hasTestTag(WishListTestTags.SORT_DOT))

        openMenu()
        click(menuItem(R.string.menu_show_list))
        openMenu()
        click(menuItem(R.string.menu_show_cards))
        waitFor(wish(TOP_WISH))
    }

    private fun searchWishes() {
        click(hasContentDescription(string(R.string.cd_search)))
        waitFor(hasSetTextAction())
        rule.onNode(hasSetTextAction()).performTextInput(SEARCH_QUERY)
        waitUntilGone(wish(TOP_WISH))
        waitFor(wish(WISH_LAMP))
        click(hasContentDescription(string(R.string.cd_close_search)))
        waitFor(wish(TOP_WISH))
    }

    private fun filterByTag() {
        click(tab(R.string.nav_tags))
        waitFor(tagRow(TAG_BOOKS))
        click(tagRow(TAG_BOOKS))
        waitFor(heading(TAG_BOOKS))
        waitFor(wish(BOOKS_WISH))
        device.pressBack()
        waitFor(heading(string(R.string.nav_wishes)))
        waitFor(wish(TOP_WISH))
    }

    private fun addWish() {
        click(addButton())
        waitFor(hasTestTag(NewWishTestTags.TITLE))
        rule.onNode(hasTestTag(NewWishTestTags.TITLE)).performTextInput(NEW_WISH)
        click(hasTestTag(NewWishTestTags.LINK_CHIP))
        waitFor(hasTestTag(NewWishTestTags.LINK_FIELD))
        rule.onNode(hasTestTag(NewWishTestTags.LINK_FIELD)).performTextInput(NEW_WISH_LINK)
        rule.onNode(hasTestTag(NewWishTestTags.LINK_FIELD)).performImeAction()
        waitFor(hasText(NEW_WISH_LINK_HOST, substring = true) and hasAnyAncestor(hasTestTag(NewWishTestTags.SHEET)))
        click(hasTestTag(NewWishTestTags.CREATE))
        waitUntilGone(hasTestTag(NewWishTestTags.SHEET))
        waitFor(wish(NEW_WISH))
    }

    /** Текст со ссылкой из другого приложения открывает шторку новой хотелки. */
    private fun receiveSharedText() {
        targetContext.startActivity(
            Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "$SHARED_TITLE\n$SHARED_LINK")
                .setClass(targetContext, AppActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        waitFor(hasTestTag(NewWishTestTags.SHEET))
        waitFor(hasText(SHARED_LINK_HOST, substring = true) and hasAnyAncestor(hasTestTag(NewWishTestTags.SHEET)))
        click(hasTestTag(NewWishTestTags.CREATE))
        waitUntilGone(hasTestTag(NewWishTestTags.SHEET))
        waitFor(wish(SHARED_TITLE))
    }

    private fun editWishAndComeTrue() {
        click(wish(NEW_WISH))
        waitFor(hasTestTag(WishScreenTestTags.TITLE))
        rule.onNode(hasTestTag(WishScreenTestTags.TITLE)).performTextReplacement(EDITED_WISH)
        // Пока открыта клавиатура, нижней панели с «Сбылось» нет: правка сохраняется сама, выходим и заходим снова
        pressBackUntilGone(hasTestTag(WishScreenTestTags.SCREEN))
        click(wish(EDITED_WISH))
        click(hasTestTag(WishScreenTestTags.CAME_TRUE))
        waitUntilGone(hasTestTag(WishScreenTestTags.SCREEN))
        waitFor(hasText(string(R.string.snack_came_true, EDITED_WISH)))
        waitUntilGone(hasTestTag(CELEBRATION_TEST_TAG), CELEBRATION_TIMEOUT_MILLIS)
        waitUntilGone(wish(EDITED_WISH))
    }

    private fun wishAgain() {
        click(tab(R.string.nav_done))
        waitFor(heading(string(R.string.nav_done)))
        waitFor(wish(EDITED_WISH))
        click(wish(EDITED_WISH))
        waitFor(hasTestTag(WishScreenTestTags.WISH_AGAIN))
        click(hasTestTag(WishScreenTestTags.WISH_AGAIN))
        waitUntilGone(hasTestTag(WishScreenTestTags.SCREEN))
        waitUntilGone(wish(EDITED_WISH))
        click(tab(R.string.nav_wishes))
        waitFor(heading(string(R.string.nav_wishes)))
        waitFor(wish(EDITED_WISH))
    }

    private fun viewPhotos() {
        val title = demoData.firstWishTitle
        rule.onNode(list()).performScrollToNode(wish(title))
        click(wish(title))
        waitFor(hasTestTag(WishScreenTestTags.PHOTO))
        click(hasTestTag(WishScreenTestTags.PHOTO))
        waitFor(photoCounter(1))
        rule.onNode(hasTestTag(PhotoViewerTestTags.PAGER)).performTouchInput { swipeLeft() }
        waitFor(photoCounter(2))
        click(hasTestTag(PhotoViewerTestTags.BACK))
        waitUntilGone(hasTestTag(PhotoViewerTestTags.SCREEN))
        pressBackUntilGone(hasTestTag(WishScreenTestTags.SCREEN))
        rule.onNode(list()).performScrollToIndex(0)
        waitFor(addButton())
    }

    private fun deleteSelectedWithUndo() {
        rule.onNode(wish(SHARED_TITLE)).performTouchInput { longClick() }
        waitFor(hasTestTag(WishListTestTags.SELECTION_COUNT))
        click(hasTestTag(WishListTestTags.SELECTION_DELETE))
        waitUntilGone(wish(SHARED_TITLE))
        click(hasText(string(R.string.snack_undo)) and hasClickAction())
        waitFor(wish(SHARED_TITLE))
    }

    private fun shareWishes() {
        listOf(R.string.share_as_text, R.string.share_as_pdf, R.string.share_as_image).forEach { format ->
            openMenu()
            click(menuItem(R.string.menu_share))
            waitFor(hasTestTag(WishListTestTags.SHARE_MENU))
            click(hasText(string(format)) and hasClickAction())
            returnFromSystemShareSheet()
        }
    }

    private fun manageTags() {
        click(tab(R.string.nav_tags))
        click(hasText(string(R.string.tags_manage)) and hasClickAction())
        waitFor(heading(string(R.string.tags_manage_title)))

        rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(TagsManageTestTags.SEARCH)))
            .performTextInput(NEW_TAG)
        click(hasText(string(R.string.tag_create, NEW_TAG)) and hasClickAction())
        scrollTagsTo(NEW_TAG)
        click(tagName(NEW_TAG))
        waitFor(hasTestTag(TagsManageTestTags.NAME_FIELD))
        rule.onNode(hasTestTag(TagsManageTestTags.NAME_FIELD)).performTextReplacement(RENAMED_TAG)
        click(hasContentDescription(string(R.string.done)) and hasClickAction())
        scrollTagsTo(RENAMED_TAG)

        click(hasContentDescription(string(R.string.cd_delete_tag, RENAMED_TAG)) and hasClickAction())
        waitUntilGone(tagName(RENAMED_TAG))
        waitFor(hasText(string(R.string.snack_tag_deleted, RENAMED_TAG)))
        pressBackUntilGone(heading(string(R.string.tags_manage_title)))
        // Из «Управления» возвращаемся в открытую шторку ярлыков
        pressBackUntilGone(hasText(string(R.string.tags_manage)) and hasClickAction())
        waitFor(addButton())
    }

    private fun openSettingsScreens() {
        openSettings()
        click(choice(R.string.theme_dark))
        click(choice(R.string.theme_auto))

        click(settingsRow(R.string.backup_title))
        waitFor(hasText(string(R.string.backup_in_drive)))
        click(hasContentDescription(string(R.string.cd_back)) and hasClickAction())
        waitFor(hasTestTag(SettingsTestTags.CONTENT))

        scrollSettingsTo(settingsRow(R.string.about_app))
        click(settingsRow(R.string.about_app))
        waitFor(hasTestTag(AboutTestTags.CONTENT))
        click(aboutRow(R.string.licenses))
        waitFor(hasTestTag(LicensesTestTags.LIST))
        pressBackUntilGone(hasTestTag(LicensesTestTags.LIST))
        rule.onNode(hasTestTag(AboutTestTags.CONTENT)).performScrollToNode(aboutRow(R.string.privacy_policy))
        click(aboutRow(R.string.privacy_policy))
        waitFor(hasTestTag(PolicyTestTags.WEB))
        // Есть ли сеть, тест не знает: ждём конца загрузки, дальше страница или «Повторить»
        rule.waitUntil(POLICY_TIMEOUT_MILLIS) { !exists(hasTestTag(PolicyTestTags.LOADING)) }
        pressBackUntilGone(hasTestTag(PolicyTestTags.WEB))
        pressBackUntilGone(hasTestTag(AboutTestTags.CONTENT))
        waitFor(hasTestTag(SettingsTestTags.CONTENT))

        // «Показать подсказки» открывает тур на списке, «Пропустить» его закрывает
        val showTips = settingsRow(R.string.settings_show_tips)
        scrollSettingsTo(showTips)
        click(showTips)
        waitFor(hasTestTag(WishListTourTags.CARD))
        click(hasTestTag(WishListTourTags.SKIP))
        waitUntilGone(hasTestTag(WishListTourTags.CARD))
        waitFor(addButton())
    }

    /** Классический вид из новых настроек, обратно — через окно сравнения в старых. */
    private fun switchToClassicAndBack() {
        openSettings()
        click(hasTestTag(SettingsTestTags.LOOK_CLASSIC))
        waitUntilGone(tab(R.string.nav_tags))
        waitFor(hasContentDescription("Settings") and hasClickAction())
        click(hasContentDescription("Settings") and hasClickAction())
        click(hasTestTag(LookCompareTags.ROW))
        waitFor(hasTestTag(LookCompareTags.SLIDER))
        click(hasTestTag(LookCompareTags.TRY))
        waitFor(tab(R.string.nav_tags))
        waitFor(wish(TOP_WISH))
    }

    // endregion

    // region Помощники

    private fun returnFromSystemShareSheet() {
        val appPackage = targetContext.packageName
        val deadline = System.currentTimeMillis() + SHARE_TIMEOUT_MILLIS
        // Пока сверху системное окно, дерево Compose приложения недоступно: ждём только смену пакета
        while (device.currentPackageName == appPackage) {
            check(System.currentTimeMillis() < deadline) { "Системное окно «Поделиться» не открылось" }
            Thread.sleep(POLL_MILLIS)
        }
        device.pressBack()
        rule.waitUntil(WAIT_TIMEOUT_MILLIS) { device.currentPackageName == appPackage }
        // Меню может остаться открытым, если окно системы закрылось раньше, чем меню
        pressBackUntilGone(hasTestTag(WishListTestTags.SHARE_MENU))
        waitFor(addButton())
    }

    private fun openMenu() {
        click(hasContentDescription(string(R.string.cd_more)))
        waitFor(menuItem(R.string.settings))
    }

    private fun openSettings() {
        openMenu()
        click(menuItem(R.string.settings))
        waitFor(hasTestTag(SettingsTestTags.CONTENT))
        // Тема читается из DataStore: до этого блоки выбора не рисуются
        waitFor(choice(R.string.theme_auto))
    }

    private fun chooseSort(@StringRes mode: Int) {
        openMenu()
        click(menuItem(R.string.menu_sort))
        waitFor(sortRow(mode))
        click(sortRow(mode))
        waitUntilGone(sortRow(mode))
    }

    private fun scrollSettingsTo(matcher: SemanticsMatcher) {
        rule.onNode(hasTestTag(SettingsTestTags.CONTENT)).performScrollToNode(matcher)
    }

    private fun scrollTagsTo(title: String) {
        rule.waitUntil(WAIT_TIMEOUT_MILLIS) {
            runCatching {
                rule.onNode(hasTestTag(TagsManageTestTags.LIST)).performScrollToNode(hasText(title))
            }.isSuccess
        }
        waitFor(tagName(title))
    }

    /** Системное «назад» сперва прячет клавиатуру, поэтому может понадобиться не одно нажатие. */
    private fun pressBackUntilGone(matcher: SemanticsMatcher) {
        repeat(MAX_BACK_PRESSES) {
            if (!exists(matcher)) return
            device.pressBack()
            rule.waitForIdle()
        }
        waitUntilGone(matcher)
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

    private fun waitUntilGone(matcher: SemanticsMatcher, timeoutMillis: Long = WAIT_TIMEOUT_MILLIS) {
        rule.waitUntil(timeoutMillis) { !exists(matcher) }
    }

    private fun string(@StringRes resId: Int, vararg args: Any): String = rule.activity.getString(resId, *args)

    // endregion

    // region Поиск элементов

    /** Карточка или строка хотелки: описание для TalkBack начинается с названия. */
    private fun wish(title: String): SemanticsMatcher = SemanticsMatcher("хотелка «$title»") { node ->
        val description = node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull().orEmpty()
        description == title || description.startsWith("$title,")
    } and hasClickAction()

    private fun list(): SemanticsMatcher = hasTestTag(WishListTestTags.LIST)

    private fun addButton(): SemanticsMatcher =
        hasContentDescription(string(R.string.cd_add_wish)) and hasClickAction()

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

    private fun tagName(title: String): SemanticsMatcher =
        hasAnyAncestor(hasTestTag(TagsManageTestTags.LIST)) and hasText(title) and hasClickAction()

    private fun photoCounter(position: Int): SemanticsMatcher =
        hasTestTag(PhotoViewerTestTags.COUNTER) and hasText(string(R.string.photo_counter, position, DEMO_PHOTOS))

    private fun choice(@StringRes label: Int): SemanticsMatcher = isSelectable() and hasText(string(label))

    private fun settingsRow(@StringRes title: Int): SemanticsMatcher =
        hasAnyAncestor(hasTestTag(SettingsTestTags.CONTENT)) and hasText(string(title)) and hasClickAction()

    private fun aboutRow(@StringRes title: Int): SemanticsMatcher =
        hasAnyAncestor(hasTestTag(AboutTestTags.CONTENT)) and hasText(string(title)) and hasClickAction()

    // endregion

    private companion object {

        const val WAIT_TIMEOUT_MILLIS = 10_000L
        const val SHARE_TIMEOUT_MILLIS = 30_000L
        const val POLICY_TIMEOUT_MILLIS = 30_000L
        const val CELEBRATION_TIMEOUT_MILLIS = 10_000L
        const val POLL_MILLIS = 200L
        const val MAX_TOUR_STEPS = 10
        const val MAX_BACK_PRESSES = 3
        const val FILLER_WISHES_COUNT = 30
        const val FAILURE_SCREENSHOTS_DIR = "wishlist-test"

        // Хотелки и ярлыки из DemoData(language = "en")
        const val DEMO_PHOTOS = 3
        const val LAST_WISH = "E-reader"
        const val WISH_LAMP = "Desk lamp"
        const val SEARCH_QUERY = "lamp"
        const val TAG_BOOKS = "Books"
        const val BOOKS_WISH = "The Master and Margarita"

        const val NEW_WISH = "Smoke test wish"
        const val NEW_WISH_LINK_HOST = "example.com"
        const val NEW_WISH_LINK = "https://$NEW_WISH_LINK_HOST/smoke"
        const val EDITED_WISH = "Edited smoke wish"
        const val SHARED_TITLE = "Shared smoke wish"
        const val SHARED_LINK_HOST = "example.net"
        const val SHARED_LINK = "https://$SHARED_LINK_HOST/shared"
        const val NEW_TAG = "Smoke tag"
        const val RENAMED_TAG = "Renamed smoke tag"

        /** Новые хотелки попадают в начало списка, поэтому сверху последняя добавленная. */
        val TOP_WISH = fillerTitle(FILLER_WISHES_COUNT)

        fun fillerTitle(number: Int): String = "Filler wish $number"
    }
}
