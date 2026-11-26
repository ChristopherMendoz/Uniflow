package com.uniflow.app.data.repository

import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.record.AcademicRecordDao
import com.uniflow.app.data.mapper.dbValue
import com.uniflow.app.data.mapper.toDomain
import com.uniflow.app.data.mapper.toEntity
import com.uniflow.app.domain.model.AcademicHistory
import com.uniflow.app.domain.model.AcademicRecord
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CourseAttempt
import com.uniflow.app.domain.repository.AcademicRecordRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

class LocalAcademicRecordRepository @Inject constructor(
    private val dao: AcademicRecordDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AcademicRecordRepository {

    override fun observeRecords(programId: String): Flow<List<AcademicRecord>> =
        dao.observeRecords(programId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override fun observeHistories(programId: String): Flow<List<AcademicHistory>> =
        dao.observeHistories(programId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override fun observeHistory(programId: String, subjectId: String): Flow<AcademicHistory?> =
        dao.observeHistory(programId, subjectId).map { it?.toDomain() }.flowOn(ioDispatcher)

    override suspend fun getHistory(programId: String, subjectId: String): AcademicHistory? = withContext(ioDispatcher) {
        dao.getHistory(programId, subjectId)?.toDomain()
    }

    override suspend fun getHistoryById(recordId: String): AcademicHistory? = withContext(ioDispatcher) {
        dao.getHistoryById(recordId)?.toDomain()
    }

    override suspend fun getAttempt(id: String): CourseAttempt? = withContext(ioDispatcher) { dao.getAttempt(id)?.toDomain() }

    override suspend fun createRecord(record: AcademicRecord) = withContext(ioDispatcher) { dao.insertRecord(record.toEntity()) }

    override suspend fun updateRecordStatus(recordId: String, status: AttemptStatus, updatedAt: Instant) = withContext(ioDispatcher) {
        check(dao.updateRecordStatus(recordId, status.dbValue, updatedAt.toEpochMilli()) == 1) { "Registro inexistente" }
    }

    override suspend fun deleteRecord(recordId: String) = withContext(ioDispatcher) {
        check(dao.deleteRecord(recordId) == 1) { "Registro inexistente" }
    }

    override suspend fun createAttempt(attempt: CourseAttempt) = withContext(ioDispatcher) { dao.insertAttempt(attempt.toEntity()) }

    override suspend fun updateAttempt(attempt: CourseAttempt): Boolean = withContext(ioDispatcher) {
        dao.updateAttempt(attempt.toEntity()) > 0
    }

    override suspend fun deleteAttempt(id: String): Boolean = withContext(ioDispatcher) { dao.deleteAttempt(id) > 0 }
}
