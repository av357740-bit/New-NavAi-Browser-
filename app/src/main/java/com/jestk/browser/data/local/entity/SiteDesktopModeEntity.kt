package com.jestk.browser.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "site_desktop_mode")
data class SiteDesktopModeEntity(
    @PrimaryKey
    val domain: String,
    val desktopMode: Boolean,
)
