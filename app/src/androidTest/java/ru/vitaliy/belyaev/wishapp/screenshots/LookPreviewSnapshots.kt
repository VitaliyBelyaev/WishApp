package ru.vitaliy.belyaev.wishapp.screenshots

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.vitaliy.belyaev.wishapp.BuildConfig
import ru.vitaliy.belyaev.wishapp.domain.model.UiLook
import ru.vitaliy.belyaev.wishapp.shared.data.WishAppSdk
import ru.vitaliy.belyaev.wishapp.shared.data.database.DatabaseDriverFactory
import ru.vitaliy.belyaev.wishapp.testing.closeLookTour
import ru.vitaliy.belyaev.wishapp.ui.AppActivity
import ru.vitaliy.belyaev.wishapp.ui.AppActivityViewModel

/**
 * Снимки списка для плиток «Вид приложения» в настройках (`res/drawable-*nodpi/look_preview_*`):
 * демо-хотелки в новом и прежнем виде, по-русски и по-английски (остальные языки берут английские).
 * Тема — как у системы, поэтому класс запускают дважды, со светлой и тёмной темой эмулятора, а снимки
 * режут и сжимают командой из `docs/ARCHITECTURE.md`. Стирает базу, как другие UI-тесты, и запускается
 * только через `scripts/run_smoke_test.sh`. Язык приложения меняет `LocaleManager`, нужен Android 13+.
 */
@OptIn(
    ExperimentalTestApi::class,
    ExperimentalFoundationApi::class,
    ExperimentalComposeUiApi::class,
    ExperimentalMaterialApi::class,
)
internal class LookPreviewSnapshots {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun checkRunner() {
        assumeTrue(
            "Запускайте через scripts/run_smoke_test.sh",
            InstrumentationRegistry.getArguments().getString("smoke") == "true",
        )
        assumeTrue("Тест трогает классы приложения, которые R8 переименовывает", BuildConfig.DEBUG)
        assumeTrue("Язык приложения меняется с Android 13", Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
    }

    @After
    fun resetLanguage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setLanguage(null)
    }

    @Test
    fun newAndClassicList() {
        mapOf("ru" to "Беспроводные наушники", "en" to "Wireless headphones").forEach { (language, firstWish) ->
            setLanguage(language)
            // База заполняется до запуска активности, иначе список удержит прежние карточки
            runBlocking {
                DemoData(language).seed(WishAppSdk(DatabaseDriverFactory(context)).getDatabaseRepository())
            }
            ActivityScenario.launch(AppActivity::class.java).use { scenario ->
                listOf(UiLook.NEW to "new", UiLook.OLD to "classic").forEach { (look, name) ->
                    scenario.onActivity { activity ->
                        val appViewModel = ViewModelProvider(activity)[AppActivityViewModel::class.java]
                        appViewModel.closeLookTour()
                        appViewModel.onUiLookChosen(look)
                    }
                    rule.waitUntilAtLeastOneExists(
                        hasText(firstWish) or hasContentDescription(firstWish, substring = true),
                        WAIT_MILLIS,
                    )
                    // Картинки карточек грузятся не сразу
                    Thread.sleep(SETTLE_MILLIS)
                    rule.waitForIdle()
                    val dir = File(context.getExternalFilesDir(null), "wishlist-test").apply { mkdirs() }
                    UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
                        .takeScreenshot(File(dir, "look_preview_${name}_$language.png"))
                }
            }
        }
    }

    private fun setLanguage(language: String?) {
        val locales = language?.let { LocaleList.forLanguageTags(it) } ?: LocaleList.getEmptyLocaleList()
        context.getSystemService(LocaleManager::class.java).applicationLocales = locales
    }

    private companion object {
        const val WAIT_MILLIS = 10_000L
        const val SETTLE_MILLIS = 3_000L
    }
}
