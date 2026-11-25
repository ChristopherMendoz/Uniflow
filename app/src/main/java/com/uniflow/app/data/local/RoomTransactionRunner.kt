package com.uniflow.app.data.local

import androidx.room.withTransaction
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.domain.common.TransactionRunner
import javax.inject.Inject

class RoomTransactionRunner @Inject constructor(
    private val database: AppDatabase,
) : TransactionRunner {
    override suspend fun <T> run(block: suspend () -> T): T = database.withTransaction { block() }
}
