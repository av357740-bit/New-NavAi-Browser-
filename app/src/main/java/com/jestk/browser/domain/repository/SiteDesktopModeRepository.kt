package com.jestk.browser.domain.repository

import com.jestk.browser.data.local.entity.SiteDesktopModeEntity
import kotlinx.coroutines.flow.Flow

interface SiteDesktopModeRepository {
    fun observe(): Flow<List<SiteDesktopModeEntity>>
    suspend fun setDesktopMode(domain: String, desktopMode: Boolean)
    suspend fun removeDesktopMode(domain: String)
    suspend fun isDesktopMode(domain: String): Boolean?
}
