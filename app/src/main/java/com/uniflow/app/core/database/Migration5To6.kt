package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v5 → v6: asignaturas y su ubicación en el pensum (issue #15).
 * Solo crea tablas nuevas y vacías; no modifica las existentes.
 *
 * El SQL reproduce el esquema exportado en `6.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration5To6 : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `subject` (`id` TEXT NOT NULL, `origin` TEXT NOT NULL, `owner_program_id` TEXT, " +
                "`code` TEXT, `name` TEXT NOT NULL, `description` TEXT, `default_credits` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`owner_program_id`) REFERENCES `student_program`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_subject_owner_program_id` ON `subject` (`owner_program_id`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `curriculum_subject` (`id` TEXT NOT NULL, `curriculum_version_id` TEXT NOT NULL, " +
                "`subject_id` TEXT NOT NULL, `curriculum_period_id` TEXT, `display_order` INTEGER NOT NULL, `credits` INTEGER, " +
                "`notes` TEXT, `source_curriculum_subject_id` TEXT, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`curriculum_version_id`) REFERENCES `curriculum_version`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE , " +
                "FOREIGN KEY(`subject_id`) REFERENCES `subject`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , " +
                "FOREIGN KEY(`curriculum_period_id`) REFERENCES `curriculum_period`(`id`) ON UPDATE RESTRICT ON DELETE NO ACTION , " +
                "FOREIGN KEY(`source_curriculum_subject_id`) REFERENCES `curriculum_subject`(`id`) ON UPDATE RESTRICT ON DELETE SET NULL )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_curriculum_subject_curriculum_version_id_subject_id` " +
                "ON `curriculum_subject` (`curriculum_version_id`, `subject_id`)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_curriculum_subject_subject_id` ON `curriculum_subject` (`subject_id`)")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_curriculum_subject_curriculum_period_id` ON `curriculum_subject` (`curriculum_period_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_curriculum_subject_source_curriculum_subject_id` " +
                "ON `curriculum_subject` (`source_curriculum_subject_id`)",
        )
    }
}
