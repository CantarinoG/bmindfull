package com.bmindfull.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.bmindfull.core.reflection.ReflectionStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules ORDER BY position, name")
    fun observeAll(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules WHERE id = :id")
    suspend fun get(id: String): RuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: RuleEntity)

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ReflectionDao {
    @Insert
    suspend fun insert(reflection: ReflectionEntity): Long

    @Update
    suspend fun update(reflection: ReflectionEntity)

    @Query("DELETE FROM reflections WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM reflections WHERE id = :id")
    suspend fun get(id: Long): ReflectionEntity?

    @Query("SELECT * FROM reflections ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<ReflectionEntity>>

    @Query("SELECT * FROM reflections WHERE status IN (:statuses) ORDER BY createdAtMillis")
    suspend fun withStatus(statuses: List<ReflectionStatus>): List<ReflectionEntity>
}
