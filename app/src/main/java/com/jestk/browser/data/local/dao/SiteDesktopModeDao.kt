package com.jestk.browser.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.jestk.browser.data.local.entity.SiteDesktopModeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SiteDesktopModeDao {
    @Query("SELECT * FROM site_desktop_mode ORDER BY domain ASC")
    fun observeAll(): Flow<List<SiteDesktopModeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SiteDesktopModeEntity)

    @Query("DELETE FROM site_desktop_mode WHERE domain = :domain")
    suspend fun delete(domain: String)

    @Query("SELECT desktopMode FROM site_desktop_mode WHERE domain = :domain LIMIT 1")
    suspend fun getDesktopMode(domain: String): Boolean?
}
