package com.uniflow.app.data.local.period

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Todas las consultas se limitan a un programa: los períodos no se mezclan entre programas. */
@Dao
interface AcademicPeriodDao {

    /** Por fecha de inicio (los que no tienen, al final) y después por orden de creación. */
    @Query(
        "SELECT * FROM academic_period WHERE student_program_id = :programId " +
            "ORDER BY start_date IS NULL, start_date, created_at, id",
    )
    fun observeByProgram(programId: String): Flow<List<AcademicPeriodEntity>>

    @Query(
        "SELECT * FROM academic_period WHERE student_program_id = :programId " +
            "ORDER BY start_date IS NULL, start_date, created_at, id",
    )
    suspend fun getByProgram(programId: String): List<AcademicPeriodEntity>

    @Query("SELECT * FROM academic_period WHERE id = :id")
    suspend fun get(id: String): AcademicPeriodEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(period: AcademicPeriodEntity)

    /** Devuelve el número de filas actualizadas (0 si no existe). */
    @Update
    suspend fun update(period: AcademicPeriodEntity): Int

    /** Lanza `SQLiteConstraintException` si otra tabla lo referencia (intentos, #25). */
    @Query("DELETE FROM academic_period WHERE id = :id")
    suspend fun delete(id: String): Int
}
