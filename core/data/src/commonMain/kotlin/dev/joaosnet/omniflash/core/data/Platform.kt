package dev.joaosnet.omniflash.core.data

import dev.joaosnet.omniflash.core.domain.game.Sfx

/**
 * Arquivo de sincronização numa pasta do Google Drive que é só do app.
 * Desktop: pasta do Drive espelhada no PC. Android: arquivo escolhido pelo seletor do sistema.
 */
interface SyncTarget {
    /** Onde está o arquivo (para mostrar na tela). Nulo se ainda não foi configurado. */
    val label: String?

    /** Texto do arquivo, ou nulo se ele ainda não existe. */
    suspend fun read(): String?

    suspend fun write(text: String)

    /** Android: abre o seletor para criar ou escolher o arquivo. Desktop: não faz nada. */
    suspend fun configure(createNew: Boolean): Boolean = false
    val canConfigure: Boolean get() = false
}

/** Nota do plano diário (somente leitura). Só existe onde há acesso às notas (desktop). */
fun interface PlanNoteSource {
    suspend fun read(): String?
}

/** Coisas de cada plataforma que a tela precisa. */
interface AppPlatform {
    val versionName: String
    /** Nome curto deste aparelho, vai no arquivo de sync. */
    val deviceName: String
    fun openUrl(url: String)
    /** GET simples (para ver a última versão no GitHub). */
    suspend fun httpGet(url: String): String
    /** Arquivo da release que serve para esta plataforma (APK no Android, ZIP portátil no Windows). */
    val updateAssetSuffix: String get() = ".apk"
    /** Toca um som curto do jogo (sem bloquear). */
    fun play(sfx: Sfx) {}
    /** Sabe instalar a versão nova sozinho (Windows). No Android o botão só baixa o APK. */
    val canSelfUpdate: Boolean get() = false
    /** Baixa e prepara a troca; devolve true se o app deve fechar para terminar ([quit]). */
    suspend fun installUpdate(update: AppUpdate): Boolean = false
    /** Fecha o app do jeito normal (sincroniza antes). */
    fun quit() {}
}

object NoSync : SyncTarget {
    override val label: String? = null
    override suspend fun read(): String? = null
    override suspend fun write(text: String) = Unit
}
