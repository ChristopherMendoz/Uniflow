package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v4 → v5: pensum, versiones y períodos curriculares (issue #14).
 * Solo crea tablas nuevas y vacías; no modifica las existentes, así que perfiles, programas
 * y catálogo se conservan.
 *
 * El SQL reproduce el esquema exportado en `5.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration4To5 : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `curriculum` (`id` TEXT NOT NULL, `origin` TEXT NOT NULL, " +
                "`owner_program_id` TEXT, `academic_program_id` TEXT, `name` TEXT NOT NULL, `description` TEXT, " +
                "`source_status` TEXT, `derived_from_version_id` TEXT, `created_at` INTEGER NOT NULL, " +
                "`updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`owner_program_id`) REFERENCES `student_program`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , " +
                "FOREIGN KEY(`academic_program_id`) REFERENCES `academic_program`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , " +
                "FOREIGN KEY(`derived_from_version_id`) REFERENCES `curriculum_version`(`id`) ON UPDATE RESTRICT ON DELETE SET NULL )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_curriculum_owner_program_id` ON `curriculum` (`owner_program_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_curriculum_academic_program_id` ON `curriculum` (`academic_program_id`)")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_curriculum_derived_from_version_id` ON `curriculum` (`derived_from_version_id`)",
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `curriculum_version` (`id` TEXT NOT NULL, `curriculum_id` TEXT NOT NULL, " +
                "`version_label` TEXT NOT NULL, `effective_from` INTEGER, `effective_to` INTEGER, `status` TEXT NOT NULL, " +
                "`source_revision` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`curriculum_id`) REFERENCES `curriculum`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_curriculum_version_curriculum_id_version_label` " +
                "ON `curriculum_version` (`curriculum_id`, `version_label`)",
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `curriculum_period` (`id` TEXT NOT NULL, `curriculum_version_id` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `sequence` INTEGER NOT NULL, `period_type` TEXT NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`curriculum_version_id`) REFERENCES `curriculum_version`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_curriculum_period_curriculum_version_id_sequence` " +
                "ON `curriculum_period` (`curriculum_version_id`, `sequence`)",
        )
    }
}
