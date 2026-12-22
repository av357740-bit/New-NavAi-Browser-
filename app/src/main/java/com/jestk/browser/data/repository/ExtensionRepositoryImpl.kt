package com.jestk.browser.data.repository

import com.jestk.browser.data.local.dao.InstalledExtensionDao
import com.jestk.browser.data.local.entity.InstalledExtensionEntity
import com.jestk.browser.domain.model.BrowserExtension
import com.jestk.browser.domain.repository.ExtensionRepository
import com.jestk.browser.engine.core.ExtensionSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Room-backed implementation of [ExtensionRepository]. */
class ExtensionRepositoryImpl(
    private val dao: InstalledExtensionDao,
) : ExtensionRepository {
    override fun observeAll(): Flow<List<BrowserExtension>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getAll(): List<BrowserExtension> =
        dao.getAll().map { it.toDomain() }

    override suspend fun getById(id: String): BrowserExtension? =
        dao.getById(id)?.toDomain()

    override suspend fun upsert(extension: BrowserExtension) {
        dao.upsert(extension.toEntity())
    }

    override suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long) {
        dao.setEnabled(id, enabled, updatedAt)
    }

    override suspend fun setAllowedInPrivateBrowsing(id: String, allowed: Boolean, updatedAt: Long) {
        dao.setAllowedInPrivateBrowsing(id, allowed, updatedAt)
    }

    override suspend fun setPinnedToMenu(id: String, pinned: Boolean, updatedAt: Long) {
        dao.setPinnedToMenu(id, pinned, updatedAt)
    }

    override suspend fun deleteById(id: String) {
        dao.deleteById(id)
    }

    override suspend fun deleteAll() {
        dao.deleteAll()
    }
}

private fun InstalledExtensionEntity.toDomain(): BrowserExtension = BrowserExtension(
    id = id,
    name = name,
    version = version,
    source = ExtensionSource.entries.find { it.name == source } ?: ExtensionSource.URL,
    installUri = installUri,
    enabled = enabled,
    allowPrivateBrowsing = allowPrivateBrowsing,
    pinnedToMenu = pinnedToMenu,
    isBuiltIn = isBuiltIn,
    description = description,
    homepageUrl = homepageUrl,
    installedAt = installedAt,
    updatedAt = updatedAt,
)

private fun BrowserExtension.toEntity(): InstalledExtensionEntity = InstalledExtensionEntity(
    id = id,
    name = name,
    version = version,
    source = source.name,
    installUri = installUri,
    enabled = enabled,
    allowPrivateBrowsing = allowPrivateBrowsing,
    pinnedToMenu = pinnedToMenu,
    isBuiltIn = isBuiltIn,
    description = description,
    homepageUrl = homepageUrl,
    installedAt = installedAt,
    updatedAt = updatedAt,
)
