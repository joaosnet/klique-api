package dev.joaosnet.omniflash.core.data

/** Um arquivo CSV lido do disco, do Drive ou do seletor de arquivos. */
data class CsvFile(val name: String, val text: String)

/** De onde vêm os CSVs do Gran em cada plataforma. */
interface GranCsvSource {
    /** Texto curto mostrado na tela (ex.: a pasta configurada). Nulo se não houver leitura automática. */
    val autoLoadLabel: String?

    /** Lê sozinho os CSVs de uma pasta conhecida (desktop). */
    suspend fun autoLoad(): List<CsvFile>

    /** Pede ao usuário para escolher um ou mais CSVs. Lista vazia se ele cancelar. */
    suspend fun pick(): List<CsvFile>
}
