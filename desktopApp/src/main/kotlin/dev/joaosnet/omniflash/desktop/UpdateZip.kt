package dev.joaosnet.omniflash.desktop

import java.io.File
import java.util.zip.ZipInputStream

/** Peças da atualização sozinha no Windows: extrair o zip da release e o script que troca os arquivos. */
object UpdateZip {
    /** Extrai o zip (aceita "\" ou "/" nos nomes) sem deixar nada escapar da pasta [to]. */
    fun extract(zip: File, to: File) {
        to.mkdirs()
        val base = to.canonicalFile
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            while (true) {
                val entry = zin.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                val out = File(base, name).canonicalFile
                require(out.path.startsWith(base.path + File.separator)) { "caminho inválido no zip: $name" }
                if (entry.isDirectory || name.endsWith("/")) {
                    out.mkdirs()
                } else {
                    out.parentFile.mkdirs()
                    out.outputStream().use { zin.copyTo(it) }
                }
            }
        }
    }

    /** Pasta extraída que tem OmniFlash.exe, app e runtime (o zip traz "OmniFlash\..."). */
    fun appRoot(dir: File): File? =
        dir.walkTopDown().maxDepth(3).firstOrNull {
            it.isDirectory && File(it, "OmniFlash.exe").isFile && File(it, "app").isDirectory && File(it, "runtime").isDirectory
        }

    private fun q(f: File) = "'" + f.absolutePath.replace("'", "''") + "'"

    /**
     * Espera todo processo que roda de [target] fechar (até 2 min), espelha [source] em [target] com robocopy,
     * abre o app de novo e apaga a pasta temporária [work]. Se a cópia falhar, abre o app antigo assim mesmo.
     */
    fun script(source: File, target: File, work: File): String = """
        |${'$'}src = ${q(source)}
        |${'$'}dst = ${q(target)}
        |${'$'}work = ${q(work)}
        |${'$'}deadline = (Get-Date).AddMinutes(2)
        |while ((Get-Process -ErrorAction SilentlyContinue | Where-Object { ${'$'}_.Path -and ${'$'}_.Path.StartsWith(${'$'}dst + '\', [StringComparison]::OrdinalIgnoreCase) }) -and (Get-Date) -lt ${'$'}deadline) {
        |    Start-Sleep -Milliseconds 500
        |}
        |Start-Sleep -Seconds 1
        |robocopy ${'$'}src ${'$'}dst /MIR /R:10 /W:1 /NFL /NDL /NJH /NJS /NP | Out-Null
        |"robocopy exit ${'$'}LASTEXITCODE"
        |Start-Process -FilePath (Join-Path ${'$'}dst 'OmniFlash.exe')
        |Start-Sleep -Seconds 2
        |Set-Location ${'$'}env:TEMP
        |Remove-Item -LiteralPath (Join-Path ${'$'}work 'new') -Recurse -Force -ErrorAction SilentlyContinue
        |Remove-Item -LiteralPath (Join-Path ${'$'}work 'OmniFlash.zip') -Force -ErrorAction SilentlyContinue
        |""".trimMargin()
}
