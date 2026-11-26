package com.uniflow.app.data.repository

import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.planning.PlannedCourseDao
import com.uniflow.app.data.local.planning.PlannedCourseEntity
import com.uniflow.app.domain.model.PlannedCourse
import com.uniflow.app.domain.repository.PlannedCourseRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

class LocalPlannedCourseRepository @Inject constructor(
    private val dao: PlannedCourseDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : PlannedCourseRepository {

    override fun observePlanned(programId: String): Flow<List<PlannedCourse>> =
        dao.observeByProgram(programId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override suspend fun getPlanned(programId: String): List<PlannedCourse> = withContext(ioDispatcher) {
        dao.getByProgram(programId).map { it.toDomain() }
    }

    override suspend fun getPlannedCourse(id: String): PlannedCourse? = withContext(ioDispatcher) { dao.get(id)?.toDomain() }

    override suspend fun countInPeriod(periodId: String): Int = withContext(ioDispatcher) { dao.countByPeriod(periodId) }

    override suspend fun addAll(courses: List<PlannedCourse>) = withContext(ioDispatcher) { dao.insertAll(courses.map { it.toEntity() }) }

    override suspend fun remove(id: String): Boolean = withContext(ioDispatcher) { dao.delete(id) > 0 }

    private fun PlannedCourseEntity.toDomain() = PlannedCourse(id, studentProgramId, academicPeriodId, subjectId, Instant.ofEpochMilli(createdAt))

    private fun PlannedCourse.toEntity() = PlannedCourseEntity(id, studentProgramId, academicPeriodId, subjectId, createdAt.toEpochMilli())
}
