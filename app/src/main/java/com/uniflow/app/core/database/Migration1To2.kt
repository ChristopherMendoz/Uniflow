package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 → v2: añade `student_program` (issue #9). Solo crea tablas nuevas; no toca
 * `student_profile`, por lo que el perfil existente se conserva.
 *
 * El SQL reproduce exactamente el esquema exportado en `app/schemas/.../2.json`; Room valida
 * la coincidencia al abrir la base. Publicada: no modificar, crear una migración nueva.
 */
internal object Migration1To2 : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `student_program` (" +
                "`id` TEXT NOT NULL, " +
                "`student_id` TEXT NOT NULL, " +
                "`custom_program_name` TEXT, " +
                "`study_mode` TEXT NOT NULL, " +
                "`status` TEXT NOT NULL, " +
                "`start_date` INTEGER, " +
                "`expected_end_date` INTEGER, " +
                "`created_at` INTEGER NOT NULL, " +
                "`updated_at` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`student_id`) REFERENCES `student_profile`(`id`) " +
                "ON UPDATE RESTRICT ON DELETE RESTRICT )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_student_program_student_id` " +
                "ON `student_program` (`student_id`)",
        )
    }
}
