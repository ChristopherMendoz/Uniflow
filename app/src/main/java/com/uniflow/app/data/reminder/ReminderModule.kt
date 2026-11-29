package com.uniflow.app.data.reminder

import com.uniflow.app.domain.common.ReminderScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ReminderModule {
    @Binds
    abstract fun bindReminderScheduler(scheduler: WorkManagerReminderScheduler): ReminderScheduler
}
