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

    /** Asignaturas de la versión: por período (las sin período al final) y orden de presentación. */
    @Transaction
    @Query(
        "SELECT cs.* FROM curriculum_subject cs " +
            "LEFT JOIN curriculum_period p ON p.id = cs.curriculum_period_id " +
            "WHERE cs.curriculum_version_id = :versionId " +
            "ORDER BY p.sequence IS NULL, p.sequence, cs.display_order, cs.id",
    )
    fun observePlacedSubjects(versionId: String): Flow<List<PlacedSubjectRow>>

    @Transaction
    @Query("SELECT * FROM curriculum_subject WHERE id = :id")
    suspend fun getPlacedSubject(id: String): PlacedSubjectRow?

    @Query(
        "SELECT COALESCE(MAX(display_order), 0) FROM curriculum_subject " +
            "WHERE curriculum_version_id = :versionId AND curriculum_period_id IS :periodId",
    )
    suspend fun maxDisplayOrder(versionId: String, periodId: String?): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSubject(subject: SubjectEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCurriculumSubject(placement: CurriculumSubjectEntity)

    @Update
    suspend fun updateSubject(subject: SubjectEntity): Int

    @Update
    suspend fun updateCurriculumSubject(placement: CurriculumSubjectEntity): Int

    @Query("SELECT * FROM curriculum_subject WHERE id = :id")
    suspend fun getCurriculumSubject(id: String): CurriculumSubjectEntity?

    /** Asignatura y ubicación juntas, al final de su período. */
    @Transaction
    suspend fun addSubject(subject: SubjectEntity, placement: CurriculumSubjectEntity): CurriculumSubjectEntity {
        insertSubject(subject)
        val placed = placement.copy(
            displayOrder = maxDisplayOrder(placement.curriculumVersionId, placement.curriculumPeriodId) + 1,
        )
        insertCurriculumSubject(placed)
        return placed
    }

    @Transaction
    suspend fun updatePlacedSubject(subject: SubjectEntity, placement: CurriculumSubjectEntity): Boolean =
        updateSubject(subject) > 0 && updateCurriculumSubject(placement) > 0

    /** Mueve la ubicación al final del período destino. */
    @Transaction
    suspend fun movePlacement(id: String, periodId: String?): CurriculumSubjectEntity? {
        val current = getCurriculumSubject(id) ?: return null
        val moved = current.copy(
            curriculumPeriodId = periodId,
            displayOrder = maxDisplayOrder(current.curriculumVersionId, periodId) + 1,
        )
        updateCurriculumSubject(moved)
        return moved
    }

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
