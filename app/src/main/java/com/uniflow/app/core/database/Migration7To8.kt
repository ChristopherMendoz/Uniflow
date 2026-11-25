package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v7 → v8: pensum adoptado por cada programa (issue #17).
 * Solo crea la tabla nueva y vacía: los programas existentes quedan sin pensum asociado, que es
 * un estado válido (la app ofrecerá adoptar o crear uno).
 *
 * El SQL reproduce el esquema exportado en `8.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration7To8 : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `student_curriculum` (`id` TEXT NOT NULL, `student_program_id` TEXT NOT NULL, " +
                "`curriculum_version_id` TEXT NOT NULL, `adopted_at` INTEGER NOT NULL, `ended_at` INTEGER, " +
                "`active_flag` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`student_program_id`) REFERENCES `student_program`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , " +
                "FOREIGN KEY(`curriculum_version_id`) REFERENCES `curriculum_version`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_student_curriculum_student_program_id_active_flag` " +
                "ON `student_curriculum` (`student_program_id`, `active_flag`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_student_curriculum_curriculum_version_id` " +
                "ON `student_curriculum` (`curriculum_version_id`)",
        )
    }
}
