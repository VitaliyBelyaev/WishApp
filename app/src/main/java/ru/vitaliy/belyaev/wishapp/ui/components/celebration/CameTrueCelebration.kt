package ru.vitaliy.belyaev.wishapp.ui.components.celebration

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import ru.vitaliy.belyaev.wishapp.R

/**
 * Праздник на «Сбылось»: одна хотелка — затемнение, кружок с галочкой, «Сбылось!» и её название,
 * несколько сразу — только конфетти. Живёт над всей навигацией, поэтому экран хотелки уходит
 * на список под ним, ничего не дожидаясь. Касаний не держит: «Вернуть» в снэкбаре нажимается сразу.
 */
@Stable
class CameTrueCelebration {
    internal var play: CelebrationPlay? by mutableStateOf(null)
        private set
    private var nextId = 0

    /** [title] — название хотелки; `null`, когда сбылось сразу несколько. */
    fun celebrate(title: String?) {
        nextId += 1
        play = CelebrationPlay(nextId, title)
    }

    internal fun finish(finished: CelebrationPlay) {
        if (play == finished) play = null
    }
}

@Immutable
internal data class CelebrationPlay(val id: Int, val title: String?)

/** Поверх всего экрана. При отключённых в системе анимациях праздника нет, только тактильный отклик. */
@Composable
fun CameTrueCelebrationOverlay(celebration: CameTrueCelebration, modifier: Modifier = Modifier) {
    val play = celebration.play ?: return
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val time = remember(play) { Animatable(0f) }
    var isRunning by remember(play) { mutableStateOf(false) }
    // Одной хотелке праздник побольше и подольше: три волны конфетти. Нескольким хватает одной
    val pieces = remember(play) {
        confetti(Random(play.id), if (play.title != null) SingleConfetti else ManyConfetti)
    }
    val totalMs = remember(play) {
        maxOf(pieces.maxOf { it.flight.startMs + it.flight.lifeMs }, if (play.title != null) BOOM_TOTAL_MS else 0f)
    }
    LaunchedEffect(play) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        val animatorScale =
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (animatorScale > 0f) {
            isRunning = true
            time.animateTo(totalMs, tween(totalMs.toInt(), easing = LinearEasing))
        }
        celebration.finish(play)
    }
    if (!isRunning) return
    Celebration(play = play, pieces = pieces, time = { time.value }, modifier = modifier)
}

@Composable
private fun Celebration(
    play: CelebrationPlay,
    pieces: List<Piece>,
    time: () -> Float,
    modifier: Modifier = Modifier,
) {
    val dp = LocalDensity.current.density
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    var circleCenter by remember { mutableStateOf(Offset.Unspecified) }
    val title = play.title

    Box(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
            .testTag(CELEBRATION_TEST_TAG)
            .onGloballyPositioned { origin = it.boundsInRoot().topLeft },
    ) {
        if (title != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(Scrim.copy(alpha = SCRIM_ALPHA * scrimFade(time())))
            }
            Boom(
                title = title,
                time = time,
                onCircleCenter = { circleCenter = it },
                modifier = Modifier.align(BoomAlignment),
            )
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Из кружка у одной хотелки, из центра у нескольких
            val from = if (title != null && circleCenter.isSpecified() && origin.isSpecified()) {
                circleCenter - origin
            } else {
                Offset(size.width / 2, size.height * BURST_HEIGHT_SHARE)
            }
            val t = time()
            pieces.forEach { drawPiece(it, from, t, dp) }
        }
    }
}

