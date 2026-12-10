package dev.joaosnet.omniflash.core.domain

import dev.joaosnet.omniflash.core.domain.csv.CsvReader
import dev.joaosnet.omniflash.core.domain.csv.GranCsvParser
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Dados fictícios: nada de dados reais de estudo no repositório.
class GranCsvParserTest {
    private val header = "uid,data,hora,questao_id,disciplina,assunto,banca,ano,acertou,causa,aparelho,link"

    @Test
    fun lePorCabecalhoComAspasEVirgulas() {
        val csv = """
            $header
            u1,2026-01-10,15:30,111,Português,"Vozes (ativa, passiva)",Banca X,2025,nao,Falta de atenção,pc,https://exemplo/111
            u2,2026-01-10,15:35,222,Informática,SQL,Banca X,2025,sim,,celular,https://exemplo/222
        """.trimIndent()
        val result = GranCsvParser.parse(csv)
        assertEquals(2, result.attempts.size)
        val first = result.attempts[0]
        assertEquals("Vozes (ativa, passiva)", first.subject)
        assertFalse(first.correct)
        assertEquals("Falta de atenção", first.cause)
        assertEquals(2025, first.year)
        assertTrue(result.attempts[1].correct)
    }

    @Test
    fun converteHoraUtcParaBelemMudandoODia() {
        val csv = "$header\nu1,2026-01-10,01:15,111,Port,Crase,B,2025,nao,,pc,l"
        val a = GranCsvParser.parse(csv).attempts.single()
        assertEquals(LocalDate(2026, 1, 9), a.date)
        assertEquals(LocalTime(22, 15), a.time)
    }

    @Test
    fun aceitaColunasExtrasHoraVaziaEBom() {
        val csv = "﻿$header,sessao,concurso,tempo_s\r\nh1,2026-01-05,,333,Port,Crase,,,nao,Lacuna teórica,importado,l,SIM-01,TESTE,95\r\n"
        val a = GranCsvParser.parse(csv).attempts.single()
        assertNull(a.time)
        assertNull(a.year)
        assertEquals(LocalDate(2026, 1, 5), a.date)
        assertEquals("SIM-01", a.session)
        assertEquals("TESTE", a.contest)
        assertEquals(95, a.timeSeconds)
    }

    @Test
    fun pulaLinhasInvalidas() {
        val csv = "$header\nu1,data-ruim,,111,P,A,B,2025,nao,,pc,l\nu2,2026-01-01,,,P,A,B,2025,nao,,pc,l\nu3,2026-01-01,,9,P,A,B,2025,talvez,,pc,l"
        val result = GranCsvParser.parse(csv)
        assertEquals(0, result.attempts.size)
        assertEquals(3, result.skippedLines)
    }

    @Test
    fun recusaCsvSemColunasObrigatorias() {
        assertFailsWith<IllegalArgumentException> { GranCsvParser.parse("a,b\n1,2") }
    }

    @Test
    fun csvReaderLidaComAspasDuplasEQuebraDeLinhaNoCampo() {
        val rows = CsvReader.parse("a,b\n\"diz \"\"oi\"\"\",\"linha1\nlinha2\"\n")
        assertEquals(listOf("diz \"oi\"", "linha1\nlinha2"), rows[1])
    }
}
