package com.uniflow.app.data.local.curriculum

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CurriculumDao {

    @Query("SELECT * FROM curriculum WHERE owner_program_id = :programId AND origin = 'custom' ORDER BY created_at, id")
    fun observeCustomCurricula(programId: String): Flow<List<CurriculumEntity>>

    @Query("SELECT * FROM curriculum_version WHERE curriculum_id = :curriculumId ORDER BY created_at, id")
    fun observeVersions(curriculumId: String): Flow<List<CurriculumVersionEntity>>

    @Query("SELECT * FROM curriculum_period WHERE curriculum_version_id = :versionId ORDER BY sequence")
    fun observePeriods(versionId: String): Flow<List<CurriculumPeriodEntity>>

    @Query("SELECT * FROM curriculum WHERE id = :id")
    suspend fun getCurriculum(id: String): CurriculumEntity?

    @Query("SELECT * FROM curriculum_version WHERE id = :id")
    suspend fun getVersion(id: String): CurriculumVersionEntity?

    @Query("SELECT * FROM curriculum_period WHERE id = :id")
    suspend fun getPeriod(id: String): CurriculumPeriodEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM curriculum_version WHERE curriculum_id = :curriculumId AND version_label = :label)")
    suspend fun versionLabelExists(curriculumId: String, label: String): Boolean

    @Query("SELECT COALESCE(MAX(sequence), 0) FROM curriculum_period WHERE curriculum_version_id = :versionId")
    suspend fun maxPeriodSequence(versionId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCurriculum(curriculum: CurriculumEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertVersion(version: CurriculumVersionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPeriod(period: CurriculumPeriodEntity)

    @Update
    suspend fun updatePeriod(period: CurriculumPeriodEntity): Int

    /** Pensum y primera versión juntos: no puede quedar un pensum sin versión. */
    @Transaction
    suspend fun insertCurriculumWithVersion(curriculum: CurriculumEntity, version: CurriculumVersionEntity) {
        insertCurriculum(curriculum)
        insertVersion(version)
    }

    /**
     * Inserta el período con la siguiente secuencia de su versión. La lectura del máximo y la
     * inserción van en la misma transacción; el índice único (versión, secuencia) impide duplicados.
     */
    @Transaction
    suspend fun appendPeriod(period: CurriculumPeriodEntity): CurriculumPeriodEntity {
        val appended = period.copy(sequence = maxPeriodSequence(period.curriculumVersionId) + 1)
        insertPeriod(appended)
        return appended
    }
}
