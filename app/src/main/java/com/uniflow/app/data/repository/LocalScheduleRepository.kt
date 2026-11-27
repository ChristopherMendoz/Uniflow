package com.uniflow.app.data.repository

import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.schedule.ScheduleBlockEntity
import com.uniflow.app.data.local.schedule.ScheduleDao
import com.uniflow.app.data.local.schedule.ScheduleEntity
import com.uniflow.app.domain.model.Schedule
import com.uniflow.app.domain.model.ScheduleBlock
import com.uniflow.app.domain.model.ScheduleStatus
import com.uniflow.app.domain.repository.ScheduleRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import javax.inject.Inject

class LocalScheduleRepository @Inject constructor(
    private val dao: ScheduleDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ScheduleRepository {

    override fun observeSchedule(periodId: String): Flow<Schedule?> =
        dao.observeByPeriod(periodId).map { it?.toDomain() }.flowOn(ioDispatcher)

    override suspend fun getSchedule(periodId: String): Schedule? = withContext(ioDispatcher) { dao.getByPeriod(periodId)?.toDomain() }

    override suspend fun getScheduleById(id: String): Schedule? = withContext(ioDispatcher) { dao.getSchedule(id)?.toDomain() }

    override fun observeBlocks(periodId: String): Flow<List<ScheduleBlock>> =
        dao.observeBlocksByPeriod(periodId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override suspend fun getBlocks(periodId: String): List<ScheduleBlock> = withContext(ioDispatcher) {
        dao.getBlocksByPeriod(periodId).map { it.toDomain() }
    }

    override suspend fun countBlocks(periodId: String): Int = withContext(ioDispatcher) { dao.countBlocksByPeriod(periodId) }

    override suspend fun getBlock(id: String): ScheduleBlock? = withContext(ioDispatcher) { dao.getBlock(id)?.toDomain() }

    override suspend fun createSchedule(schedule: Schedule) = withContext(ioDispatcher) { dao.insertSchedule(schedule.toEntity()) }

    override suspend fun updateStatus(scheduleId: String, status: ScheduleStatus, updatedAt: Instant): Boolean = withContext(ioDispatcher) {
        dao.updateStatus(scheduleId, status.dbValue, updatedAt.toEpochMilli()) > 0
    }

    override suspend fun createBlock(block: ScheduleBlock) = withContext(ioDispatcher) { dao.insertBlock(block.toEntity()) }

    override suspend fun updateBlock(block: ScheduleBlock): Boolean = withContext(ioDispatcher) { dao.updateBlock(block.toEntity()) > 0 }

    override suspend fun deleteBlock(id: String): Boolean = withContext(ioDispatcher) { dao.deleteBlock(id) > 0 }
}

/* Claves persistidas: parte del esquema, no renombrarlas sin migración. */
internal val ScheduleStatus.dbValue: String
    get() = when (this) {
        ScheduleStatus.PROVISIONAL -> "provisional"
        ScheduleStatus.CONFIRMED -> "confirmed"
    }

internal fun scheduleStatusFromDb(value: String): ScheduleStatus =
    ScheduleStatus.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Estado de horario desconocido en la base de datos: $value")

private fun ScheduleEntity.toDomain() = Schedule(
    id = id,
    studentProgramId = studentProgramId,
    academicPeriodId = academicPeriodId,
    status = scheduleStatusFromDb(status),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

private fun Schedule.toEntity() = ScheduleEntity(id, studentProgramId, academicPeriodId, status.dbValue, createdAt.toEpochMilli(), updatedAt.toEpochMilli())

private fun ScheduleBlockEntity.toDomain() = ScheduleBlock(
    id = id,
    scheduleId = scheduleId,
    subjectId = subjectId,
    title = title,
    dayOfWeek = DayOfWeek.of(dayOfWeek),
    startMinute = startMinute,
    endMinute = endMinute,
    location = location,
    instructor = instructor,
    groupLabel = groupLabel,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

private fun ScheduleBlock.toEntity() = ScheduleBlockEntity(
    id = id,
    scheduleId = scheduleId,
    subjectId = subjectId,
    title = title,
    dayOfWeek = dayOfWeek.value,
    startMinute = startMinute,
    endMinute = endMinute,
    location = location,
    instructor = instructor,
    groupLabel = groupLabel,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)
