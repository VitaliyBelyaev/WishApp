package ru.vitaliy.belyaev.wishapp.ui.screens.wishlist

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import ru.vitaliy.belyaev.wishapp.R
import ru.vitaliy.belyaev.wishapp.domain.model.LookTour
import ru.vitaliy.belyaev.wishapp.domain.model.LookTourAnswer
import ru.vitaliy.belyaev.wishapp.domain.model.LookTourRequest
import ru.vitaliy.belyaev.wishapp.ui.theme.AppThemeExtras
import ru.vitaliy.belyaev.wishapp.ui.theme.WishAppSpacing

/** Что подсвечивает шаг тура. */
enum class TourTarget { MENU, SEARCH, ADD, TAGS, CARD }

/**
 * Где на экране стоят кнопки, на которые показывает тур, в координатах корня. Кнопки сами пишут
 * сюда свои границы через [tourTarget]. Без целей (`null`) модификатор ничего не делает.
 */
@Stable
class TourTargets {
    internal val bounds = mutableStateMapOf<TourTarget, Rect>()
}

fun Modifier.tourTarget(targets: TourTargets?, target: TourTarget): Modifier = if (targets == null) {
    this
} else {
    onGloballyPositioned { coordinates ->
        val rect = coordinates.boundsInRoot()
        if (targets.bounds[target] != rect) targets.bounds[target] = rect
    }
}

/** Шаг тура: на что показывает (`null` — без подсветки, карточка по центру) и что говорит. */
internal data class TourStep(
    val key: String,
    val target: TourTarget?,
    @param:StringRes val title: Int,
    @param:StringRes val text: Int,
    val isReturn: Boolean = false,
)

// Обновившимся: что появилось и изменилось относительно прежнего вида
private val UpdateSteps = listOf(
    TourStep("more", TourTarget.MENU, R.string.tour_more_title, R.string.tour_more_text),
    TourStep("find", TourTarget.SEARCH, R.string.tour_find_title, R.string.tour_find_text),
    TourStep("add", TourTarget.ADD, R.string.tour_add_title, R.string.tour_add_text),
    TourStep("tags", TourTarget.TAGS, R.string.tour_tags_title, R.string.tour_tags_text),
    TourStep("move", TourTarget.CARD, R.string.tour_move_title, R.string.tour_move_text),
)

private val ReturnStep =
    TourStep("look", TourTarget.MENU, R.string.tour_look_title, R.string.tour_look_text, isReturn = true)

// Новой установке и «Показать подсказки»: без отсылок к прошлому
private val NewInstallSteps = listOf(
    TourStep("plus", TourTarget.ADD, R.string.cd_add_wish, R.string.tip_plus_text),
    TourStep("move", TourTarget.CARD, R.string.tip_move_title, R.string.tip_move_text),
    TourStep("more", TourTarget.MENU, R.string.tip_more_title, R.string.tip_more_text),
    TourStep("tags", TourTarget.TAGS, R.string.tip_tags_title, R.string.tip_tags_text),
    TourStep("save", null, R.string.tip_save_title, R.string.tip_save_text),
)

internal fun LookTour.steps(): List<TourStep> = when (this) {
    LookTour.UPDATE -> UpdateSteps + ReturnStep
    LookTour.NEW_INSTALL -> NewInstallSteps
}

/** Что тур сообщает приложению: события аналитики и итог. */
internal interface LookTourCallbacks {
    fun onStarted()
    fun onStepShown(step: TourStep, index: Int, viaSkip: Boolean)
    fun onSkipped(step: TourStep)
    fun onFinished(answer: LookTourAnswer)
}

/** Тур на экране и куда он сообщает о себе. */
internal class ActiveLookTour(val request: LookTourRequest, val callbacks: LookTourCallbacks)

object WishListTourTags {
    const val CARD = "look_tour_card"
    const val NEXT = "look_tour_next"
    const val SKIP = "look_tour_skip"
}

/**
 * Тур по списку нового вида (`hk-tour` в прототипе): затемнение с вырезом вокруг кнопки и карточка
 * с подсказкой под ней или над ней. Касания до списка не доходят. «Пропустить» в туре обновившихся
 * при `choice` ведёт к шагу про возврат: его нельзя пропустить, только ответить. Шаги, чьей кнопки
 * нет на экране (карточки в пустом списке), выпадают.
 */
@Composable
internal fun LookTourOverlay(
    request: LookTourRequest,
    targets: TourTargets,
    callbacks: LookTourCallbacks,
    modifier: Modifier = Modifier,
) {
    val steps = remember(request) {
        request.tour.steps().filter { it.target == null || targets.bounds[it.target] != null }
    }
    if (steps.isEmpty()) return
    val index = rememberSaveable(request) { mutableIntStateOf(0) }
    val cameViaSkip = rememberSaveable(request) { mutableStateOf(false) }
    val currentCallbacks by rememberUpdatedState(callbacks)
    val navigator = remember(steps) { TourNavigator(steps, index, cameViaSkip) { currentCallbacks } }
    val step = navigator.step

    DisposableEffect(request) {
        currentCallbacks.onStarted()
        onDispose { }
    }
    DisposableEffect(request, index.intValue) {
        currentCallbacks.onStepShown(step, index.intValue, cameViaSkip.value)
        onDispose { }
    }
    BackHandler(onBack = navigator::back)

    var origin by remember { mutableStateOf(Offset.Zero) }
    val targetRect = step.target?.let { targets.bounds[it] }?.translate(-origin)
    val pad = with(LocalDensity.current) { HolePadding.toPx() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            // Касания по затемнению поглощаются: список под туром не нажимается и не прокручивается
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
    ) {
        TourScrim(hole = targetRect?.inflate(pad), isCard = step.target == TourTarget.CARD)
        TourCardLayout(anchor = targetRect?.inflate(pad)) {
            TourCard(
                step = step,
                counter = if (step.isReturn) {
                    null
                } else {
                    stringResource(R.string.tour_counter, index.intValue + 1, steps.size)
                },
                isLast = index.intValue == steps.lastIndex,
                onNext = navigator::next,
                onSkip = navigator::skip,
                onAnswer = callbacks::onFinished,
            )
        }
    }
}

