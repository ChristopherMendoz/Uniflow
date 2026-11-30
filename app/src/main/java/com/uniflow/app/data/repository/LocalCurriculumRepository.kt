package com.uniflow.app.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.curriculum.CurriculumDao
import com.uniflow.app.data.mapper.toDomain
import com.uniflow.app.data.mapper.toEntity
import com.uniflow.app.domain.common.DeleteOutcome
import com.uniflow.app.domain.model.Curriculum
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.CurriculumSubject
import com.uniflow.app.domain.model.CurriculumVersion
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.Subject
import com.uniflow.app.domain.repository.CurriculumRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class LocalCurriculumRepository @Inject constructor(
    private val dao: CurriculumDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : CurriculumRepository {

    override fun observeCustomCurricula(ownerProgramId: String): Flow<List<Curriculum>> =
        dao.observeCustomCurricula(ownerProgramId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override fun observeCatalogCurricula(academicProgramId: String): Flow<List<Curriculum>> =
        dao.observeCatalogCurricula(academicProgramId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override fun observeVersions(curriculumId: String): Flow<List<CurriculumVersion>> =
        dao.observeVersions(curriculumId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override fun observePeriods(versionId: String): Flow<List<CurriculumPeriod>> =
        dao.observePeriods(versionId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override suspend fun getCurriculum(id: String): Curriculum? = withContext(ioDispatcher) { dao.getCurriculum(id)?.toDomain() }

    override suspend fun getVersion(id: String): CurriculumVersion? = withContext(ioDispatcher) { dao.getVersion(id)?.toDomain() }

    override suspend fun getSubject(id: String): Subject? = withContext(ioDispatcher) { dao.getSubject(id)?.toDomain() }

    override suspend fun getPeriod(id: String): CurriculumPeriod? = withContext(ioDispatcher) { dao.getPeriod(id)?.toDomain() }

    override suspend fun createCurriculumWithVersion(curriculum: Curriculum, version: CurriculumVersion) =
        withContext(ioDispatcher) { dao.insertCurriculumWithVersion(curriculum.toEntity(), version.toEntity()) }

    override suspend fun createVersion(version: CurriculumVersion) = withContext(ioDispatcher) {
        dao.insertVersion(version.toEntity())
    }

    override suspend fun versionLabelExists(curriculumId: String, versionLabel: String): Boolean =
        withContext(ioDispatcher) { dao.versionLabelExists(curriculumId, versionLabel) }

    override suspend fun appendPeriod(period: CurriculumPeriod): CurriculumPeriod = withContext(ioDispatcher) {
        dao.appendPeriod(period.toEntity()).toDomain()
    }

    override fun observePlacedSubjects(versionId: String): Flow<List<PlacedSubject>> =
        dao.observePlacedSubjects(versionId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override suspend fun getPlacedSubject(curriculumSubjectId: String): PlacedSubject? = withContext(ioDispatcher) {
        dao.getPlacedSubject(curriculumSubjectId)?.toDomain()
    }

    override suspend fun addSubject(subject: Subject, placement: CurriculumSubject): CurriculumSubject =
        withContext(ioDispatcher) { dao.addSubject(subject.toEntity(), placement.toEntity()).toDomain() }

    override suspend fun updatePlacedSubject(subject: Subject, placement: CurriculumSubject): Boolean =
        withContext(ioDispatcher) { dao.updatePlacedSubject(subject.toEntity(), placement.toEntity()) }

    override suspend fun reorderPeriods(versionId: String, orderedPeriodIds: List<String>) =
        withContext(ioDispatcher) { dao.reorderPeriods(orderedPeriodIds) }

    override suspend fun deletePeriod(periodId: String): DeleteOutcome = withContext(ioDispatcher) {
        deleteGuarded { dao.deletePeriodAndCompact(periodId) }
    }

    override suspend fun reorderSubjects(orderedCurriculumSubjectIds: List<String>) =
        withContext(ioDispatcher) { dao.reorderSubjects(orderedCurriculumSubjectIds) }

    override suspend fun deletePlacedSubject(curriculumSubjectId: String): DeleteOutcome = withContext(ioDispatcher) {
        deleteGuarded { dao.deletePlacedSubject(curriculumSubjectId) }
    }

    /** Una restricción de la base (FK) que impide el borrado se informa como bloqueo, no como error genérico. */
    private suspend fun deleteGuarded(delete: suspend () -> Int): DeleteOutcome = try {
        if (delete() > 0) DeleteOutcome.DELETED else DeleteOutcome.NOT_FOUND
    } catch (e: SQLiteConstraintException) {
        DeleteOutcome.BLOCKED
    }

    override suspend fun movePlacement(curriculumSubjectId: String, periodId: String?): CurriculumSubject? =
        withContext(ioDispatcher) { dao.movePlacement(curriculumSubjectId, periodId)?.toDomain() }

    override suspend fun updatePeriod(period: CurriculumPeriod): Boolean = withContext(ioDispatcher) {
        dao.updatePeriod(period.toEntity()) > 0
    }
}
