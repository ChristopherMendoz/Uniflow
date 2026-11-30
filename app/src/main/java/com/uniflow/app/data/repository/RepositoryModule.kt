package com.uniflow.app.data.repository

import com.uniflow.app.domain.repository.AcademicPeriodRepository
import com.uniflow.app.domain.repository.AcademicRecordRepository
import com.uniflow.app.domain.repository.CatalogRepository
import com.uniflow.app.domain.repository.CreditTransferRepository
import com.uniflow.app.domain.repository.ImportRepository
import com.uniflow.app.domain.repository.OrganizationRepository
import com.uniflow.app.domain.repository.ScheduleRepository
import com.uniflow.app.domain.repository.PlannedCourseRepository
import com.uniflow.app.domain.repository.CurriculumRepository
import com.uniflow.app.domain.repository.RequirementRepository
import com.uniflow.app.domain.repository.StudentCurriculumRepository
import com.uniflow.app.domain.common.TransactionRunner
import com.uniflow.app.data.local.RoomTransactionRunner
import com.uniflow.app.data.catalog.AndroidCatalogAssetSource
import com.uniflow.app.data.catalog.CatalogAssetSource
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import com.uniflow.app.domain.repository.UserPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindStudentProfileRepository(
        repository: LocalStudentProfileRepository,
    ): StudentProfileRepository

    @Binds
    @Singleton
    abstract fun bindStudentProgramRepository(
        repository: LocalStudentProgramRepository,
    ): StudentProgramRepository

    @Binds
    @Singleton
    abstract fun bindCatalogRepository(repository: LocalCatalogRepository): CatalogRepository

    @Binds
    @Singleton
    abstract fun bindCurriculumRepository(repository: LocalCurriculumRepository): CurriculumRepository

    @Binds
    @Singleton
    abstract fun bindRequirementRepository(repository: LocalRequirementRepository): RequirementRepository

    @Binds
    @Singleton
    abstract fun bindStudentCurriculumRepository(repository: LocalStudentCurriculumRepository): StudentCurriculumRepository

    @Binds
    @Singleton
    abstract fun bindAcademicPeriodRepository(repository: LocalAcademicPeriodRepository): AcademicPeriodRepository

    @Binds
    @Singleton
    abstract fun bindAcademicRecordRepository(repository: LocalAcademicRecordRepository): AcademicRecordRepository

    @Binds
    @Singleton
    abstract fun bindPlannedCourseRepository(repository: LocalPlannedCourseRepository): PlannedCourseRepository

    @Binds
    @Singleton
    abstract fun bindCreditTransferRepository(repository: LocalCreditTransferRepository): CreditTransferRepository

    @Binds
    @Singleton
    abstract fun bindScheduleRepository(repository: LocalScheduleRepository): ScheduleRepository

    @Binds
    @Singleton
    abstract fun bindOrganizationRepository(repository: LocalOrganizationRepository): OrganizationRepository

    @Binds
    @Singleton
    abstract fun bindImportRepository(repository: LocalImportRepository): ImportRepository

    @Binds
    abstract fun bindCatalogAssetSource(source: AndroidCatalogAssetSource): CatalogAssetSource

    @Binds
    abstract fun bindTransactionRunner(runner: RoomTransactionRunner): TransactionRunner

    @Binds
    @Singleton
    abstract fun bindUserPreferencesRepository(
        repository: DataStoreUserPreferencesRepository,
    ): UserPreferencesRepository
}
