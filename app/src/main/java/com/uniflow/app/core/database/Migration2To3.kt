package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v2 → v3: añade `student_program.day_shift` (horario de la modalidad diurna, issue #10).
 * Columna opcional: los programas existentes quedan sin horario indicado (NULL), sin
 * modificar ningún otro dato. Publicada: no modificar, crear una migración nueva.
 */
internal object Migration2To3 : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `student_program` ADD COLUMN `day_shift` TEXT")
    }
}
