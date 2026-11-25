package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v9 → v10: períodos académicos reales de cada programa (issue #24). Solo crea la tabla nueva y
 * vacía con su índice; no modifica las existentes.
 *
 * El SQL reproduce el esquema exportado en `10.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration9To10 : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `academic_period` (`id` TEXT NOT NULL, `student_program_id` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `period_type` TEXT NOT NULL, `start_date` INTEGER, `end_date` INTEGER, " +
                "`status` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`student_program_id`) REFERENCES `student_program`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_academic_period_student_program_id_name` " +
                "ON `academic_period` (`student_program_id`, `name`)",
        )
    }
}
