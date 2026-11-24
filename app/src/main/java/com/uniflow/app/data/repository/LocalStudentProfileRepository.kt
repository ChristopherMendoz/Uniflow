package com.uniflow.app.data.repository

import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.profile.StudentProfileDao
import com.uniflow.app.data.mapper.toDomain
import com.uniflow.app.data.mapper.toEntity
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.repository.StudentProfileRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class LocalStudentProfileRepository @Inject constructor(
    private val dao: StudentProfileDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : StudentProfileRepository {

    override fun observeProfile(): Flow<StudentProfile?> =
        dao.observeProfile()
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getProfile(): StudentProfile? = withContext(ioDispatcher) {
        dao.getProfile()?.toDomain()
    }

    override suspend fun createProfile(profile: StudentProfile) = withContext(ioDispatcher) {
        dao.insert(profile.toEntity())
    }

    override suspend fun updateProfile(profile: StudentProfile): Boolean = withContext(ioDispatcher) {
        dao.update(profile.toEntity()) > 0
    }
}
