package com.uniflow.app.core.database

import android.content.Context
import androidx.room.Room
import com.uniflow.app.data.local.catalog.CatalogDao
import com.uniflow.app.data.local.catalog.CatalogImportDao
import com.uniflow.app.data.local.curriculum.CurriculumDao
import com.uniflow.app.data.local.curriculum.RequirementDao
import com.uniflow.app.data.local.curriculum.StudentCurriculumDao
import com.uniflow.app.data.local.period.AcademicPeriodDao
import com.uniflow.app.data.local.planning.PlannedCourseDao
import com.uniflow.app.data.local.profile.StudentProfileDao
import com.uniflow.app.data.local.transfer.CreditTransferDao
import com.uniflow.app.data.local.record.AcademicRecordDao
import com.uniflow.app.data.local.program.StudentProgramDao
import com.uniflow.app.data.local.importing.ImportDao
import com.uniflow.app.data.local.organization.OrganizationDao
import com.uniflow.app.data.local.schedule.ScheduleDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addMigrations(*DatabaseMigrations.ALL)
            .build()

    @Provides
    fun provideStudentProfileDao(database: AppDatabase): StudentProfileDao =
        database.studentProfileDao()

    @Provides
    fun provideStudentProgramDao(database: AppDatabase): StudentProgramDao =
        database.studentProgramDao()

    @Provides
    fun provideCatalogDao(database: AppDatabase): CatalogDao = database.catalogDao()

    @Provides
    fun provideCurriculumDao(database: AppDatabase): CurriculumDao = database.curriculumDao()

    @Provides
    fun provideRequirementDao(database: AppDatabase): RequirementDao = database.requirementDao()

    @Provides
    fun provideStudentCurriculumDao(database: AppDatabase): StudentCurriculumDao = database.studentCurriculumDao()

    @Provides
    fun provideCatalogImportDao(database: AppDatabase): CatalogImportDao = database.catalogImportDao()

    @Provides
    fun provideAcademicPeriodDao(database: AppDatabase): AcademicPeriodDao = database.academicPeriodDao()

    @Provides
    fun provideAcademicRecordDao(database: AppDatabase): AcademicRecordDao = database.academicRecordDao()

    @Provides
    fun providePlannedCourseDao(database: AppDatabase): PlannedCourseDao = database.plannedCourseDao()

    @Provides
    fun provideCreditTransferDao(database: AppDatabase): CreditTransferDao = database.creditTransferDao()

    @Provides
    fun provideScheduleDao(database: AppDatabase): ScheduleDao = database.scheduleDao()

    @Provides
    fun provideOrganizationDao(database: AppDatabase): OrganizationDao = database.organizationDao()

    @Provides
    fun provideImportDao(database: AppDatabase): ImportDao = database.importDao()
}
