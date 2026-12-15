package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.localify.app.data.local.entity.FolderRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderRuleDao {
    @Query("SELECT * FROM folder_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<FolderRuleEntity>>

    @Query("SELECT * FROM folder_rules")
    suspend fun getAll(): List<FolderRuleEntity>

    /** IGNORE (bukan REPLACE): aturan sama (volume, path, cakupan) tidak digandakan; mengembalikan -1 bila sudah ada. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: FolderRuleEntity): Long

    @Query("DELETE FROM folder_rules WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM folder_rules WHERE volume = :volume AND path = :path AND scope = :scope")
    suspend fun deleteExact(volume: String, path: String, scope: Int)

    @Query("DELETE FROM folder_rules WHERE presetKey = :key")
    suspend fun deleteByPreset(key: String)

    @Query("SELECT COUNT(*) FROM folder_rules WHERE presetKey = :key")
    suspend fun countByPreset(key: String): Int
}
