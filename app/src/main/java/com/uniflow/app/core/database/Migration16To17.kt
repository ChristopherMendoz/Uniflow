package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v16 → v17: tareas, entregas y exámenes por programa (issues #39 y #40). Solo crea las tablas
 * nuevas y vacías con sus índices; no modifica las existentes.
 *
 * El SQL reproduce el esquema exportado en `17.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration16To17 : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `task` (`id` TEXT NOT NULL, `student_program_id` TEXT NOT NULL, `subject_id` TEXT, `title` TEXT NOT NULL, `description` TEXT, `due_date` INTEGER, `due_minute` INTEGER, `priority` TEXT NOT NULL, `status` TEXT NOT NULL, `completed_at` INTEGER, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`student_program_id`) REFERENCES `student_program`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , FOREIGN KEY(`subject_id`) REFERENCES `subject`(`id`) ON UPDATE RESTRICT ON DELETE SET NULL )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_task_student_program_id_due_date` ON `task` (`student_program_id`, `due_date`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_task_subject_id` ON `task` (`subject_id`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `exam` (`id` TEXT NOT NULL, `student_program_id` TEXT NOT NULL, `subject_id` TEXT, `title` TEXT NOT NULL, `exam_date` INTEGER, `start_minute` INTEGER, `location` TEXT, `notes` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`student_program_id`) REFERENCES `student_program`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , FOREIGN KEY(`subject_id`) REFERENCES `subject`(`id`) ON UPDATE RESTRICT ON DELETE SET NULL )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_exam_student_program_id_exam_date` ON `exam` (`student_program_id`, `exam_date`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_exam_subject_id` ON `exam` (`subject_id`)",
        )
    }
}
