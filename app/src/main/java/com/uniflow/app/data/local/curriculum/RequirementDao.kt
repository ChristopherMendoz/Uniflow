package com.uniflow.app.data.local.curriculum

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface RequirementDao {

    @Transaction
    @Query(
        "SELECT g.* FROM requirement_group g " +
            "JOIN curriculum_subject cs ON cs.id = g.target_curriculum_subject_id " +
            "WHERE cs.curriculum_version_id = :versionId " +
            "ORDER BY g.target_curriculum_subject_id, g.display_order, g.id",
    )
    fun observeGroups(versionId: String): Flow<List<RequirementGroupWithConditions>>

    @Transaction
    @Query("SELECT * FROM requirement_group WHERE id = :id")
    suspend fun getGroup(id: String): RequirementGroupWithConditions?

    @Query("SELECT COALESCE(MAX(display_order), 0) FROM requirement_group WHERE target_curriculum_subject_id = :targetId")
    suspend fun maxGroupOrder(targetId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGroup(group: RequirementGroupEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertConditions(conditions: List<RequirementConditionEntity>)

    @Query("DELETE FROM requirement_condition WHERE group_id = :groupId")
    suspend fun deleteConditions(groupId: String)

    @Query("DELETE FROM requirement_group WHERE id = :id")
    suspend fun deleteGroup(id: String): Int

    /** Grupo y condiciones juntos: nunca queda un grupo vacío. */
    @Transaction
    suspend fun createGroup(group: RequirementGroupEntity, conditions: List<RequirementConditionEntity>): RequirementGroupEntity {
        val ordered = group.copy(displayOrder = maxGroupOrder(group.targetCurriculumSubjectId) + 1)
        insertGroup(ordered)
        insertConditions(conditions)
        return ordered
    }

    @Transaction
    suspend fun replaceConditions(groupId: String, conditions: List<RequirementConditionEntity>) {
        deleteConditions(groupId)
        insertConditions(conditions)
    }

    @Query(
        "SELECT DISTINCT s.name FROM requirement_condition c " +
            "JOIN requirement_group g ON g.id = c.group_id " +
            "JOIN curriculum_subject t ON t.id = g.target_curriculum_subject_id " +
            "JOIN subject s ON s.id = t.subject_id " +
            "WHERE c.required_curriculum_subject_id = :curriculumSubjectId ORDER BY s.name",
    )
    suspend fun requiredByNames(curriculumSubjectId: String): List<String>

    @Query("SELECT * FROM curriculum_subject_equivalence WHERE curriculum_subject_id = :curriculumSubjectId ORDER BY id")
    fun observeEquivalences(curriculumSubjectId: String): Flow<List<SubjectEquivalenceEntity>>

    /**
     * Equivalencias de las asignaturas de una versión, con la **asignatura** (no la ubicación) de
     * la equivalente, que puede ser de otra versión: el historial se registra por asignatura.
     */
    @Query(
        "SELECT e.curriculum_subject_id AS curriculumSubjectId, eq.subject_id AS equivalentSubjectId " +
            "FROM curriculum_subject_equivalence e " +
            "JOIN curriculum_subject t ON t.id = e.curriculum_subject_id " +
            "JOIN curriculum_subject eq ON eq.id = e.equivalent_curriculum_subject_id " +
            "WHERE t.curriculum_version_id = :versionId ORDER BY e.id",
    )
    fun observeEquivalentSubjects(versionId: String): Flow<List<EquivalentSubjectRow>>

    @Query("SELECT * FROM curriculum_subject_equivalence WHERE id = :id")
    suspend fun getEquivalence(id: String): SubjectEquivalenceEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEquivalence(equivalence: SubjectEquivalenceEntity)

    @Query("DELETE FROM curriculum_subject_equivalence WHERE id = :id")
    suspend fun deleteEquivalence(id: String): Int
}

/** Ubicación de una asignatura y la asignatura que cuenta como ella. */
data class EquivalentSubjectRow(val curriculumSubjectId: String, val equivalentSubjectId: String)
