package com.uniflow.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.uniflow.app.data.local.catalog.AcademicProgramEntity
import com.uniflow.app.data.local.catalog.CatalogDao
import com.uniflow.app.data.local.catalog.CountryEntity
import com.uniflow.app.data.local.catalog.FacultyEntity
import com.uniflow.app.data.local.catalog.UniversityEntity
import com.uniflow.app.data.local.curriculum.CurriculumDao
import com.uniflow.app.data.local.curriculum.CurriculumEntity
import com.uniflow.app.data.local.curriculum.CurriculumPeriodEntity
import com.uniflow.app.data.local.curriculum.CurriculumSubjectEntity
import com.uniflow.app.data.local.curriculum.CurriculumVersionEntity
import com.uniflow.app.data.local.curriculum.SubjectEntity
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
        CountryEntity::class,
        UniversityEntity::class,
        FacultyEntity::class,
        AcademicProgramEntity::class,
        CurriculumEntity::class,
        CurriculumVersionEntity::class,
        CurriculumPeriodEntity::class,
        SubjectEntity::class,
        CurriculumSubjectEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun studentProfileDao(): StudentProfileDao

    abstract fun studentProgramDao(): StudentProgramDao

    abstract fun catalogDao(): CatalogDao

    abstract fun curriculumDao(): CurriculumDao

    companion object {
        const val VERSION = 6
        const val NAME = "uniflow.db"
    }
}
