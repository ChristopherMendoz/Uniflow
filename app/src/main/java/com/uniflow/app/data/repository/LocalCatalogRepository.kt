package com.uniflow.app.data.repository

import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.catalog.CatalogDao
import com.uniflow.app.data.mapper.toDomain
import com.uniflow.app.domain.model.AcademicProgram
import com.uniflow.app.domain.model.Country
import com.uniflow.app.domain.model.Faculty
import com.uniflow.app.domain.model.University
import com.uniflow.app.domain.repository.CatalogRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class LocalCatalogRepository @Inject constructor(
    private val dao: CatalogDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : CatalogRepository {

    override fun observeCountries(): Flow<List<Country>> =
        dao.observeCountries().map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override fun observeUniversities(countryId: String): Flow<List<University>> =
        dao.observeActiveUniversities(countryId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override fun observeFaculties(universityId: String): Flow<List<Faculty>> =
        dao.observeActiveFaculties(universityId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override fun observeAcademicPrograms(universityId: String, facultyId: String?): Flow<List<AcademicProgram>> =
        dao.observeActiveAcademicPrograms(universityId, facultyId)
            .map { list -> list.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getUniversity(id: String): University? = withContext(ioDispatcher) {
        dao.getUniversity(id)?.toDomain()
    }

    override suspend fun getFaculty(id: String): Faculty? = withContext(ioDispatcher) {
        dao.getFaculty(id)?.toDomain()
    }

    override suspend fun getAcademicProgram(id: String): AcademicProgram? = withContext(ioDispatcher) {
        dao.getAcademicProgram(id)?.toDomain()
    }
}
