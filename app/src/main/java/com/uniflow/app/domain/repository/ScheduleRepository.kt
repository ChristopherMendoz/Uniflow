package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.Schedule
import com.uniflow.app.domain.model.ScheduleBlock
import com.uniflow.app.domain.model.ScheduleStatus
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Horarios por período académico. Las reglas y transacciones pertenecen a los casos de uso. */
interface ScheduleRepository {
    fun observeSchedule(periodId: String): Flow<Schedule?>
    suspend fun getSchedule(periodId: String): Schedule?
    suspend fun getScheduleById(id: String): Schedule?

    /** Bloques del período por día y hora de inicio. */
    fun observeBlocks(periodId: String): Flow<List<ScheduleBlock>>
    suspend fun getBlocks(periodId: String): List<ScheduleBlock>
    suspend fun getBlock(id: String): ScheduleBlock?

    /** Cuántos bloques tiene el horario del período (para avisar antes de borrarlo). */
    suspend fun countBlocks(periodId: String): Int

    /** Falla si el período ya tiene horario. */
    suspend fun createSchedule(schedule: Schedule)
    suspend fun updateStatus(scheduleId: String, status: ScheduleStatus, updatedAt: Instant): Boolean

    suspend fun createBlock(block: ScheduleBlock)
    suspend fun updateBlock(block: ScheduleBlock): Boolean
    suspend fun deleteBlock(id: String): Boolean
}
