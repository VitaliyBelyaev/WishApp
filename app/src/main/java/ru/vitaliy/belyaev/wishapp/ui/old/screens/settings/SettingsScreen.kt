package ru.vitaliy.belyaev.wishapp.ui.old.screens.settings

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import ru.vitaliy.belyaev.wishapp.domain.model.LookChangeSource
import ru.vitaliy.belyaev.wishapp.ui.screens.look.ClassicLookSettingRow
import ru.vitaliy.belyaev.wishapp.ui.screens.look.LookCompareSheet
import ru.vitaliy.belyaev.wishapp.domain.model.UiLook
import ru.vitaliy.belyaev.wishapp.ui.AppActivityViewModel
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.vitaliy.belyaev.wishapp.R
import ru.vitaliy.belyaev.wishapp.domain.model.Theme
import ru.vitaliy.belyaev.wishapp.ui.old.core.topappbar.WishAppTopBar
import ru.vitaliy.belyaev.wishapp.ui.old.screens.settings.components.SettingBlock
import ru.vitaliy.belyaev.wishapp.ui.old.screens.settings.components.ThemeSettingBlock
import ru.vitaliy.belyaev.wishapp.utils.createSharePlainTextIntent
import ru.vitaliy.belyaev.wishapp.utils.openGooglePlay
import ru.vitaliy.belyaev.wishapp.utils.trackScreenShow

@OptIn(
    ExperimentalMaterial3Api::class,
)
@Composable
fun SettingsScreen(
    onBackPressed: () -> Unit,
    onAboutAppClicked: () -> Unit,
    onBackupAndRestoreClicked: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    appViewModel: AppActivityViewModel = hiltViewModel(LocalActivity.current as ComponentActivity),
) {

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    // Выбор вида: пункт и окно сравнения из нового кода, ui/screens/look
    var isCompareOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val lookWhereText = stringResource(R.string.snack_look_where)
    val selectedTheme: Theme by viewModel.selectedTheme.collectAsStateWithLifecycle()
    val scrollState: ScrollState = rememberScrollState()

    trackScreenShow { viewModel.trackScreenShow() }

    val topAppBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.Companion.safeDrawing,
        topBar = {
            WishAppTopBar(
                stringResource(R.string.settings),
                withBackIcon = true,
                onBackPressed = onBackPressed,
                scrollBehavior = topAppBarScrollBehavior
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { pd ->
        Column(
            modifier = Modifier
                .verticalScroll(scrollState)
                .padding(pd)
        ) {
            Text(
                text = stringResource(R.string.theme_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp)
            )
            ThemeSettingBlock(
                selectedTheme = selectedTheme,
                onThemeClicked = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.onThemeItemClicked(it)
                }
            )

            HorizontalDivider(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))

            ClassicLookSettingRow(
                onClick = {
                    appViewModel.onCompareSheetOpened()
                    isCompareOpen = true
                }
            )

            SettingBlock(
                title = stringResource(R.string.backup),
                onClick = { onBackupAndRestoreClicked() }
            )
            SettingBlock(
                title = stringResource(R.string.rate_app),
                onClick = {
                    viewModel.onRateAppItemClicked()
                    context.openGooglePlay()
                }
            )
            val shareAppText = stringResource(id = R.string.share_app_text)
            SettingBlock(
                title = stringResource(R.string.share_app),
                onClick = {
                    viewModel.onShareAppItemClicked()
                    context.startActivity(createSharePlainTextIntent(shareAppText))
                }
            )
            SettingBlock(
                title = stringResource(R.string.about_app),
                onClick = { onAboutAppClicked() }
            )
        }
    }
    if (isCompareOpen) {
        LookCompareSheet(
            onTry = {
                isCompareOpen = false
                appViewModel.onUiLookChosen(UiLook.NEW, LookChangeSource.COMPARE_SHEET)
            },
            onKeep = {
                isCompareOpen = false
                appViewModel.onCompareSheetClosed(byButton = true)
                scope.launch { snackbarHostState.showSnackbar(lookWhereText) }
            },
            onDismiss = {
                isCompareOpen = false
                appViewModel.onCompareSheetClosed(byButton = false)
                scope.launch { snackbarHostState.showSnackbar(lookWhereText) }
            }
        )
    }
}

@ExperimentalMaterialApi
@Preview
@Composable
fun SettingsScreenPreview() {
    SettingsScreen({}, {}, {})
}