/** Кружок вырастает из маленького с поворотом и становится каплей, ниже «Сбылось!» и название. */
@Composable
private fun Boom(
    title: String,
    time: () -> Float,
    onCircleCenter: (Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val done = MaterialTheme.colorScheme.tertiary
    val onDone = MaterialTheme.colorScheme.onTertiary
    Column(
        modifier = modifier
            .widthIn(max = BoomWidth)
            .padding(horizontal = 16.dp)
            .graphicsLayer { alpha = scrimFade(time()) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(CircleSize)
                // Масштаб и поворот идут вокруг центра, он не сдвигается
                .onGloballyPositioned { onCircleCenter(it.boundsInRoot().center) }
                .graphicsLayer {
                    val p = BoomEasing.transform((time() / BOOM_MS).coerceIn(0f, 1f))
                    val scale = lerp(BOOM_START_SCALE, 1f, p) * (1f + PULSE_SCALE * pulse(time()))
                    scaleX = scale
                    scaleY = scale
                    rotationZ = BOOM_START_ROTATION * (1f - p)
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val morph = (time() / BOOM_MS).coerceIn(0f, 1f)
                drawPath(blobPath(size, morph), done)
            }
            Icon(
                painter = painterResource(R.drawable.ic_ms_check),
                contentDescription = null,
                tint = onDone,
                modifier = Modifier.size(52.dp),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Column(
            modifier = Modifier.graphicsLayer {
                val p = ((time() - TEXT_DELAY_MS) / TEXT_MS).coerceIn(0f, 1f)
                alpha = p
                translationY = (1f - p) * TEXT_RISE_DP * density
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.celebration_came_true),
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 26.sp, lineHeight = 32.sp),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Капля вздрагивает навстречу каждой следующей волне конфетти. */
private fun pulse(t: Float): Float = SingleConfetti.waves.drop(1).sumOf { (start, _) ->
    val u = (t - start) / PULSE_MS
    if (u in 0f..1f) sin(PI * u) else 0.0
}.toFloat()

/** Затемнение и надпись: быстро появляются, стоят и гаснут к концу. */
private fun scrimFade(t: Float): Float = when {
    t < FADE_IN_MS -> t / FADE_IN_MS
    t > FADE_OUT_START_MS -> (1f - (t - FADE_OUT_START_MS) / (BOOM_TOTAL_MS - FADE_OUT_START_MS)).coerceIn(0f, 1f)
    else -> 1f
}

/**
 * Капля с неровными углами, как `border-radius: 38% 62% 56% 44% / 48% 42% 58% 52%` в макете.
 * [morph] 0 — ровный круг, 1 — капля.
 */
private fun blobPath(size: Size, morph: Float): Path {
    fun r(target: Float) = lerp(HALF, target, morph)
    val w = size.width
    val h = size.height
    return Path().apply {
        addRoundRect(
            RoundRect(
                rect = Rect(Offset.Zero, size),
                topLeft = CornerRadius(w * r(BlobTopLeft.x), h * r(BlobTopLeft.y)),
                topRight = CornerRadius(w * r(BlobTopRight.x), h * r(BlobTopRight.y)),
                bottomRight = CornerRadius(w * r(BlobBottomRight.x), h * r(BlobBottomRight.y)),
                bottomLeft = CornerRadius(w * r(BlobBottomLeft.x), h * r(BlobBottomLeft.y)),
            ),
        )
    }
}

/** Бумажка конфетти: куда летит (в dp от точки вылета), размер, форма, цвет и время полёта. */
private class Piece(val flight: Flight, val look: PieceLook)

/** Полёт: когда вылетает и сколько летит, направление, дальность и насколько опускается, в dp. */
private class Flight(
    val startMs: Float,
    val lifeMs: Float,
    val angle: Float,
    val distanceDp: Float,
    val fallDp: Float,
)

/** Бумажка: размер, кружок или прямоугольник, цвет и поворот за полёт, °. */
private class PieceLook(
    val widthDp: Float,
    val heightDp: Float,
    val isRound: Boolean,
    val color: Color,
    val spin: Float,
)

/**
 * Как летят конфетти: волны (когда и сколько), время полёта, дальность и насколько опускаются.
 * Чем дольше полёт, тем медленнее: путь тот же, растянут во времени.
 */
private class ConfettiStyle(
    val waves: List<Pair<Float, Int>>,
    val lifeMinMs: Float,
    val lifeRangeMs: Float,
    val distanceMinDp: Float,
    val distanceRangeDp: Float,
    val fallDp: Float,
)

private fun confetti(random: Random, style: ConfettiStyle): List<Piece> =
    style.waves.flatMap { (startMs, count) -> List(count) { startMs } }.mapIndexed { i, startMs ->
        val width = PIECE_MIN_DP + random.nextFloat() * PIECE_RANGE_DP
        Piece(
            flight = Flight(
                startMs = startMs,
                lifeMs = style.lifeMinMs + random.nextFloat() * style.lifeRangeMs,
                angle = random.nextFloat() * 2 * PI.toFloat(),
                distanceDp = style.distanceMinDp + random.nextFloat() * style.distanceRangeDp,
                fallDp = style.fallDp,
            ),
            look = PieceLook(
                widthDp = width,
                heightDp = width * (ASPECT_MIN + random.nextFloat()),
                isRound = i % ROUND_EVERY == 0,
                color = ConfettiColors[i % ConfettiColors.size],
                spin = random.nextFloat() * MAX_SPIN,
            ),
        )
    }

/** Разлетаются во все стороны с замедлением и опускаются вниз, к концу полёта гаснут. */
private fun DrawScope.drawPiece(piece: Piece, from: Offset, t: Float, dp: Float) {
    val flight = piece.flight
    val look = piece.look
    val age = t - flight.startMs
    if (age < 0f || age >= flight.lifeMs) return
    val u = age / flight.lifeMs
    val p = PieceEasing.transform(u)
    val distance = flight.distanceDp * dp * p
    val center = from + Offset(cos(flight.angle) * distance, sin(flight.angle) * distance + flight.fallDp * dp * p)
    val color = look.color.copy(alpha = 1f - u)
    val pieceSize = Size(look.widthDp * dp, look.heightDp * dp)
    rotate(degrees = look.spin * p, pivot = center) {
        val topLeft = center - Offset(pieceSize.width / 2, pieceSize.height / 2)
        if (look.isRound) {
            drawOval(color, topLeft, pieceSize)
        } else {
            drawRoundRect(color, topLeft, pieceSize, CornerRadius(PIECE_CORNER_DP * dp))
        }
    }
}

private fun Offset.isSpecified() = this != Offset.Unspecified

internal const val CELEBRATION_TEST_TAG = "cameTrue.celebration"

/** Цвета конфетти из макета: хурма, персиковый, зелёный «Сбылось», жёлтый, мятный, розовый. */
private val ConfettiColors = listOf(
    Color(0xFFC2410C),
    Color(0xFFFFB595),
    Color(0xFF1B6B4F),
    Color(0xFFFBEBB5),
    Color(0xFF8AD6B3),
    Color(0xFFFADDE3),
)

/** Затемнение `rgba(20,12,8,.8)` в любой теме: конфетти и белый текст видны на нём всегда. */
private val Scrim = Color(0xFF140C08)
private const val SCRIM_ALPHA = 0.8f

/** Кружок чуть выше середины экрана, как в макете (44 % высоты). */
private val BoomAlignment = BiasAlignment(horizontalBias = 0f, verticalBias = -0.12f)
private val BoomWidth = 312.dp
private val CircleSize = 96.dp

/** Как `cubic-bezier(.3,1.5,.5,1)` в макете: с перелётом. */
private val BoomEasing = CubicBezierEasing(0.3f, 1.5f, 0.5f, 1f)
private val PieceEasing = CubicBezierEasing(0.15f, 0.7f, 0.3f, 1f)

private const val HALF = 0.5f

/** Радиусы углов капли в долях ширины (x) и высоты (y). */
private val BlobTopLeft = Offset(0.38f, 0.48f)
private val BlobTopRight = Offset(0.62f, 0.42f)
private val BlobBottomRight = Offset(0.56f, 0.58f)
private val BlobBottomLeft = Offset(0.44f, 0.52f)
private const val BOOM_MS = 900f
private const val BOOM_START_SCALE = 0.2f
private const val BOOM_START_ROTATION = -40f
private const val TEXT_DELAY_MS = 250f
private const val TEXT_MS = 350f
private const val TEXT_RISE_DP = 12f
private const val FADE_IN_MS = 200f
private const val FADE_OUT_START_MS = 2300f
private const val BOOM_TOTAL_MS = 2700f
private const val PULSE_MS = 260f
private const val PULSE_SCALE = 0.08f

private const val PIECE_MIN_DP = 6f
private const val PIECE_RANGE_DP = 7f
private const val ASPECT_MIN = 0.6f
private const val ROUND_EVERY = 3
private const val PIECE_CORNER_DP = 2f
private const val MAX_SPIN = 720f
private const val BURST_HEIGHT_SHARE = 0.425f

/** Одна хотелка: три волны, медленнее и дальше; капля вздрагивает на второй и третьей. */
private val SingleConfetti = ConfettiStyle(
    waves = listOf(0f to 60, 550f to 40, 1100f to 30),
    lifeMinMs = 1500f,
    lifeRangeMs = 800f,
    distanceMinDp = 140f,
    distanceRangeDp = 300f,
    fallDp = 320f,
)

/** Несколько сразу: одна волна, как в макете. */
private val ManyConfetti = ConfettiStyle(
    waves = listOf(0f to 60),
    lifeMinMs = 900f,
    lifeRangeMs = 500f,
    distanceMinDp = 120f,
    distanceRangeDp = 260f,
    fallDp = 240f,
)
