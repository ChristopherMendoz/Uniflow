package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v3 → v4: catálogo institucional (issue #13).
 *
 * - Crea `country`, `university`, `faculty` y `academic_program` vacías: el contenido llega
 *   con el cargador del catálogo (#21).
 * - Añade a `student_program` tres referencias opcionales al catálogo. `ALTER TABLE ADD COLUMN`
 *   con `REFERENCES` no reescribe la tabla: los programas existentes conservan todos sus
 *   valores y quedan sin referencias (NULL), que es válido para las FK.
 *
 * El SQL reproduce el esquema exportado en `4.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration3To4 : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `country` (`id` TEXT NOT NULL, `iso_code` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_country_iso_code` ON `country` (`iso_code`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `university` (`id` TEXT NOT NULL, `country_id` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `short_name` TEXT, `website` TEXT, `source_status` TEXT NOT NULL, " +
                "`status` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`country_id`) REFERENCES `country`(`id`) " +
                "ON UPDATE RESTRICT ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_university_country_id` ON `university` (`country_id`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `faculty` (`id` TEXT NOT NULL, `university_id` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`university_id`) " +
                "REFERENCES `university`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_faculty_university_id` ON `faculty` (`university_id`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `academic_program` (`id` TEXT NOT NULL, `university_id` TEXT NOT NULL, " +
                "`faculty_id` TEXT, `name` TEXT NOT NULL, `degree_title` TEXT, `description` TEXT, " +
                "`source_status` TEXT NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`university_id`) REFERENCES `university`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT , " +
                "FOREIGN KEY(`faculty_id`) REFERENCES `faculty`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_academic_program_university_id` ON `academic_program` (`university_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_academic_program_faculty_id` ON `academic_program` (`faculty_id`)",
        )

        listOf(
            "university_id" to "university",
            "faculty_id" to "faculty",
            "academic_program_id" to "academic_program",
        ).forEach { (column, table) ->
            db.execSQL(
                "ALTER TABLE `student_program` ADD COLUMN `$column` TEXT " +
                    "REFERENCES `$table`(`id`) ON UPDATE RESTRICT ON DELETE RESTRICT",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_student_program_$column` ON `student_program` (`$column`)",
            )
        }
    }
}
