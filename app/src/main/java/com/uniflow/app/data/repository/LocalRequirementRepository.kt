package com.uniflow.app.data.repository

import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.curriculum.RequirementDao
import com.uniflow.app.data.mapper.toDomain
import com.uniflow.app.data.mapper.toEntity
import com.uniflow.app.domain.model.RequirementCondition
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.SubjectEquivalence
import com.uniflow.app.domain.repository.RequirementRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class LocalRequirementRepository @Inject constructor(
    private val dao: RequirementDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : RequirementRepository {

    override fun observeGroups(versionId: String): Flow<List<RequirementGroup>> =
        dao.observeGroups(versionId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override suspend fun getGroup(groupId: String): RequirementGroup? = withContext(ioDispatcher) {
        dao.getGroup(groupId)?.toDomain()
    }

    override suspend fun createGroup(group: RequirementGroup): RequirementGroup = withContext(ioDispatcher) {
        val stored = dao.createGroup(group.toEntity(), group.conditions.map { it.toEntity() })
        group.copy(displayOrder = stored.displayOrder)
    }

    override suspend fun replaceConditions(groupId: String, conditions: List<RequirementCondition>) =
        withContext(ioDispatcher) { dao.replaceConditions(groupId, conditions.map { it.toEntity() }) }

    override suspend fun deleteGroup(groupId: String): Boolean = withContext(ioDispatcher) { dao.deleteGroup(groupId) > 0 }

    override suspend fun requiredByNames(curriculumSubjectId: String): List<String> =
        withContext(ioDispatcher) { dao.requiredByNames(curriculumSubjectId) }

    override fun observeEquivalences(curriculumSubjectId: String): Flow<List<SubjectEquivalence>> =
        dao.observeEquivalences(curriculumSubjectId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override fun observeEquivalentSubjects(versionId: String): Flow<Map<String, List<String>>> =
        dao.observeEquivalentSubjects(versionId)
            .map { rows -> rows.groupBy({ it.curriculumSubjectId }, { it.equivalentSubjectId }) }
            .flowOn(ioDispatcher)

    override suspend fun getEquivalence(id: String): SubjectEquivalence? = withContext(ioDispatcher) {
        dao.getEquivalence(id)?.toDomain()
    }

    override suspend fun createEquivalence(equivalence: SubjectEquivalence) = withContext(ioDispatcher) {
        dao.insertEquivalence(equivalence.toEntity())
    }

    override suspend fun deleteEquivalence(id: String): Boolean = withContext(ioDispatcher) { dao.deleteEquivalence(id) > 0 }
}
