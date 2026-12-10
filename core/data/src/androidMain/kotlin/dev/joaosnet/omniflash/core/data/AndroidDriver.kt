package dev.joaosnet.omniflash.core.data

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dev.joaosnet.omniflash.core.data.db.OmniDatabase

fun createAndroidDriver(context: Context): SqlDriver =
    AndroidSqliteDriver(OmniDatabase.Schema, context, "omniflash.db")
