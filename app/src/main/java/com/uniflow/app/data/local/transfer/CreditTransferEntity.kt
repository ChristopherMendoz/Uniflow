package com.uniflow.app.data.local.transfer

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

/**
 * Convalidación de una asignatura por estudios en otra institución (esquema v14,
 * DATABASE_SCHEMA §3.6 y §8). Cuenta como aprobada **sin crear un intento**.
 *
 * - `UNIQUE(student_program_id, subject_id)`: una convalidación por asignatura y programa.
 * - FK con RESTRICT: es historial académico; un programa o una asignatura con convalidación no se
 *   borran en cascada.
 * - `resolution_date` como día de época.
 */
@Entity(
    tableName = "credit_transfer",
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
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["student_program_id", "subject_id"], unique = true),
        Index(value = ["subject_id"]),
    ],
)
data class CreditTransferEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "student_program_id") val studentProgramId: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "source_institution") val sourceInstitution: String,
    @ColumnInfo(name = "source_subject_name") val sourceSubjectName: String?,
    @ColumnInfo(name = "resolution_date") val resolutionDate: Long?,
    @ColumnInfo(name = "notes") val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** Las consultas se limitan siempre a un programa. */
@Dao
interface CreditTransferDao {

    @Query("SELECT * FROM credit_transfer WHERE student_program_id = :programId ORDER BY created_at, id")
    fun observeByProgram(programId: String): Flow<List<CreditTransferEntity>>

    @Query("SELECT * FROM credit_transfer WHERE student_program_id = :programId AND subject_id = :subjectId")
    fun observe(programId: String, subjectId: String): Flow<CreditTransferEntity?>

    @Query("SELECT * FROM credit_transfer WHERE student_program_id = :programId AND subject_id = :subjectId")
    suspend fun get(programId: String, subjectId: String): CreditTransferEntity?

    @Query("SELECT * FROM credit_transfer WHERE id = :id")
    suspend fun getById(id: String): CreditTransferEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transfer: CreditTransferEntity)

    @Update
    suspend fun update(transfer: CreditTransferEntity): Int

    @Query("DELETE FROM credit_transfer WHERE id = :id")
    suspend fun delete(id: String): Int
}
