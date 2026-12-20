package com.jestk.browser.data.repository

import com.jestk.browser.data.local.dao.SiteZoomDao
import com.jestk.browser.data.local.entity.SiteZoomEntity
import com.jestk.browser.domain.model.SiteZoom
import com.jestk.browser.domain.model.SiteZoomPolicy
import com.jestk.browser.domain.repository.SiteZoomRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SiteZoomRepositoryImpl(
    private val dao: SiteZoomDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) : SiteZoomRepository {

    override fun observeAll(): Flow<List<SiteZoom>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getAll(): List<SiteZoom> = withContext(ioDispatcher) {
        dao.getAll().map { it.toDomain() }
    }

    override suspend fun getByHost(host: String): SiteZoom? = withContext(ioDispatcher) {
        val normalized = SiteZoomPolicy.normalizeHost(host) ?: return@withContext null
        dao.getByHost(normalized)?.toDomain()
    }

    override suspend fun setZoom(host: String, zoomPercent: Int, scope: String) = withContext(ioDispatcher) {
        val normalized = SiteZoomPolicy.normalizeHost(host) ?: return@withContext
        val clamped = SiteZoomPolicy.clamp(zoomPercent)
        dao.upsert(
            SiteZoomEntity(
                host = normalized,
                zoomPercent = clamped,
                scope = scope,
                updatedAt = clock(),
            ),
        )
    }

    override suspend fun removeZoom(host: String) = withContext(ioDispatcher) {
        val normalized = SiteZoomPolicy.normalizeHost(host) ?: return@withContext
        dao.deleteByHost(normalized)
    }

    override suspend fun clearAll() = withContext(ioDispatcher) {
        dao.deleteAll()
    }

    private fun SiteZoomEntity.toDomain() = SiteZoom(
        host = host,
        zoomPercent = SiteZoomPolicy.clamp(zoomPercent),
        scope = scope,
        updatedAt = updatedAt,
    )
}
