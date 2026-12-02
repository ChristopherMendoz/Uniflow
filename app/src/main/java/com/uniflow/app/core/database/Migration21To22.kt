package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v21 → v22: requisitos propios de cada opción de una asignatura de elegir (issue #156).
 *
 * `requirement_group.elective_option`: la opción de la asignatura a la que pertenece esa
 * alternativa de requisitos; `NULL` en las alternativas normales, que valen para toda la asignatura.
 * Solo se añade una columna opcional: los requisitos existentes no cambian.
 */
internal object Migration21To22 : Migration(21, 22) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `requirement_group` ADD COLUMN `elective_option` TEXT")
    }
}
