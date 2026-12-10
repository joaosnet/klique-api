package dev.joaosnet.omniflash.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.joaosnet.omniflash.core.data.db.OmniDatabase
import java.io.File
import java.util.Properties

/** Banco em arquivo (cria e migra sozinho). Passe null para um banco em memória (testes). */
fun createDesktopDriver(file: File?): SqlDriver {
    val url = if (file == null) JdbcSqliteDriver.IN_MEMORY else "jdbc:sqlite:${file.absolutePath}"
    file?.parentFile?.mkdirs()
    return JdbcSqliteDriver(url, Properties(), OmniDatabase.Schema)
}
