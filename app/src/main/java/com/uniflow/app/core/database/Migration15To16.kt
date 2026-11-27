package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v15 → v16: horarios por período (issue #37). Solo crea las tablas nuevas y vacías con sus
 * índices; no modifica las existentes.
 *
 * El SQL reproduce el esquema exportado en `16.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration15To16 : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `schedule` (`id` TEXT NOT NULL, `student_program_id` TEXT NOT NULL, `academic_period_id` TEXT NOT NULL, `status` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`student_program_id`) REFERENCES `student_program`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , FOREIGN KEY(`academic_period_id`) REFERENCES `academic_period`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_schedule_academic_period_id` ON `schedule` (`academic_period_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_schedule_student_program_id` ON `schedule` (`student_program_id`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `schedule_block` (`id` TEXT NOT NULL, `schedule_id` TEXT NOT NULL, `subject_id` TEXT, `title` TEXT, `day_of_week` INTEGER NOT NULL, `start_minute` INTEGER NOT NULL, `end_minute` INTEGER NOT NULL, `location` TEXT, `instructor` TEXT, `group_label` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`schedule_id`) REFERENCES `schedule`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE , FOREIGN KEY(`subject_id`) REFERENCES `subject`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_schedule_block_schedule_id` ON `schedule_block` (`schedule_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_schedule_block_subject_id` ON `schedule_block` (`subject_id`)",
        )
    }
}
