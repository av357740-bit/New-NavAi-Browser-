package com.jestk.browser.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.jestk.browser.data.local.entity.SiteZoomEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SiteZoomDao {
    @Query("SELECT * FROM site_zoom ORDER BY host ASC")
    fun observeAll(): Flow<List<SiteZoomEntity>>

    @Query("SELECT * FROM site_zoom ORDER BY host ASC")
    suspend fun getAll(): List<SiteZoomEntity>

    @Query("SELECT * FROM site_zoom WHERE host = :host LIMIT 1")
    suspend fun getByHost(host: String): SiteZoomEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SiteZoomEntity)

    @Query("DELETE FROM site_zoom WHERE host = :host")
    suspend fun deleteByHost(host: String)

    @Query("DELETE FROM site_zoom")
    suspend fun deleteAll()
}
