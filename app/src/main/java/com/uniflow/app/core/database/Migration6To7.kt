package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v6 → v7: requisitos AND/OR y equivalencias (issue #16).
 * Solo crea tablas nuevas y vacías; no modifica las existentes.
 *
 * El SQL reproduce el esquema exportado en `7.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration6To7 : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `requirement_group` (`id` TEXT NOT NULL, `target_curriculum_subject_id` TEXT NOT NULL, " +
                "`display_order` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`target_curriculum_subject_id`) " +
                "REFERENCES `curriculum_subject`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_requirement_group_target_curriculum_subject_id` " +
                "ON `requirement_group` (`target_curriculum_subject_id`)",
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `requirement_condition` (`id` TEXT NOT NULL, `group_id` TEXT NOT NULL, " +
                "`kind` TEXT NOT NULL, `required_curriculum_subject_id` TEXT NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`group_id`) REFERENCES `requirement_group`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE , " +
                "FOREIGN KEY(`required_curriculum_subject_id`) REFERENCES `curriculum_subject`(`id`) " +
                "ON UPDATE RESTRICT ON DELETE NO ACTION )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_requirement_condition_group_id_required_curriculum_subject_id` " +
                "ON `requirement_condition` (`group_id`, `required_curriculum_subject_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_requirement_condition_required_curriculum_subject_id` " +
                "ON `requirement_condition` (`required_curriculum_subject_id`)",
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `curriculum_subject_equivalence` (`id` TEXT NOT NULL, " +
                "`curriculum_subject_id` TEXT NOT NULL, `equivalent_curriculum_subject_id` TEXT NOT NULL, `notes` TEXT, " +
                "PRIMARY KEY(`id`), FOREIGN KEY(`curriculum_subject_id`) REFERENCES `curriculum_subject`(`id`) " +
                "ON UPDATE RESTRICT ON DELETE CASCADE , FOREIGN KEY(`equivalent_curriculum_subject_id`) " +
                "REFERENCES `curriculum_subject`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_curriculum_subject_equivalence_curriculum_subject_id_equivalent_curriculum_subject_id` " +
                "ON `curriculum_subject_equivalence` (`curriculum_subject_id`, `equivalent_curriculum_subject_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_curriculum_subject_equivalence_equivalent_curriculum_subject_id` " +
                "ON `curriculum_subject_equivalence` (`equivalent_curriculum_subject_id`)",
        )
    }
}
