package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.CreditTransfer
import kotlinx.coroutines.flow.Flow

/** Convalidaciones. Las reglas pertenecen a los casos de uso. */
interface CreditTransferRepository {
    fun observeTransfers(programId: String): Flow<List<CreditTransfer>>
    fun observeTransfer(programId: String, subjectId: String): Flow<CreditTransfer?>
    suspend fun getTransfer(programId: String, subjectId: String): CreditTransfer?
    suspend fun getTransferById(id: String): CreditTransfer?
    suspend fun create(transfer: CreditTransfer)
    suspend fun update(transfer: CreditTransfer): Boolean
    suspend fun delete(id: String): Boolean
}
