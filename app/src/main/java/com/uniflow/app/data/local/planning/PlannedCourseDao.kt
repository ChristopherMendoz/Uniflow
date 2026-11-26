package com.uniflow.app.data.local.planning

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Todas las consultas se limitan a un programa. */
@Dao
interface PlannedCourseDao {

    @Query("SELECT * FROM planned_course WHERE student_program_id = :programId ORDER BY created_at, id")
    fun observeByProgram(programId: String): Flow<List<PlannedCourseEntity>>

    @Query("SELECT * FROM planned_course WHERE student_program_id = :programId")
    suspend fun getByProgram(programId: String): List<PlannedCourseEntity>

    @Query("SELECT * FROM planned_course WHERE id = :id")
    suspend fun get(id: String): PlannedCourseEntity?

    @Query("SELECT COUNT(*) FROM planned_course WHERE academic_period_id = :periodId")
    suspend fun countByPeriod(periodId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(courses: List<PlannedCourseEntity>)

    @Query("DELETE FROM planned_course WHERE id = :id")
    suspend fun delete(id: String): Int
}
