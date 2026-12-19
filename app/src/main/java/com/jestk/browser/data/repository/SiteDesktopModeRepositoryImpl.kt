package com.jestk.browser.data.repository

import com.jestk.browser.data.local.dao.SiteDesktopModeDao
import com.jestk.browser.data.local.entity.SiteDesktopModeEntity
import com.jestk.browser.domain.repository.SiteDesktopModeRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class SiteDesktopModeRepositoryImpl(
    private val dao: SiteDesktopModeDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SiteDesktopModeRepository {

    override fun observe(): Flow<List<SiteDesktopModeEntity>> = dao.observeAll()

    override suspend fun setDesktopMode(domain: String, desktopMode: Boolean) = withContext(ioDispatcher) {
        dao.insert(SiteDesktopModeEntity(domain.lowercase(), desktopMode))
    }

    override suspend fun removeDesktopMode(domain: String) = withContext(ioDispatcher) {
        dao.delete(domain.lowercase())
    }

    override suspend fun isDesktopMode(domain: String): Boolean? = withContext(ioDispatcher) {
        dao.getDesktopMode(domain.lowercase())
    }
}
