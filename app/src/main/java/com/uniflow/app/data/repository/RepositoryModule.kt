package com.uniflow.app.data.repository

import com.uniflow.app.domain.repository.StudentProfileRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindStudentProfileRepository(
        repository: LocalStudentProfileRepository,
    ): StudentProfileRepository
}
