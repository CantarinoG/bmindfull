package com.bmindfull.app.data

import com.bmindfull.core.reflection.Reflection
import com.bmindfull.core.reflection.ReflectionStatus
import com.bmindfull.core.rule.Rule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RuleRepository(private val dao: RuleDao) {
    fun observeAll(): Flow<List<Rule>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun get(id: String): Rule? = dao.get(id)?.toDomain()

    suspend fun save(rule: Rule, position: Int = 0) = dao.upsert(rule.toEntity(position))

    suspend fun delete(id: String) = dao.delete(id)
}

class ReflectionRepository(private val dao: ReflectionDao) {
    fun observeAll(): Flow<List<Reflection>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun get(id: Long): Reflection? = dao.get(id)?.toDomain()

    /** Inserts a new reflection and returns it with its generated id. */
    suspend fun add(reflection: Reflection): Reflection =
        reflection.copy(id = dao.insert(reflection.toEntity()))

    suspend fun update(reflection: Reflection) = dao.update(reflection.toEntity())

    suspend fun delete(id: Long) = dao.delete(id)

    /** Reflections awaiting an AI verdict (e.g. written offline). */
    suspend fun pendingVerification(): List<Reflection> =
        dao.withStatus(listOf(ReflectionStatus.PendingVerification)).map { it.toDomain() }

    /** Blocks that should currently be on screen: waiting for text, or text that was rejected. */
    suspend fun blocking(): List<Reflection> =
        dao.withStatus(listOf(ReflectionStatus.Blocked, ReflectionStatus.Rejected)).map { it.toDomain() }

    /** Blocks that are still unresolved: no text yet, or text awaiting/failing verification. */
    suspend fun unresolved(): List<Reflection> =
        dao.withStatus(
            listOf(ReflectionStatus.Blocked, ReflectionStatus.PendingVerification, ReflectionStatus.Rejected),
        ).map { it.toDomain() }
}
