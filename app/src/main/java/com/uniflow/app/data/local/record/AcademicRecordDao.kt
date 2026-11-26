package com.uniflow.app.data.local.record

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Registro con sus intentos, leídos de forma consistente. Los intentos se ordenan en el mapper. */
data class RecordWithAttempts(
    @Embedded val record: AcademicRecordEntity,
    @Relation(parentColumn = "id", entityColumn = "academic_record_id")
    val attempts: List<CourseAttemptEntity>,
)

/**
 * Las consultas se limitan siempre a un programa. Las operaciones que tocan registro e intentos
 * a la vez las agrupa el caso de uso en una transacción (`TransactionRunner`).
 */
@Dao
interface AcademicRecordDao {

    @Query("SELECT * FROM academic_record WHERE student_program_id = :programId ORDER BY created_at, id")
    fun observeRecords(programId: String): Flow<List<AcademicRecordEntity>>

    /** Todos los historiales del programa, para evaluar requisitos sin una consulta por asignatura. */
    @Transaction
    @Query("SELECT * FROM academic_record WHERE student_program_id = :programId ORDER BY created_at, id")
    fun observeHistories(programId: String): Flow<List<RecordWithAttempts>>

    @Transaction
    @Query("SELECT * FROM academic_record WHERE student_program_id = :programId AND subject_id = :subjectId")
    fun observeHistory(programId: String, subjectId: String): Flow<RecordWithAttempts?>

    @Transaction
    @Query("SELECT * FROM academic_record WHERE student_program_id = :programId AND subject_id = :subjectId")
    suspend fun getHistory(programId: String, subjectId: String): RecordWithAttempts?

    @Transaction
    @Query("SELECT * FROM academic_record WHERE id = :recordId")
    suspend fun getHistoryById(recordId: String): RecordWithAttempts?

    @Query("SELECT * FROM course_attempt WHERE id = :id")
    suspend fun getAttempt(id: String): CourseAttemptEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRecord(record: AcademicRecordEntity)

    @Query("UPDATE academic_record SET current_status = :status, updated_at = :updatedAt WHERE id = :recordId")
    suspend fun updateRecordStatus(recordId: String, status: String, updatedAt: Long): Int

    /** Lanza `SQLiteConstraintException` si el registro todavía tiene intentos. */
    @Query("DELETE FROM academic_record WHERE id = :recordId")
    suspend fun deleteRecord(recordId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAttempt(attempt: CourseAttemptEntity)

    @Update
    suspend fun updateAttempt(attempt: CourseAttemptEntity): Int

    @Query("DELETE FROM course_attempt WHERE id = :id")
    suspend fun deleteAttempt(id: String): Int
}
