package com.uniflow.app.data.local.program

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Sin operaciones de borrado: los programas se archivan cambiando `status`. */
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
}
