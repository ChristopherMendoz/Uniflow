package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v14 → v15: carga máxima de asignaturas por período en cada programa (issue #35). Añade una
 * columna opcional; los programas existentes quedan con `NULL` (sin límite).
 *
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration14To15 : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `student_program` ADD COLUMN `max_subjects_per_period` INTEGER")
    }
}
