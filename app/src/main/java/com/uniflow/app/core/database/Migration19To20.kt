package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v19 → v20: requisito «cursar a la vez» (issue #122). `requirement_condition.kind` admite un
 * valor nuevo, `concurrent`; las tablas no cambian.
 *
 * La versión sube igualmente para que una app anterior, que no conoce ese valor, rechace un
 * respaldo de esta versión («esquema más nuevo») en vez de fallar al leerlo.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration19To20 : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) = Unit
}
