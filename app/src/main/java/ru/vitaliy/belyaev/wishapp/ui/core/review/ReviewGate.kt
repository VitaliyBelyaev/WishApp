package ru.vitaliy.belyaev.wishapp.ui.core.review

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.UUID

/**
 * Сообщает приложению, что запрос оценки сейчас некстати: `(ключ, мешает ли)`. Новый вид подставляет
 * `AppActivityViewModel.setReviewBlocked`, по умолчанию ничего не делает.
 */
val LocalReviewGate = staticCompositionLocalOf<(key: String, blocked: Boolean) -> Unit> { { _, _ -> } }

/**
 * Пока [active] и пока этот кусок интерфейса на экране, окно оценки Google Play не появится: оно
 * дождётся, когда закроются шторка, панель новой хотелки или снэкбар с «Вернуть».
 */
@Composable
fun BlockReviewWhile(active: Boolean) {
    val gate by rememberUpdatedState(LocalReviewGate.current)
    val key = remember { UUID.randomUUID().toString() }
    DisposableEffect(active) {
        gate(key, active)
        onDispose { gate(key, false) }
    }
}
