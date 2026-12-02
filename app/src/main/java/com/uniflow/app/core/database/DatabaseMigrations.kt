package com.uniflow.app.core.database

import androidx.room.migration.Migration

/**
 * Registro de migraciones explícitas, en orden.
 *
 * Al pasar de la versión N a N+1: añadir aquí `Migration(N, N + 1)`, exportar el nuevo esquema
 * y cubrirla en `DatabaseMigrationTest`. No modificar migraciones ya publicadas.
 */
object DatabaseMigrations {
    val ALL: Array<Migration> = arrayOf(
        Migration1To2,
        Migration2To3,
        Migration3To4,
        Migration4To5,
        Migration5To6,
        Migration6To7,
        Migration7To8,
        Migration8To9,
        Migration9To10,
        Migration10To11,
        Migration11To12,
        Migration12To13,
        Migration13To14,
        Migration14To15,
        Migration15To16,
        Migration16To17,
        Migration17To18,
        Migration18To19,
        Migration19To20,
        Migration20To21,
        Migration21To22,
    )
}
