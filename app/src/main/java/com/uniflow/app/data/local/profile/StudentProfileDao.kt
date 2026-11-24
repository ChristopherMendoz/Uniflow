package com.uniflow.app.data.local.profile

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StudentProfileDao {

    // UniFlow 0.1 gestiona un único perfil por instalación; el orden hace la consulta determinista.
    @Query("SELECT * FROM student_profile ORDER BY created_at ASC, id ASC LIMIT 1")
    fun observeProfile(): Flow<StudentProfileEntity?>

    @Query("SELECT * FROM student_profile ORDER BY created_at ASC, id ASC LIMIT 1")
    suspend fun getProfile(): StudentProfileEntity?

    // ABORT (no REPLACE): REPLACE borraría y recrearía la fila, disparando cascadas futuras.
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(profile: StudentProfileEntity)

    /** Devuelve el número de filas actualizadas (0 si el perfil no existe). */
    @Update
    suspend fun update(profile: StudentProfileEntity): Int
}
