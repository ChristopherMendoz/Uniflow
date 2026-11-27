package com.uniflow.app.data.local.schedule

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import com.uniflow.app.data.local.curriculum.SubjectEntity
import com.uniflow.app.data.local.period.AcademicPeriodEntity
import com.uniflow.app.data.local.program.StudentProgramEntity
import kotlinx.coroutines.flow.Flow

/**
 * Horario de un período académico real (esquema v16, DATABASE_SCHEMA §3.8 y §8).
 *
 * - `UNIQUE(academic_period_id)`: un horario por período (decisión del usuario).
 * - Período con CASCADE: el horario no tiene sentido sin su período. El programa, con RESTRICT,
 *   como el resto de datos del estudiante.
 * - `status`: `provisional` o `confirmed`.
 */
@Entity(
    tableName = "schedule",
    foreignKeys = [
        ForeignKey(
            entity = StudentProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["student_program_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AcademicPeriodEntity::class,
            parentColumns = ["id"],
            childColumns = ["academic_period_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["academic_period_id"], unique = true),
        Index(value = ["student_program_id"]),
    ],
)
data class ScheduleEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "student_program_id") val studentProgramId: String,
    @ColumnInfo(name = "academic_period_id") val academicPeriodId: String,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/**
 * Bloque semanal del horario: una asignatura del programa ([subjectId]) o una actividad con
 * nombre ([title]); el dominio exige uno de los dos.
 *
 * - `day_of_week`: 1 = lunes … 7 = domingo (ISO-8601).
 * - `start_minute` < `end_minute`, minutos desde las 00:00 (0..1440). Lo valida el dominio.
 * - Horario y asignatura con CASCADE: el bloque no tiene valor sin ellos (como la planificación).
 */
@Entity(
    tableName = "schedule_block",
    foreignKeys = [
        ForeignKey(
            entity = ScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["schedule_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["schedule_id"]),
        Index(value = ["subject_id"]),
    ],
)
data class ScheduleBlockEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "schedule_id") val scheduleId: String,
    @ColumnInfo(name = "subject_id") val subjectId: String?,
    @ColumnInfo(name = "title") val title: String?,
    @ColumnInfo(name = "day_of_week") val dayOfWeek: Int,
    @ColumnInfo(name = "start_minute") val startMinute: Int,
    @ColumnInfo(name = "end_minute") val endMinute: Int,
    @ColumnInfo(name = "location") val location: String?,
    @ColumnInfo(name = "instructor") val instructor: String?,
    @ColumnInfo(name = "group_label") val groupLabel: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** Las consultas se limitan a un período (y por él, a un programa). */
@Dao
interface ScheduleDao {

    @Query("SELECT * FROM schedule WHERE academic_period_id = :periodId")
    fun observeByPeriod(periodId: String): Flow<ScheduleEntity?>

    @Query("SELECT * FROM schedule WHERE academic_period_id = :periodId")
    suspend fun getByPeriod(periodId: String): ScheduleEntity?

    @Query(
        "SELECT schedule_block.* FROM schedule_block JOIN schedule ON schedule.id = schedule_block.schedule_id " +
            "WHERE schedule.academic_period_id = :periodId ORDER BY day_of_week, start_minute, end_minute, schedule_block.id",
    )
    fun observeBlocksByPeriod(periodId: String): Flow<List<ScheduleBlockEntity>>

    @Query(
        "SELECT schedule_block.* FROM schedule_block JOIN schedule ON schedule.id = schedule_block.schedule_id " +
            "WHERE schedule.academic_period_id = :periodId ORDER BY day_of_week, start_minute, end_minute, schedule_block.id",
    )
    suspend fun getBlocksByPeriod(periodId: String): List<ScheduleBlockEntity>

    @Query("SELECT COUNT(*) FROM schedule_block JOIN schedule ON schedule.id = schedule_block.schedule_id WHERE schedule.academic_period_id = :periodId")
    suspend fun countBlocksByPeriod(periodId: String): Int

    @Query("SELECT * FROM schedule_block WHERE id = :id")
    suspend fun getBlock(id: String): ScheduleBlockEntity?

    @Query("SELECT * FROM schedule WHERE id = :id")
    suspend fun getSchedule(id: String): ScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSchedule(schedule: ScheduleEntity)

    @Query("UPDATE schedule SET status = :status, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, updatedAt: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBlock(block: ScheduleBlockEntity)

    @Update
    suspend fun updateBlock(block: ScheduleBlockEntity): Int

    @Query("DELETE FROM schedule_block WHERE id = :id")
    suspend fun deleteBlock(id: String): Int
}
