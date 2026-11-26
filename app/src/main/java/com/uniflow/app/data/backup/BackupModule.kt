package com.uniflow.app.data.backup

import com.uniflow.app.domain.common.AppRestarter
import com.uniflow.app.domain.repository.BackupRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class BackupModule {

    @Binds
    abstract fun bindBackupRepository(repository: LocalBackupRepository): BackupRepository

    @Binds
    abstract fun bindAppRestarter(restarter: AndroidAppRestarter): AppRestarter
}
