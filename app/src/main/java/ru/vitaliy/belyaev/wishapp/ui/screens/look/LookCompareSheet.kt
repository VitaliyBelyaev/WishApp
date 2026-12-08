package ru.vitaliy.belyaev.wishapp.ui.screens.look

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.vitaliy.belyaev.wishapp.R

/**
 * Окно «Новый вид Хотелок» из старых настроек (`UpdateSheet` в прототипе): снимки списка в двух видах
 * с ползунком «Было / Стало», «Попробовать новый вид» и «Пока оставить как есть». [onDismiss] —
 * окно смахнули или закрыли «назад». Живёт в теме
 * прежнего вида, поэтому цвета берёт из `MaterialTheme`. Снимки те же, что на плитках новых
 * настроек, тёмные в тёмной теме.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookCompareSheet(onTry: () -> Unit, onKeep: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag(LookCompareTags.SHEET),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.look_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.look_dialog_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            )
            CompareSlider()
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onTry,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(LookCompareTags.TRY),
            ) { Text(stringResource(R.string.look_try)) }
            TextButton(
                onClick = onKeep,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(LookCompareTags.KEEP),
            ) { Text(stringResource(R.string.look_keep)) }
            Text(
                text = stringResource(R.string.look_footnote),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * Снимок нового вида поверх прежнего, видна часть правее ползунка. Ползунок тянется пальцем или
 * переставляется нажатием, начинает с середины.
 */
@Composable
private fun CompareSlider() {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < DARK_LUMINANCE
    var split by rememberSaveable { mutableFloatStateOf(INITIAL_SPLIT) }
    BoxWithConstraints(
        modifier = Modifier
            .size(width = PreviewWidth, height = PreviewHeight)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .testTag(LookCompareTags.SLIDER),
    ) {
        val boxWidth = maxWidth
        val widthPx = with(LocalDensity.current) { boxWidth.toPx() }
        val gestures = Modifier
            .pointerInput(widthPx) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    split = (split + dragAmount / widthPx).coerceIn(0f, 1f)
                }
            }
            .pointerInput(widthPx) { detectTapGestures { split = (it.x / widthPx).coerceIn(0f, 1f) } }
        Box(modifier = Modifier.fillMaxSize().then(gestures)) {
            Image(
                painter = painterResource(
                    if (isDark) R.drawable.look_preview_classic_dark else R.drawable.look_preview_classic,
                ),
                contentDescription = stringResource(R.string.look_classic),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Image(
                painter = painterResource(
                    if (isDark) R.drawable.look_preview_new_dark else R.drawable.look_preview_new,
                ),
                contentDescription = stringResource(R.string.look_new),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val left = size.width * split
                        drawContext.canvas.save()
                        drawContext.canvas.clipRect(left, 0f, size.width, size.height)
                        drawContent()
                        drawContext.canvas.restore()
                    },
            )
            SideLabel(stringResource(R.string.look_before), Modifier.align(Alignment.TopStart))
            SideLabel(stringResource(R.string.look_after), Modifier.align(Alignment.TopEnd))
            val handleX = boxWidth * split
            Box(
                modifier = Modifier
                    .offset(x = handleX - DividerWidth / 2)
                    .width(DividerWidth)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface),
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = handleX - HandleSize / 2)
                    .size(HandleSize),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_ms_drag_indicator),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SideLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .padding(8.dp)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = LABEL_ALPHA), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Снимки `look_preview_*` 756 × 1050 px: резкие и на 3,5x, плитки новых настроек берут те же файлы. */
private val PreviewWidth = 216.dp
private val PreviewHeight = 300.dp
private val DividerWidth = 2.dp
private val HandleSize = 36.dp
private const val INITIAL_SPLIT = 0.5f
private const val DARK_LUMINANCE = 0.5f
private const val LABEL_ALPHA = 0.85f

/**
 * Пункт «Вид приложения» в настройках прежнего вида (`hk-classic__row` в прототипе): текущий вид
 * «Классический» и метка «Новое». Открывает [LookCompareSheet].
 */
@Composable
fun ClassicLookSettingRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(LookCompareTags.ROW)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(R.string.look_title), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.look_classic),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(R.string.look_badge_new),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
        Icon(
            painter = painterResource(R.drawable.ic_ms_chevron_right),
            contentDescription = null,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}
