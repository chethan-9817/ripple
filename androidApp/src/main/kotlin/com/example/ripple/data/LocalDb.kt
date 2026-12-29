package com.example.ripple.data

import app.cash.sqldelight.Query
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.example.ripple.data.db.RippleDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Runs database work off the main thread. */
class LocalDb(val database: RippleDatabase, private val dispatcher: CoroutineDispatcher) {
    /** Everything in [block] is saved together or not at all. */
    suspend fun <T> transaction(block: RippleDatabase.() -> T): T = withContext(dispatcher) {
        database.transactionWithResult { database.block() }
    }

    fun <T : Any> list(query: Query<T>): Flow<List<T>> = query.asFlow().mapToList(dispatcher)

    fun <T : Any> oneOrNull(query: Query<T>): Flow<T?> = query.asFlow().mapToOneOrNull(dispatcher)
}
