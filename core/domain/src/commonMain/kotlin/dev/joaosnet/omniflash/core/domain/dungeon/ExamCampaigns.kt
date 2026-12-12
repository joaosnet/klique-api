package dev.joaosnet.omniflash.core.domain.dungeon

import dev.joaosnet.omniflash.core.domain.game.Heroes
import dev.joaosnet.omniflash.core.domain.quiz.Campaigns
import dev.joaosnet.omniflash.core.domain.quiz.Question
import dev.joaosnet.omniflash.core.domain.quiz.QuestionAttempt
import kotlinx.datetime.LocalTime
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random

/** Formato das salas. */
enum class ExamFormat { MULTIPLA, CERTO_ERRADO }

/** Uma Run de Campanha no formato de uma prova real. */
enum class ExamCampaign(
    val id: String,
    val label: String,
    val emoji: String,
    val board: String,
    val format: ExamFormat,
    /** Salas da prova inteira. */
    val officialRooms: Int,
    /** Questões de TI na prova inteira. */
    val officialTi: Int,
) {
    ALEPA("alepa", "ALEPA · Cargo 05", "🏛️", "CETAP", ExamFormat.MULTIPLA, 50, 20),
    SEFAZ_AL("sefaz-al", "SEFAZ-AL · AFTE", "🧾", "Cebraspe", ExamFormat.CERTO_ERRADO, 160, 50),
    TCE_GO("tce-go", "TCE-GO · TI B02", "🖥️", "FCC", ExamFormat.MULTIPLA, 70, 45),
    ;

    val stage: String get() = "camp:$id"

    companion object {
        fun of(id: String?): ExamCampaign? = entries.firstOrNull { it.id == id }
        /** Stage da Run ("camp:alepa") -> campanha. */
        fun ofStage(stage: String): ExamCampaign? = if (stage.startsWith("camp:")) of(stage.removePrefix("camp:")) else null
    }
}

/** Tamanho da Run de Campanha: a prova inteira ou uma fração dela (linhas de corte proporcionais). */
enum class ExamSize(val label: String, val fraction: Double) {
    COMPLETA("Prova inteira", 1.0),
    METADE("Metade", 0.5),
    MINI("Mini (1/4)", 0.25),
}

/** Uma sala da campanha: a questão, se é de TI e, no Cebraspe, a parte (1 ou 2). */
data class CampaignRoom(val question: Question, val ti: Boolean, val part: Int)

/** Resultado de uma sala, para o placar da prova. */
data class CampaignResult(val ti: Boolean, val part: Int, val correct: Boolean?)

/** Placar no formato da banca. */
data class ExamScore(
    val headline: String,
    val cutoffLine: String,
    val passed: Boolean,
    val extra: String,
)

object ExamCampaigns {
    /** Buff Despertar: Run do TCE-GO começada entre 07h30 e 11h30 ganha +25% de pontos. */
    val BUFF_START = LocalTime(7, 30)
    val BUFF_END = LocalTime(11, 30)
    const val BUFF_FACTOR = 1.25
    const val TI_DAMAGE = 2.0
    const val ALEPA_POINT = 0.2
    const val TCE_TARGET = 0.75

    fun isTi(subject: String): Boolean = Heroes.classFor(subject).name == "Ciber-Ronin"

    /** Parte 2 do Cebraspe (SEFAZ-AL): conhecimentos específicos (TI, tributário, contabilidade, auditoria). */
    fun isSpecific(subject: String): Boolean {
        val k = " ${Heroes.key(subject)} "
        return isTi(subject) || listOf("tribut", "fiscal", "contab", "auditoria", "custos", "icms").any { it in k }
    }

    fun buff(campaign: ExamCampaign, start: LocalTime): Boolean =
        campaign == ExamCampaign.TCE_GO && start >= BUFF_START && start <= BUFF_END

    fun rooms(campaign: ExamCampaign, size: ExamSize): Int = ceil(campaign.officialRooms * size.fraction).toInt()

