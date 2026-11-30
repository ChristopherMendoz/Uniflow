package com.uniflow.app.data.local.program

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Los programas se archivan cambiando `status`. Solo se borra uno vacío (sin pensum ni otros
 * datos): las FK `RESTRICT` de las tablas que lo referencian impiden borrar uno con datos.
 */
@Dao
interface StudentProgramDao {

    @Query(
        "SELECT * FROM student_program WHERE student_id = :studentId AND status = :status " +
            "ORDER BY created_at ASC, id ASC",
    )
    fun observePrograms(studentId: String, status: String): Flow<List<StudentProgramEntity>>

    @Query("SELECT * FROM student_program WHERE id = :id")
    suspend fun getProgram(id: String): StudentProgramEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(program: StudentProgramEntity)

    /** Devuelve el número de filas actualizadas (0 si el programa no existe). */
    @Update
    suspend fun update(program: StudentProgramEntity): Int

    /** Pensum adoptado (activo o histórico) o pensum personal propio. */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM student_curriculum WHERE student_program_id = :id) " +
            "OR EXISTS(SELECT 1 FROM curriculum WHERE owner_program_id = :id)",
    )
    suspend fun hasCurriculum(id: String): Boolean

    /** Lanza `SQLiteConstraintException` si otra tabla lo referencia (pensum, períodos, tareas…). */
    @Query("DELETE FROM student_program WHERE id = :id")
    suspend fun delete(id: String): Int
}
