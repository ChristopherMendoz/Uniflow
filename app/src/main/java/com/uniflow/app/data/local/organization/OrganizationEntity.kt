package com.uniflow.app.data.local.organization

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
import com.uniflow.app.data.local.program.StudentProgramEntity
import kotlinx.coroutines.flow.Flow

/*
 * Organización personal (esquema v17, DATABASE_SCHEMA §3.9 y §8): tareas, entregas y exámenes.
 *
 * - Programa con RESTRICT, como el resto de datos del estudiante.
 * - Asignatura opcional con SET NULL: la tarea o el examen siguen teniendo sentido sin ella.
 * - Fecha como día de época y hora como minutos desde las 00:00, ambas opcionales y en hora local:
 *   una entrega «el viernes a las 23:59» no se desplaza si cambia la zona horaria del dispositivo.
 * - `reminder_minutes` (v18, #41): antelación del aviso en minutos; `NULL` = sin recordatorio.
 */

@Entity(
    tableName = "task",
    foreignKeys = [
        ForeignKey(
            entity = StudentProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["student_program_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["student_program_id", "due_date"]),
        Index(value = ["subject_id"]),
    ],
)
data class TaskEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "student_program_id") val studentProgramId: String,
    @ColumnInfo(name = "subject_id") val subjectId: String?,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "description") val description: String?,
    @ColumnInfo(name = "due_date") val dueDate: Long?,
    @ColumnInfo(name = "due_minute") val dueMinute: Int?,
    /** `low`, `medium` o `high`. */
    @ColumnInfo(name = "priority") val priority: String,
    /** `pending` o `done`. */
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "completed_at") val completedAt: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "reminder_minutes") val reminderMinutes: Int? = null,
)

@Entity(
    tableName = "exam",
    foreignKeys = [
        ForeignKey(
            entity = StudentProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["student_program_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["student_program_id", "exam_date"]),
        Index(value = ["subject_id"]),
    ],
)
data class ExamEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "student_program_id") val studentProgramId: String,
    @ColumnInfo(name = "subject_id") val subjectId: String?,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "exam_date") val examDate: Long?,
    @ColumnInfo(name = "start_minute") val startMinute: Int?,
    @ColumnInfo(name = "location") val location: String?,
    @ColumnInfo(name = "notes") val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "reminder_minutes") val reminderMinutes: Int? = null,
)

/** Las consultas se limitan siempre a un programa. */
@Dao
interface OrganizationDao {

    @Query("SELECT * FROM task WHERE student_program_id = :programId ORDER BY due_date IS NULL, due_date, due_minute IS NULL, due_minute, created_at, id")
    fun observeTasks(programId: String): Flow<List<TaskEntity>>

    /** De todos los programas: los recordatorios se envían aunque el programa no sea el actual. */
    @Query("SELECT * FROM task WHERE reminder_minutes IS NOT NULL AND due_date IS NOT NULL AND status = 'pending'")
    suspend fun getTasksWithReminder(): List<TaskEntity>

    @Query("SELECT * FROM task WHERE id = :id")
    suspend fun getTask(id: String): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTask(task: TaskEntity)

    @Update
    suspend fun updateTask(task: TaskEntity): Int

    @Query("DELETE FROM task WHERE id = :id")
    suspend fun deleteTask(id: String): Int

    @Query("SELECT * FROM exam WHERE student_program_id = :programId ORDER BY exam_date IS NULL, exam_date, start_minute IS NULL, start_minute, created_at, id")
    fun observeExams(programId: String): Flow<List<ExamEntity>>

    @Query("SELECT * FROM exam WHERE reminder_minutes IS NOT NULL AND exam_date IS NOT NULL")
    suspend fun getExamsWithReminder(): List<ExamEntity>

    @Query("SELECT * FROM exam WHERE id = :id")
    suspend fun getExam(id: String): ExamEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExam(exam: ExamEntity)

    @Update
    suspend fun updateExam(exam: ExamEntity): Int

    @Query("DELETE FROM exam WHERE id = :id")
    suspend fun deleteExam(id: String): Int
}
