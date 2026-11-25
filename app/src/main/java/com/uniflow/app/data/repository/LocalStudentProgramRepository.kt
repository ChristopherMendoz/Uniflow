package com.uniflow.app.data.repository

import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.program.StudentProgramDao
import com.uniflow.app.data.mapper.dbValue
import com.uniflow.app.data.mapper.toDomain
import com.uniflow.app.data.mapper.toEntity
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.repository.StudentProgramRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class LocalStudentProgramRepository @Inject constructor(
    private val dao: StudentProgramDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : StudentProgramRepository {

    override fun observePrograms(studentId: String, status: ProgramStatus): Flow<List<StudentProgram>> =
        dao.observePrograms(studentId, status.dbValue)
            .map { programs -> programs.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getProgram(id: String): StudentProgram? = withContext(ioDispatcher) {
        dao.getProgram(id)?.toDomain()
    }

    override suspend fun createProgram(program: StudentProgram) = withContext(ioDispatcher) {
        dao.insert(program.toEntity())
    }

    override suspend fun updateProgram(program: StudentProgram): Boolean = withContext(ioDispatcher) {
        dao.update(program.toEntity()) > 0
    }
}