    /**
     * Monta as salas: a parte de TI na proporção da prova, o resto das outras matérias; fracas e novas primeiro.
     * Faltando TI, completa com o resto (e vice-versa). No Cebraspe, questão de A a E vira item de Certo/Errado.
     */
    fun plan(
        campaign: ExamCampaign, questions: List<Question>, attempts: List<QuestionAttempt>, size: ExamSize, random: Random = Random,
    ): List<CampaignRoom> {
        val target = rooms(campaign, size).coerceAtMost(questions.size)
        if (target == 0) return emptyList()
        val ordered = Campaigns.survivalQuestions(questions, attempts, random)
        val (ti, rest) = ordered.partition { isTi(it.subject) }
        val tiWanted = (target.toDouble() * campaign.officialTi / campaign.officialRooms).roundToInt()
        val tiPick = ti.take(tiWanted)
        val restPick = rest.take(target - tiPick.size)
        val fill = (ti.drop(tiPick.size) + rest.drop(restPick.size)).take(target - tiPick.size - restPick.size)
        val picked = (tiPick + restPick + fill).shuffled(random)
        return picked.map { q ->
            val room = if (campaign.format == ExamFormat.CERTO_ERRADO) judge(q, random) else q
            CampaignRoom(room, isTi(q.subject), if (isSpecific(q.subject)) 2 else 1)
        }.sortedBy { it.part }
    }

    /** Questão de A a E vira item de julgamento: "esta alternativa responde à questão?" (Certo/Errado). */
    fun judge(q: Question, random: Random = Random): Question {
        if (q.options.size == 2) return q
        val pick = if (random.nextBoolean()) q.answer else q.options.indices.filter { it != q.answer }.random(random)
        return q.copy(
            stem = q.stem + "\n\nJulgue o item: a alternativa abaixo responde corretamente ao que a questão pede.\n\n“" +
                q.options[pick] + "”",
            options = listOf("Certo", "Errado"),
            answer = if (pick == q.answer) 0 else 1,
        )
    }

    /** Linha de corte proporcional ao tamanho da Run (arredonda para cima). */
    fun scaled(value: Int, rooms: Int, official: Int): Int = ceil(value.toDouble() * rooms / official - 1e-9).toInt()

    /** [tiPlanned] = salas de TI da Run (o TCE-GO usa para o máximo de pontos). */
    fun score(campaign: ExamCampaign, results: List<CampaignResult>, rooms: Int, tiPlanned: Int): ExamScore = when (campaign) {
        ExamCampaign.ALEPA -> {
            val right = results.count { it.correct == true }
            val grade = right * 10.0 / rooms.coerceAtLeast(1)
            val cut = scaled(30, rooms, 50)
            ExamScore(
                headline = "Nota ${fmt1(grade)}/10 · ${right}/$rooms",
                cutoffLine = "Corte $right/$cut (6,0)",
                passed = right >= cut,
                extra = "TI ${results.count { it.ti && it.correct == true }}/$tiPlanned · 1º desempate",
            )
        }
        ExamCampaign.SEFAZ_AL -> {
            fun net(part: Int?) = results.filter { part == null || it.part == part }
                .sumOf { r -> when (r.correct) { true -> 1; false -> -1; null -> 0 }.toInt() }
            val p1 = net(1)
            val p2 = net(2)
            val total = p1 + p2
            val c1 = scaled(12, rooms, 160)
            val c2 = scaled(30, rooms, 160)
            val ct = scaled(48, rooms, 160)
            val tiNet = results.filter { it.ti }.sumOf { r -> when (r.correct) { true -> 1; false -> -1; null -> 0 }.toInt() }
            ExamScore(
                headline = "Líquida $total · P1 $p1 · P2 $p2",
                cutoffLine = "Corte P1≥$c1 · P2≥$c2 · Total≥$ct",
                passed = p1 >= c1 && p2 >= c2 && total >= ct,
                extra = "TI na P2: $tiNet líquida",
            )
        }
        ExamCampaign.TCE_GO -> {
            val pts = results.sumOf { r -> if (r.correct == true) (if (r.ti) 2 else 1) else 0 }
            // Máximo da Run: o que as salas planejadas valem (TI vale 2).
            val max = rooms + tiPlanned
            val target = ceil(max * TCE_TARGET - 1e-9).toInt()
            ExamScore(
                headline = "$pts/$max pts (TI vale 2)",
                cutoffLine = "Meta $pts/$target (75%)",
                passed = pts >= target,
                extra = "TI ${results.count { it.ti && it.correct == true }}/$tiPlanned · Dano 2x em TI",
            )
        }
    }

    private fun fmt1(x: Double): String {
        val r = (x * 10).roundToInt()
        return "${r / 10},${r % 10}"
    }
}
