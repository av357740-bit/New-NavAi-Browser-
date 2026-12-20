package com.jestk.browser.domain.repository

import com.jestk.browser.domain.model.SiteZoom
import com.jestk.browser.domain.model.SiteZoomPolicy
import kotlinx.coroutines.flow.Flow

interface SiteZoomRepository {
    fun observeAll(): Flow<List<SiteZoom>>
    suspend fun getAll(): List<SiteZoom>
    suspend fun getByHost(host: String): SiteZoom?
    suspend fun setZoom(host: String, zoomPercent: Int, scope: String = SiteZoomPolicy.SCOPE_SITE)
    suspend fun removeZoom(host: String)
    suspend fun clearAll()
}
