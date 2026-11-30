package com.uniflow.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.uniflow.app.data.local.catalog.AcademicProgramEntity
import com.uniflow.app.data.local.catalog.CatalogDao
import com.uniflow.app.data.local.catalog.CatalogImportDao
import com.uniflow.app.data.local.catalog.CatalogRevisionEntity
import com.uniflow.app.data.local.catalog.CountryEntity
import com.uniflow.app.data.local.catalog.FacultyEntity
import com.uniflow.app.data.local.catalog.UniversityEntity
import com.uniflow.app.data.local.curriculum.CurriculumDao
import com.uniflow.app.data.local.curriculum.CurriculumEntity
import com.uniflow.app.data.local.curriculum.CurriculumPeriodEntity
import com.uniflow.app.data.local.curriculum.CurriculumSubjectEntity
import com.uniflow.app.data.local.curriculum.CurriculumVersionEntity
import com.uniflow.app.data.local.curriculum.RequirementConditionEntity
import com.uniflow.app.data.local.curriculum.RequirementDao
import com.uniflow.app.data.local.curriculum.RequirementGroupEntity
import com.uniflow.app.data.local.curriculum.StudentCurriculumDao
import com.uniflow.app.data.local.curriculum.StudentCurriculumEntity
import com.uniflow.app.data.local.curriculum.SubjectEquivalenceEntity
import com.uniflow.app.data.local.curriculum.SubjectEntity
import com.uniflow.app.data.local.period.AcademicPeriodDao
import com.uniflow.app.data.local.period.AcademicPeriodEntity
import com.uniflow.app.data.local.planning.PlannedCourseDao
import com.uniflow.app.data.local.planning.PlannedCourseEntity
import com.uniflow.app.data.local.profile.StudentProfileDao
import com.uniflow.app.data.local.transfer.CreditTransferDao
import com.uniflow.app.data.local.transfer.CreditTransferEntity
import com.uniflow.app.data.local.record.AcademicRecordDao
import com.uniflow.app.data.local.record.AcademicRecordEntity
import com.uniflow.app.data.local.record.CourseAttemptEntity
import com.uniflow.app.data.local.profile.StudentProfileEntity
import com.uniflow.app.data.local.program.StudentProgramDao
import com.uniflow.app.data.local.importing.ImportDao
import com.uniflow.app.data.local.importing.ImportJobEntity
import com.uniflow.app.data.local.importing.ImportReviewEntity
import com.uniflow.app.data.local.importing.ImportedDocumentEntity
import com.uniflow.app.data.local.organization.ExamEntity
import com.uniflow.app.data.local.organization.OrganizationDao
import com.uniflow.app.data.local.organization.TaskEntity
import com.uniflow.app.data.local.program.StudentProgramEntity
import com.uniflow.app.data.local.schedule.ScheduleBlockEntity
import com.uniflow.app.data.local.schedule.ScheduleDao
import com.uniflow.app.data.local.schedule.ScheduleEntity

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
        RequirementGroupEntity::class,
        RequirementConditionEntity::class,
        SubjectEquivalenceEntity::class,
        StudentCurriculumEntity::class,
        CatalogRevisionEntity::class,
        AcademicPeriodEntity::class,
        AcademicRecordEntity::class,
        CourseAttemptEntity::class,
        PlannedCourseEntity::class,
        CreditTransferEntity::class,
        ScheduleEntity::class,
        ScheduleBlockEntity::class,
        TaskEntity::class,
        ExamEntity::class,
        ImportedDocumentEntity::class,
        ImportJobEntity::class,
        ImportReviewEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun studentProfileDao(): StudentProfileDao

    abstract fun studentProgramDao(): StudentProgramDao

    abstract fun catalogDao(): CatalogDao

    abstract fun curriculumDao(): CurriculumDao

    abstract fun requirementDao(): RequirementDao

    abstract fun studentCurriculumDao(): StudentCurriculumDao

    abstract fun catalogImportDao(): CatalogImportDao

    abstract fun academicPeriodDao(): AcademicPeriodDao

    abstract fun academicRecordDao(): AcademicRecordDao

    abstract fun plannedCourseDao(): PlannedCourseDao

    abstract fun creditTransferDao(): CreditTransferDao

    abstract fun scheduleDao(): ScheduleDao

    abstract fun organizationDao(): OrganizationDao

    abstract fun importDao(): ImportDao

    companion object {
        const val VERSION = 20
        const val NAME = "uniflow.db"
    }
}
