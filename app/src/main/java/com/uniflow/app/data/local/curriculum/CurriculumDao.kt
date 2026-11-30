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

    @Query(
        "SELECT * FROM curriculum WHERE academic_program_id = :academicProgramId AND origin = 'catalog' " +
            "ORDER BY name COLLATE NOCASE, id",
    )
    fun observeCatalogCurricula(academicProgramId: String): Flow<List<CurriculumEntity>>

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

    @Query("UPDATE curriculum_period SET sequence = :sequence WHERE id = :id")
    suspend fun setPeriodSequence(id: String, sequence: Int)

    @Query("SELECT id FROM curriculum_period WHERE curriculum_version_id = :versionId ORDER BY sequence")
    suspend fun periodIds(versionId: String): List<String>

    /**
     * Asigna las secuencias 1..n en el orden dado. Se hace en dos fases (primero valores
     * negativos temporales) para no chocar con `UNIQUE(curriculum_version_id, sequence)`.
     */
    @Transaction
    suspend fun reorderPeriods(orderedIds: List<String>) {
        orderedIds.forEachIndexed { index, id -> setPeriodSequence(id, -(index + 1)) }
        orderedIds.forEachIndexed { index, id -> setPeriodSequence(id, index + 1) }
    }

    @Query("DELETE FROM curriculum_period WHERE id = :id")
    suspend fun deletePeriodRow(id: String): Int

    /** Borra el período y compacta las secuencias de los demás de su versión. */
    @Transaction
    suspend fun deletePeriodAndCompact(periodId: String): Int {
        val period = getPeriod(periodId) ?: return 0
        val deleted = deletePeriodRow(periodId)
        reorderPeriods(periodIds(period.curriculumVersionId))
        return deleted
    }

    @Query("UPDATE curriculum_subject SET display_order = :order WHERE id = :id")
    suspend fun setDisplayOrder(id: String, order: Int)

    @Transaction
    suspend fun reorderSubjects(orderedIds: List<String>) {
        orderedIds.forEachIndexed { index, id -> setDisplayOrder(id, index + 1) }
    }

    @Query("DELETE FROM curriculum_subject WHERE id = :id")
    suspend fun deleteCurriculumSubjectRow(id: String): Int

    @Query("SELECT COUNT(*) FROM curriculum_subject WHERE subject_id = :subjectId")
    suspend fun countPlacements(subjectId: String): Int

    @Query("SELECT * FROM subject WHERE id = :id")
    suspend fun getSubject(id: String): SubjectEntity?

    /** Solo asignaturas personales: las del catálogo nunca se borran desde el estudiante. */
    @Query("DELETE FROM subject WHERE id = :id AND origin = 'custom'")
    suspend fun deleteCustomSubject(id: String): Int

    /**
     * Borra la ubicación (sus requisitos y equivalencias caen en cascada) y la asignatura personal
     * si ya no está en ningún otro pensum.
     */
    @Transaction
    suspend fun deletePlacedSubject(id: String): Int {
        val placement = getCurriculumSubject(id) ?: return 0
        val deleted = deleteCurriculumSubjectRow(id)
        if (countPlacements(placement.subjectId) == 0) deleteCustomSubject(placement.subjectId)
        return deleted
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