/**
 * Переходы между шагами. «Пропустить» до шага про возврат ведёт к нему, а «назад» на нём закрывает
 * тур без ответа.
 */
private class TourNavigator(
    private val steps: List<TourStep>,
    private val index: MutableIntState,
    private val cameViaSkip: MutableState<Boolean>,
    private val callbacks: () -> LookTourCallbacks,
) {
    private val returnIndex = steps.indexOfFirst { it.isReturn }

    val step: TourStep get() = steps[index.intValue.coerceIn(steps.indices)]

    fun next() {
        if (index.intValue < steps.lastIndex) {
            cameViaSkip.value = false
            index.intValue++
        } else {
            callbacks().onFinished(LookTourAnswer.NONE)
        }
    }

    fun skip() {
        callbacks().onSkipped(step)
        if (returnIndex >= 0 && index.intValue < returnIndex) {
            cameViaSkip.value = true
            index.intValue = returnIndex
        } else {
            callbacks().onFinished(LookTourAnswer.NONE)
        }
    }

    fun back() {
        if (step.isReturn) callbacks().onFinished(LookTourAnswer.NONE) else skip()
    }
}

/** Затемнение с вырезом вокруг [hole], вырез переезжает между шагами. Без выреза — сплошное. */
@Composable
private fun TourScrim(hole: Rect?, isCard: Boolean) {
    val animatedHole by animateRectAsState(
        targetValue = hole ?: Rect.Zero,
        animationSpec = tween(HOLE_MOVE_MILLIS),
        label = "tourHole",
    )
    val scrim = sheetScrim()
    val cardRadius = with(LocalDensity.current) { CardHoleRadius.toPx() }
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        drawRect(scrim)
        if (hole != null) {
            drawRoundRect(
                color = scrim,
                topLeft = animatedHole.topLeft,
                size = animatedHole.size,
                cornerRadius = CornerRadius(if (isCard) cardRadius else animatedHole.height / 2),
                blendMode = BlendMode.Clear,
            )
        }
    }
}

/** Ставит карточку под вырезом, если под ним хватает места, иначе над ним. Без выреза — по центру. */
@Composable
private fun TourCardLayout(anchor: Rect?, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val side = WishAppSpacing.s4.roundToPx()
        val gap = CardGap.roundToPx()
        val width = minOf(constraints.maxWidth - side * 2, CardMaxWidth.roundToPx())
        val placeable = measurables.first().measure(Constraints(minWidth = width, maxWidth = width))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val height = constraints.maxHeight
            if (anchor == null) {
                placeable.place((constraints.maxWidth - width) / 2, (height - placeable.height) / 2)
                return@layout
            }
            val x = (anchor.center.x - width / 2f).toInt().coerceIn(side, constraints.maxWidth - side - width)
            val below = anchor.bottom + gap + placeable.height < height - side
            val y = if (below) anchor.bottom.toInt() + gap else anchor.top.toInt() - gap - placeable.height
            placeable.place(x, y.coerceAtLeast(side))
        }
    }
}

@Composable
private fun TourCard(
    step: TourStep,
    counter: String?,
    isLast: Boolean,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onAnswer: (LookTourAnswer) -> Unit,
) {
    Surface(
        modifier = Modifier.testTag(WishListTourTags.CARD),
        shape = RoundedCornerShape(24.dp),
        color = AppThemeExtras.colors.surfaceCard,
        shadowElevation = 8.dp,
    ) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 8.dp)) {
            Text(
                text = stringResource(step.title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(
                text = stringResource(step.text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, end = 8.dp),
            )
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = counter.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                when {
                    step.isReturn -> {
                        TextButton(
                            onClick = { onAnswer(LookTourAnswer.RETURN) },
                            modifier = Modifier.testTag(WishListTourTags.SKIP),
                        ) { Text(stringResource(R.string.tour_back)) }
                        Button(
                            onClick = { onAnswer(LookTourAnswer.KEEP) },
                            modifier = Modifier.testTag(WishListTourTags.NEXT),
                        ) { Text(stringResource(R.string.tour_keep)) }
                    }
                    else -> {
                        if (!isLast) {
                            TextButton(onClick = onSkip, modifier = Modifier.testTag(WishListTourTags.SKIP)) {
                                Text(stringResource(R.string.tour_skip))
                            }
                        }
                        Button(onClick = onNext, modifier = Modifier.testTag(WishListTourTags.NEXT)) {
                            Text(stringResource(if (isLast) R.string.tour_got_it else R.string.tour_next))
                        }
                    }
                }
            }
        }
    }
}

private const val HOLE_MOVE_MILLIS = 300
private val HolePadding = 6.dp
private val CardHoleRadius = 24.dp
private val CardGap = 12.dp
private val CardMaxWidth = 360.dp
