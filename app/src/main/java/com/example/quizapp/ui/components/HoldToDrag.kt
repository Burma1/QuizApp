package com.example.quizapp.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange

/** Сколько нужно удерживать палец, чтобы начался перенос. */
const val HOLD_TO_DRAG_MILLIS = 1_000L

/**
 * Жест «удерживай, потом веди пальцем вверх-вниз».
 *
 * 1. Палец опускается и стоит на месте [holdMillis] (по умолчанию 1 с) → вызывается [onHoldStart].
 *    Если палец до этого отпустили или заметно сдвинули (обычная прокрутка списка) — жест не срабатывает,
 *    всё остальное (тап, прокрутка) работает как обычно.
 * 2. Пока палец не оторван, каждое его смещение по вертикали приходит в [onDrag] (в пикселях,
 *    «вниз» — положительное). События поглощаются, чтобы список не прокручивался и не срабатывал тап.
 * 3. Палец оторван (или жест прерван) → [onDragEnd]; cancelled = true, если жест прервался, а не завершился отпусканием.
 */
@Composable
fun Modifier.holdToDrag(
    key: Any?,
    enabled: Boolean = true,
    holdMillis: Long = HOLD_TO_DRAG_MILLIS,
    onHoldStart: () -> Unit,
    onDrag: (dy: Float) -> Unit,
    onDragEnd: (cancelled: Boolean) -> Unit
): Modifier {
    val startState = rememberUpdatedState(onHoldStart)
    val dragState = rememberUpdatedState(onDrag)
    val endState = rememberUpdatedState(onDragEnd)
    if (!enabled) return this
    return this.pointerInput(key, holdMillis) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = viewConfiguration.touchSlop

            // Фаза 1: ждём удержания без заметного сдвига.
            val abortedEarly = withTimeoutOrNull(holdMillis) {
                var aborted = false
                while (!aborted) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    aborted = when {
                        change == null -> true
                        change.changedToUp() -> true
                        (change.position - down.position).getDistance() > slop -> true
                        else -> false
                    }
                }
                true
            }
            // null — время вышло, а палец всё ещё на месте: удержание состоялось.
            if (abortedEarly != null) return@awaitEachGesture

            startState.value()

            // Фаза 2: перенос. onDragEnd вызывается ВСЕГДА (в finally): даже если жест оборвала отмена корутины
            // (экран закрыли, элемент ушёл из композиции), иначе экран остался бы в режиме переноса без сохранения.
            var cancelled = true
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null) break
                    if (change.changedToUpIgnoreConsumed()) {
                        change.consume()
                        cancelled = false
                        break
                    }
                    val dy = change.positionChange().y
                    if (dy != 0f) dragState.value(dy)
                    change.consume()
                }
            } finally {
                endState.value(cancelled)
            }
        }
    }
}
