package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v12 → v13: parte del año de cada período académico real (issue #92). Añade una columna opcional;
 * los períodos existentes quedan con `NULL` (sin indicar), es decir, sin restricción de oferta.
 *
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration12To13 : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `academic_period` ADD COLUMN `term_of_year` INTEGER")
    }
}
