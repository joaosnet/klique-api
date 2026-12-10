package dev.joaosnet.omniflash.core.domain.plan

/** Plano usado quando a nota do Mentor não tem o dia. Também define as missões do baú nesses dias. */
object DefaultPlan {
    val minimo = listOf(
        "Revisar os cards vencidos (aba Revisar)",
        "10 questões cronometradas da matéria mais fraca",
        "Ler 1 resumo ou mapa mental",
        "Anotar a causa e a regra de 1 linha de cada erro",
    )
    val cheio = minimo + listOf(
        "Teoria da matéria de maior peso",
        "30 questões da banca no ritmo da prova",
        "Revisão ativa / lei seca",
    )
}
