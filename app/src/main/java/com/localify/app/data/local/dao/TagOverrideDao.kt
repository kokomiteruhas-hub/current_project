package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.localify.app.data.local.entity.TagOverrideEntity

@Dao
interface TagOverrideDao {
    @Query("SELECT * FROM tag_overrides WHERE canonicalKey = :key")
    suspend fun get(key: String): TagOverrideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(item: TagOverrideEntity)

    @Query("DELETE FROM tag_overrides WHERE canonicalKey = :key")
    suspend fun delete(key: String)
}
