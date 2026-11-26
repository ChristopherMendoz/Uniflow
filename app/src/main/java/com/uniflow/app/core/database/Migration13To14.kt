package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v13 → v14: convalidaciones (issue #27). Solo crea la tabla nueva y vacía con sus índices; no
 * modifica las existentes.
 *
 * El SQL reproduce el esquema exportado en `14.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration13To14 : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `credit_transfer` (`id` TEXT NOT NULL, `student_program_id` TEXT NOT NULL, `subject_id` TEXT NOT NULL, `source_institution` TEXT NOT NULL, `source_subject_name` TEXT, `resolution_date` INTEGER, `notes` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`student_program_id`) REFERENCES `student_program`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , FOREIGN KEY(`subject_id`) REFERENCES `subject`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_credit_transfer_student_program_id_subject_id` ON `credit_transfer` (`student_program_id`, `subject_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_credit_transfer_subject_id` ON `credit_transfer` (`subject_id`)",
        )
    }
}
