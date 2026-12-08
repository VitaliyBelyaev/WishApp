package ru.vitaliy.belyaev.wishapp.ui.core.snackbar

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import ru.vitaliy.belyaev.wishapp.ui.core.findActivity
import ru.vitaliy.belyaev.wishapp.ui.theme.AppThemeExtras
import ru.vitaliy.belyaev.wishapp.ui.theme.WishAppElevation
import ru.vitaliy.belyaev.wishapp.ui.theme.WishAppSpacing
import ru.vitaliy.belyaev.wishapp.ui.theme.label
import ru.vitaliy.belyaev.wishapp.ui.theme.tokenShadow

/**
 * Показывает сообщения из [messages] в [hostState]. Новое сообщение сразу заменяет текущее,
 * а заменённое считается подтверждённым: у него вызывается `onDismiss`.
 *
 * [sticky] — снэкбар без срока, например «Обновление загружено · Перезапустить». Он висит, пока
 * его не смахнут (`onDismiss`) или не нажмут кнопку (`onAction`). Сообщение из [messages] его только
 * прячет, без вызовов, и после этого он показывается снова.
 *
 * [carryOver] переносит недосмотренное сообщение через пересоздание активити: старый хост
 * кладёт его туда вместо подтверждения, новый показывает первым, с полным сроком.
 */
@Composable
fun CollectAppSnackMessages(
    messages: Flow<AppSnackMessage>,
    hostState: SnackbarHostState,
    carryOver: SnackCarryOver,
    sticky: AppSnackMessage? = null,
) {
    var isMessageShowing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(messages, hostState, carryOver) {
        val effectScope = this
        val withCarried = flow {
            carryOver.take()?.let { emit(it) }
            emitAll(messages)
        }
        withCarried.collectLatest { message ->
            var isResolved = false
            // Перезапуск эффекта ниже отменяет показ sticky и освобождает очередь хоста
            isMessageShowing = true
            try {
                val result = hostState.showWithTimeout(message)
                isResolved = true
                if (result == SnackbarResult.ActionPerformed) {
                    message.onAction?.invoke()
                } else {
                    message.onDismiss?.invoke()
                }
            } finally {
                // Активити пересоздаётся: сообщение покажет новый хост. Иначе collectLatest отменил
                // показ ради нового сообщения или приложение закрыли: действие подтверждено
                val isRecreating = !effectScope.isActive &&
                    context.findActivity()?.isChangingConfigurations == true
                when {
                    isResolved -> Unit
                    isRecreating -> carryOver.put(message)
                    else -> message.onDismiss?.invoke()
                }
                isMessageShowing = false
            }
        }
    }
    LaunchedEffect(sticky, hostState, isMessageShowing) {
        if (sticky == null || isMessageShowing) return@LaunchedEffect
        val result = hostState.showSnackbar(
            message = sticky.text,
            actionLabel = sticky.actionLabel,
            duration = SnackbarDuration.Indefinite,
        )
        if (result == SnackbarResult.ActionPerformed) {
            sticky.onAction?.invoke()
        } else {
            sticky.onDismiss?.invoke()
        }
    }
}

/**
 * Показывает [message] и ждёт, чем кончится. Снэкбар с отменой по умолчанию висит 6 секунд:
 * свои сроки Material — 4 и 10. Своё время отсчитываем сами и закрываем снэкбар без срока,
 * это то же, что он ушёл сам.
 */
private suspend fun SnackbarHostState.showWithTimeout(message: AppSnackMessage): SnackbarResult {
    val millis = message.durationMillis
        ?: if (message.duration == null && message.actionLabel != null) UNDO_SNACK_MILLIS else null
    val duration = if (millis != null) SnackbarDuration.Indefinite else message.duration ?: SnackbarDuration.Short
    val show = suspend { showSnackbar(message = message.text, actionLabel = message.actionLabel, duration = duration) }
    return if (millis != null) withTimeoutOrNull(millis) { show() } ?: SnackbarResult.Dismissed else show()
}

/**
 * Единственный снэкбар нового вида: `inverse`, кнопка `inverse-accent`, тень дока.
 * Смахивается в любую сторону: это то же, что снэкбар закрылся сам, действие подтверждено.
 */
@Composable
fun AppSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        // Своё состояние смахивания у каждого сообщения, иначе следующее появлялось бы уже смахнутым
        key(data) {
            SwipeToDismissBox(
                state = rememberSwipeToDismissBoxState(),
                backgroundContent = {},
                onDismiss = { data.dismiss() },
            ) {
                AppSnackbar(data)
            }
        }
    }
}

/**
 * Свой снэкбар вместо `Snackbar` из Material: тот ставит текст по базовой линии, и у текста
 * в три строки сверху отступ выходил больше, чем снизу. Здесь отступы равные при любом числе строк.
 */
@Composable
private fun AppSnackbar(data: SnackbarData) {
    val shape = MaterialTheme.shapes.medium
    val actionLabel = data.visuals.actionLabel
    Surface(
        modifier = Modifier
            .padding(horizontal = WishAppSpacing.s3)
            .widthIn(max = 560.dp)
            .tokenShadow(shape, WishAppElevation.dock(AppThemeExtras.isDark)),
        shape = shape,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = SnackMinHeight)
                .padding(
                    start = WishAppSpacing.s4,
                    end = if (actionLabel !=
                        null
                    ) {
                        WishAppSpacing.s2
                    } else {
                        WishAppSpacing.s4
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = data.visuals.message,
                style = MaterialTheme.typography.label.copy(fontWeight = FontWeight.Medium),
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = SnackTextVerticalPadding),
            )
            if (actionLabel != null) {
                TextButton(onClick = { data.performAction() }) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.label.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.inversePrimary,
                    )
                }
            }
        }
    }
}

private val SnackMinHeight = 48.dp
private val SnackTextVerticalPadding = 14.dp

/** Сколько висит снэкбар с «Вернуть», если время не задано. */
private const val UNDO_SNACK_MILLIS = 6_000L
