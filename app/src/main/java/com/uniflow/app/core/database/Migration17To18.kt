package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v17 → v18: recordatorio de tareas y exámenes (issue #41). Añade una columna opcional a cada
 * tabla; las tareas y exámenes existentes quedan con `NULL` (sin recordatorio).
 *
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration17To18 : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `task` ADD COLUMN `reminder_minutes` INTEGER")
        db.execSQL("ALTER TABLE `exam` ADD COLUMN `reminder_minutes` INTEGER")
    }
}
