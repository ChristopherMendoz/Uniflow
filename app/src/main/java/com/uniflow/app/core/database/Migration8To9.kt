package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v8 → v9: registro de la versión del catálogo instalada (issue #21). Solo crea la tabla nueva y
 * vacía; el cargador la rellena al instalar el catálogo.
 *
 * El SQL reproduce el esquema exportado en `9.json`; Room valida la coincidencia al abrir la base.
 * Publicada: no modificar, crear una migración nueva.
 */
internal object Migration8To9 : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `catalog_revision` (`catalog_version` TEXT NOT NULL, `schema_version` INTEGER NOT NULL, " +
                "`published_at` INTEGER NOT NULL, `content_sha256` TEXT NOT NULL, `installed_at` INTEGER NOT NULL, " +
                "PRIMARY KEY(`catalog_version`))",
        )
    }
}
