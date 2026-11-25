package com.uniflow.app.data.repository

import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.curriculum.StudentCurriculumDao
import com.uniflow.app.data.mapper.toDomain
import com.uniflow.app.data.mapper.toEntity
import com.uniflow.app.domain.model.StudentCurriculum
import com.uniflow.app.domain.repository.StudentCurriculumRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class LocalStudentCurriculumRepository @Inject constructor(
    private val dao: StudentCurriculumDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : StudentCurriculumRepository {

    override fun observeActive(studentProgramId: String): Flow<StudentCurriculum?> =
        dao.observeActive(studentProgramId).map { it?.toDomain() }.flowOn(ioDispatcher)

    override fun observeHistory(studentProgramId: String): Flow<List<StudentCurriculum>> =
        dao.observeHistory(studentProgramId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override suspend fun getActive(studentProgramId: String): StudentCurriculum? = withContext(ioDispatcher) {
        dao.getActive(studentProgramId)?.toDomain()
    }

    override suspend fun adopt(newAssociation: StudentCurriculum) = withContext(ioDispatcher) {
        require(newAssociation.isActive && newAssociation.endedAt == null) { "La nueva asociación debe ser la activa" }
        dao.adopt(newAssociation.toEntity())
    }
}
