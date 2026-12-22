package com.jestk.browser.domain.repository

import com.jestk.browser.domain.model.BrowserExtension
import kotlinx.coroutines.flow.Flow

/**
 * Pure Kotlin repository contract storing metadata for installed WebExtensions.
 */
interface ExtensionRepository {
    fun observeAll(): Flow<List<BrowserExtension>>
    suspend fun getAll(): List<BrowserExtension>
    suspend fun getById(id: String): BrowserExtension?
    suspend fun upsert(extension: BrowserExtension)
    suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long)
    suspend fun setAllowedInPrivateBrowsing(id: String, allowed: Boolean, updatedAt: Long)
    suspend fun setPinnedToMenu(id: String, pinned: Boolean, updatedAt: Long)
    suspend fun deleteById(id: String)
    suspend fun deleteAll()
}
