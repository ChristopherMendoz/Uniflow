package com.uniflow.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.uniflow.app.data.local.profile.StudentProfileDao
import com.uniflow.app.data.local.profile.StudentProfileEntity
import com.uniflow.app.data.local.program.StudentProgramDao
import com.uniflow.app.data.local.program.StudentProgramEntity

/**
 * Base de datos local de UniFlow: fuente de verdad de los datos personales.
 *
 * Reglas (docs/DATABASE_SCHEMA.md, skill migracion-y-modelo):
 * - Cada cambio de esquema incrementa [version] y añade una `Migration` explícita en
 *   [DatabaseMigrations] con su prueba.
 * - Nunca usar `fallbackToDestructiveMigration()`.
 * - Los esquemas se exportan a `app/schemas/` y se versionan.
 */
@Database(
    entities = [
        StudentProfileEntity::class,
        StudentProgramEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun studentProfileDao(): StudentProfileDao

    abstract fun studentProgramDao(): StudentProgramDao

    companion object {
        const val VERSION = 2
        const val NAME = "uniflow.db"
    }
}
