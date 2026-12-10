package dev.joaosnet.omniflash.core.domain

import dev.joaosnet.omniflash.core.domain.model.SrsState
import dev.joaosnet.omniflash.core.domain.srs.Sm2
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Sm2Test {
    private val today = LocalDate(2026, 1, 10)

    @Test
    fun sequenciaDeAcertosSegueUmSeisEDepoisMultiplica() {
        var s = SrsState(dueDate = today)
        s = Sm2.review(s, 5, today)
        assertEquals(1, s.intervalDays)
        s = Sm2.review(s, 5, today)
        assertEquals(6, s.intervalDays)
        val ef = s.easiness
        s = Sm2.review(s, 5, today)
        assertEquals(kotlin.math.round(6 * ef).toInt(), s.intervalDays)
        assertEquals(today.plusDays(s.intervalDays), s.dueDate)
    }

    @Test
    fun erroVoltaParaAmanhaEZeraRepeticoes() {
        val s = Sm2.review(SrsState(2.5, 15, 4, today), Sm2.QUALITY_WRONG, today)
        assertEquals(0, s.repetitions)
        assertEquals(1, s.intervalDays)
        assertEquals(LocalDate(2026, 1, 11), s.dueDate)
        assertTrue(s.easiness < 2.5)
    }

    @Test
    fun facilidadeNuncaCaiAbaixoDoPiso() {
        var s = SrsState(dueDate = today)
        repeat(20) { s = Sm2.review(s, 0, today) }
        assertEquals(Sm2.MIN_EASINESS, s.easiness)
    }

    private fun LocalDate.plusDays(n: Int) =
        kotlinx.datetime.LocalDate.fromEpochDays(this.toEpochDays() + n)
}
