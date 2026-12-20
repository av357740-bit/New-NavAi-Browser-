package com.jestk.browser.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.jestk.browser.domain.model.SiteZoomPolicy

@Entity(tableName = "site_zoom")
data class SiteZoomEntity(
    @PrimaryKey
    val host: String,
    val zoomPercent: Int,
    val scope: String = SiteZoomPolicy.SCOPE_SITE,
    val updatedAt: Long = 0L,
)
