package com.uniflow.app.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.period.AcademicPeriodDao
import com.uniflow.app.data.mapper.toDomain
import com.uniflow.app.data.mapper.toEntity
import com.uniflow.app.domain.common.DeleteOutcome
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.repository.AcademicPeriodRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class LocalAcademicPeriodRepository @Inject constructor(
    private val dao: AcademicPeriodDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AcademicPeriodRepository {

    override fun observePeriods(programId: String): Flow<List<AcademicPeriod>> =
        dao.observeByProgram(programId)
            .map { periods -> periods.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getPeriods(programId: String): List<AcademicPeriod> = withContext(ioDispatcher) {
        dao.getByProgram(programId).map { it.toDomain() }
    }

    override suspend fun getPeriod(id: String): AcademicPeriod? = withContext(ioDispatcher) {
        dao.get(id)?.toDomain()
    }

    override suspend fun createPeriod(period: AcademicPeriod) = withContext(ioDispatcher) {
        dao.insert(period.toEntity())
    }

    override suspend fun updatePeriod(period: AcademicPeriod): Boolean = withContext(ioDispatcher) {
        dao.update(period.toEntity()) > 0
    }

    override suspend fun deletePeriod(id: String): DeleteOutcome = withContext(ioDispatcher) {
        try {
            if (dao.delete(id) > 0) DeleteOutcome.DELETED else DeleteOutcome.NOT_FOUND
        } catch (e: SQLiteConstraintException) {
            DeleteOutcome.BLOCKED
        }
    }
}
