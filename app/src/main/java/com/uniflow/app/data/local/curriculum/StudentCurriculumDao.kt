package com.uniflow.app.data.local.curriculum

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface StudentCurriculumDao {

    @Query("SELECT * FROM student_curriculum WHERE student_program_id = :programId AND active_flag = 1")
    fun observeActive(programId: String): Flow<StudentCurriculumEntity?>

    @Query("SELECT * FROM student_curriculum WHERE student_program_id = :programId AND active_flag = 1")
    suspend fun getActive(programId: String): StudentCurriculumEntity?

    @Query("SELECT * FROM student_curriculum WHERE student_program_id = :programId ORDER BY adopted_at DESC, id DESC")
    fun observeHistory(programId: String): Flow<List<StudentCurriculumEntity>>

    /** Cierra la asociación activa sin borrarla: queda como historial. */
    @Query(
        "UPDATE student_curriculum SET active_flag = NULL, ended_at = :endedAt " +
            "WHERE student_program_id = :programId AND active_flag = 1",
    )
    suspend fun endActive(programId: String, endedAt: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(association: StudentCurriculumEntity)

    @Transaction
    suspend fun adopt(association: StudentCurriculumEntity) {
        endActive(association.studentProgramId, association.adoptedAt)
        insert(association)
    }
}
