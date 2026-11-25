package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v10 → v11: registro académico e historial de intentos (issue #25). Solo crea las dos tablas
 * nuevas y vacías con sus índices; no modifica las existentes. Las asignaturas sin registro
 * quedan pendientes, que es el estado correcto mientras no se registren intentos.
 *
 * El SQL reproduce el esquema exportado en `11.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration10To11 : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `academic_record` (`id` TEXT NOT NULL, `student_program_id` TEXT NOT NULL, " +
                "`subject_id` TEXT NOT NULL, `current_status` TEXT NOT NULL, `created_at` INTEGER NOT NULL, " +
                "`updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`student_program_id`) REFERENCES `student_program`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , " +
                "FOREIGN KEY(`subject_id`) REFERENCES `subject`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_academic_record_student_program_id_subject_id` " +
                "ON `academic_record` (`student_program_id`, `subject_id`)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_academic_record_subject_id` ON `academic_record` (`subject_id`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `course_attempt` (`id` TEXT NOT NULL, `academic_record_id` TEXT NOT NULL, " +
                "`academic_period_id` TEXT, `attempt_number` INTEGER NOT NULL, `status` TEXT NOT NULL, `notes` TEXT, " +
                "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`academic_record_id`) REFERENCES `academic_record`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , " +
                "FOREIGN KEY(`academic_period_id`) REFERENCES `academic_period`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_course_attempt_academic_record_id_attempt_number` " +
                "ON `course_attempt` (`academic_record_id`, `attempt_number`)",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_course_attempt_academic_record_id_academic_period_id` " +
                "ON `course_attempt` (`academic_record_id`, `academic_period_id`)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_course_attempt_academic_period_id` ON `course_attempt` (`academic_period_id`)")
    }
}
