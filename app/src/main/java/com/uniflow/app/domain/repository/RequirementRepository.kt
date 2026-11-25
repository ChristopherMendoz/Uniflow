package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.RequirementCondition
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.SubjectEquivalence
import kotlinx.coroutines.flow.Flow

/** Persistencia de requisitos y equivalencias. Los casos de uso validan antes de escribir. */
interface RequirementRepository {
    /** Grupos de todas las asignaturas de la versión, con sus condiciones. */
    fun observeGroups(versionId: String): Flow<List<RequirementGroup>>
    suspend fun getGroup(groupId: String): RequirementGroup?

    /** Inserta el grupo (al final de los de su asignatura) y sus condiciones en una transacción. */
    suspend fun createGroup(group: RequirementGroup): RequirementGroup

    /** Sustituye todas las condiciones del grupo en una transacción. */
    suspend fun replaceConditions(groupId: String, conditions: List<RequirementCondition>)

    /** Borra el grupo y, en cascada, sus condiciones. */
    suspend fun deleteGroup(groupId: String): Boolean

    /** Nombres de las asignaturas que exigen a [curriculumSubjectId] en alguno de sus requisitos. */
    suspend fun requiredByNames(curriculumSubjectId: String): List<String>

    fun observeEquivalences(curriculumSubjectId: String): Flow<List<SubjectEquivalence>>

    /**
     * Para cada ubicación de la versión con equivalencias, los IDs de **asignatura** que cuentan
     * como ella (pueden ser de otra versión).
     */
    fun observeEquivalentSubjects(versionId: String): Flow<Map<String, List<String>>>
    suspend fun getEquivalence(id: String): SubjectEquivalence?
    suspend fun createEquivalence(equivalence: SubjectEquivalence)
    suspend fun deleteEquivalence(id: String): Boolean
}
