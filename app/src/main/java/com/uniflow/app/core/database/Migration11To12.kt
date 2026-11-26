package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v11 → v12: planificación de asignaturas en períodos futuros (issue #33). Solo crea la tabla
 * nueva y vacía con sus índices; no modifica las existentes.
 *
 * El SQL reproduce el esquema exportado en `12.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration11To12 : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `planned_course` (`id` TEXT NOT NULL, `student_program_id` TEXT NOT NULL, " +
                "`academic_period_id` TEXT NOT NULL, `subject_id` TEXT NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`student_program_id`) REFERENCES `student_program`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , " +
                "FOREIGN KEY(`academic_period_id`) REFERENCES `academic_period`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE , " +
                "FOREIGN KEY(`subject_id`) REFERENCES `subject`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_planned_course_student_program_id_subject_id` " +
                "ON `planned_course` (`student_program_id`, `subject_id`)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_planned_course_academic_period_id` ON `planned_course` (`academic_period_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_planned_course_subject_id` ON `planned_course` (`subject_id`)")
    }
}
