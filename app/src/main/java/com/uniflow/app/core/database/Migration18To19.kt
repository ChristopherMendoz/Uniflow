package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v18 → v19: importación de documentos (issue #44). Solo crea las tablas nuevas y vacías con sus
 * índices; no modifica las existentes.
 *
 * El SQL reproduce el esquema exportado en `19.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration18To19 : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `imported_document` (`id` TEXT NOT NULL, `student_program_id` TEXT NOT NULL, `display_name` TEXT NOT NULL, `mime_type` TEXT NOT NULL, `size_bytes` INTEGER NOT NULL, `source_uri` TEXT, `retained_locally` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`student_program_id`) REFERENCES `student_program`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_imported_document_student_program_id` ON `imported_document` (`student_program_id`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `import_job` (`id` TEXT NOT NULL, `imported_document_id` TEXT NOT NULL, `status` TEXT NOT NULL, `started_at` INTEGER NOT NULL, `finished_at` INTEGER, `error_code` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`imported_document_id`) REFERENCES `imported_document`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_import_job_imported_document_id` ON `import_job` (`imported_document_id`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `import_review` (`id` TEXT NOT NULL, `import_job_id` TEXT NOT NULL, `status` TEXT NOT NULL, `draft_format_version` INTEGER NOT NULL, `draft_json` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `confirmed_at` INTEGER, PRIMARY KEY(`id`), FOREIGN KEY(`import_job_id`) REFERENCES `import_job`(`id`) ON UPDATE RESTRICT ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_import_review_import_job_id` ON `import_review` (`import_job_id`)",
        )
    }
}
