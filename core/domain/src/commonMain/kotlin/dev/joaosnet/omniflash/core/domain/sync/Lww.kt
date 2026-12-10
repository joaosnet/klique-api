package dev.joaosnet.omniflash.core.domain.sync

/**
 * "Último que grava vence" por registro: de uma lista remota, devolve só o que é novo
 * ou mais recente do que a cópia local (pelo carimbo updated_at). Empate fica com o local.
 */
object Lww {
    fun <T> newerRemote(
        local: Collection<T>,
        remote: Collection<T>,
        id: (T) -> String,
        updatedAt: (T) -> Long,
    ): List<T> {
        val localById = local.associateBy(id)
        // Se o arquivo remoto tiver o mesmo id repetido, vale o mais recente.
        val remoteById = remote.groupBy(id).mapValues { (_, list) -> list.maxBy(updatedAt) }
        return remoteById.values.filter { r ->
            val l = localById[id(r)]
            l == null || updatedAt(r) > updatedAt(l)
        }
    }
}

/** Compara versões "1.2.3" (ignora sufixos como "-beta"). */
object Versions {
    fun isNewer(candidate: String, current: String): Boolean {
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun parts(v: String): List<Int> =
        v.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
}
