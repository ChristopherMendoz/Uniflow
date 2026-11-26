package com.uniflow.app.data.repository

import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.transfer.CreditTransferDao
import com.uniflow.app.data.local.transfer.CreditTransferEntity
import com.uniflow.app.domain.model.CreditTransfer
import com.uniflow.app.domain.repository.CreditTransferRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

class LocalCreditTransferRepository @Inject constructor(
    private val dao: CreditTransferDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : CreditTransferRepository {

    override fun observeTransfers(programId: String): Flow<List<CreditTransfer>> =
        dao.observeByProgram(programId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override fun observeTransfer(programId: String, subjectId: String): Flow<CreditTransfer?> =
        dao.observe(programId, subjectId).map { it?.toDomain() }.flowOn(ioDispatcher)

    override suspend fun getTransfer(programId: String, subjectId: String): CreditTransfer? =
        withContext(ioDispatcher) { dao.get(programId, subjectId)?.toDomain() }

    override suspend fun getTransferById(id: String): CreditTransfer? = withContext(ioDispatcher) { dao.getById(id)?.toDomain() }

    override suspend fun create(transfer: CreditTransfer) = withContext(ioDispatcher) { dao.insert(transfer.toEntity()) }

    override suspend fun update(transfer: CreditTransfer): Boolean = withContext(ioDispatcher) { dao.update(transfer.toEntity()) > 0 }

    override suspend fun delete(id: String): Boolean = withContext(ioDispatcher) { dao.delete(id) > 0 }

    private fun CreditTransferEntity.toDomain() = CreditTransfer(
        id, studentProgramId, subjectId, sourceInstitution, sourceSubjectName,
        resolutionDate?.let(LocalDate::ofEpochDay), notes, Instant.ofEpochMilli(createdAt), Instant.ofEpochMilli(updatedAt),
    )

    private fun CreditTransfer.toEntity() = CreditTransferEntity(
        id, studentProgramId, subjectId, sourceInstitution, sourceSubjectName,
        resolutionDate?.toEpochDay(), notes, createdAt.toEpochMilli(), updatedAt.toEpochMilli(),
    )
}
