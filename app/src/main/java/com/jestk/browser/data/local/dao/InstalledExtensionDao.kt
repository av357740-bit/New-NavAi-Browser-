package com.jestk.browser.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.jestk.browser.data.local.entity.InstalledExtensionEntity
import kotlinx.coroutines.flow.Flow

/** DAO for the `installed_extensions` table (deterministic ordering by name then id). */
@Dao
interface InstalledExtensionDao {
    @Query("SELECT * FROM installed_extensions ORDER BY isBuiltIn DESC, name ASC, id ASC")
    fun observeAll(): Flow<List<InstalledExtensionEntity>>

    @Query("SELECT * FROM installed_extensions ORDER BY isBuiltIn DESC, name ASC, id ASC")
    suspend fun getAll(): List<InstalledExtensionEntity>

    @Query("SELECT * FROM installed_extensions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): InstalledExtensionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: InstalledExtensionEntity)

    @Query("UPDATE installed_extensions SET enabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long)

    @Query("UPDATE installed_extensions SET allowPrivateBrowsing = :allowed, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setAllowedInPrivateBrowsing(id: String, allowed: Boolean, updatedAt: Long)

    @Query("UPDATE installed_extensions SET pinnedToMenu = :pinned, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setPinnedToMenu(id: String, pinned: Boolean, updatedAt: Long)

    @Query("DELETE FROM installed_extensions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM installed_extensions")
    suspend fun deleteAll()
}
