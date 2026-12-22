package com.jestk.browser.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Room table backing persisted metadata of installed WebExtensions (schema v23+). */
@Entity(tableName = "installed_extensions")
data class InstalledExtensionEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val version: String,
    val source: String,
    val installUri: String,
    val enabled: Boolean,
    val allowPrivateBrowsing: Boolean,
    val pinnedToMenu: Boolean,
    val isBuiltIn: Boolean,
    val description: String,
    val homepageUrl: String?,
    val installedAt: Long,
    val updatedAt: Long,
)
