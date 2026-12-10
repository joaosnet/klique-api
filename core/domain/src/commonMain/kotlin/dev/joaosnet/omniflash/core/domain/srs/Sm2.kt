package dev.joaosnet.omniflash.core.domain.srs

import dev.joaosnet.omniflash.core.domain.model.SrsState
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.math.max
import kotlin.math.roundToInt

/** SuperMemo-2, igual ao OmniFlash antigo. Nota de 0 (esqueci) a 5 (perfeito). */
object Sm2 {
    const val QUALITY_WRONG = 2
    const val QUALITY_RIGHT = 4
    const val MIN_EASINESS = 1.3

    fun review(state: SrsState, quality: Int, today: LocalDate): SrsState {
        val q = quality.coerceIn(0, 5)
        val easiness = max(MIN_EASINESS, state.easiness + 0.1 - (5 - q) * (0.08 + (5 - q) * 0.02))
        if (q < 3) {
            return SrsState(easiness, intervalDays = 1, repetitions = 0, dueDate = today.plus(1, DateTimeUnit.DAY))
        }
        val interval = when (state.repetitions) {
            0 -> 1
            1 -> 6
            else -> max(1, (state.intervalDays * state.easiness).roundToInt())
        }
        return SrsState(easiness, interval, state.repetitions + 1, today.plus(interval, DateTimeUnit.DAY))
    }
}
