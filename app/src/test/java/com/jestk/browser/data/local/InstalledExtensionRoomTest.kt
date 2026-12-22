package com.jestk.browser.data.local

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.jestk.browser.data.local.entity.InstalledExtensionEntity
import com.jestk.browser.data.repository.ExtensionRepositoryImpl
import com.jestk.browser.domain.model.BrowserExtension
import com.jestk.browser.engine.core.ExtensionSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InstalledExtensionRoomTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun repository_roundTripsUpdatesFlagsAndHandlesUnknownSource() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = AppDatabase.createInMemory(context)
        try {
            val dao = db.installedExtensionDao()
            val repo = ExtensionRepositoryImpl(dao)

            val ublock = BrowserExtension(
                id = "uBlock0@raymondhill.net",
                name = "uBlock Origin",
                version = "1.62.0",
                source = ExtensionSource.AMO,
                installUri = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi",
                enabled = true,
                allowPrivateBrowsing = true,
                pinnedToMenu = true,
                description = "Efficient blocker",
                homepageUrl = "https://ublockorigin.com",
                installedAt = 100L,
                updatedAt = 100L,
            )
            val bridge = BrowserExtension(
                id = "navai-bridge@navai.browser",
                name = "NavAI Bridge",
                version = "1.0.0",
                source = ExtensionSource.BUILTIN,
                installUri = "resource://android/assets/extensions/navai-bridge/",
                isBuiltIn = true,
                installedAt = 50L,
                updatedAt = 50L,
            )
            repo.upsert(ublock)
            repo.upsert(bridge)

            // Built-in extensions sort first, then alphabetically by name.
            val ordered = repo.observeAll().first()
            assertThat(ordered.map { it.id }).containsExactly(
                "navai-bridge@navai.browser",
                "uBlock0@raymondhill.net",
            ).inOrder()

            assertThat(ublock.toSummary().source).isEqualTo(ExtensionSource.AMO)

            repo.setEnabled(ublock.id, enabled = false, updatedAt = 200L)
            repo.setAllowedInPrivateBrowsing(ublock.id, allowed = false, updatedAt = 210L)
            repo.setPinnedToMenu(ublock.id, pinned = false, updatedAt = 220L)
            val updated = repo.getById(ublock.id)!!
            assertThat(updated.enabled).isFalse()
            assertThat(updated.allowPrivateBrowsing).isFalse()
            assertThat(updated.pinnedToMenu).isFalse()
            assertThat(updated.updatedAt).isEqualTo(220L)

            // Unknown persisted source falls back safely to ExtensionSource.URL.
            dao.upsert(
                InstalledExtensionEntity(
                    id = "legacy@example",
                    name = "Legacy",
                    version = "0.1",
                    source = "FUTURE_STORE",
                    installUri = "https://example.com/legacy.xpi",
                    enabled = true,
                    allowPrivateBrowsing = false,
                    pinnedToMenu = false,
                    isBuiltIn = false,
                    description = "",
                    homepageUrl = null,
                    installedAt = 1L,
                    updatedAt = 1L,
                ),
            )
            assertThat(repo.getById("legacy@example")?.source).isEqualTo(ExtensionSource.URL)

            repo.deleteById("legacy@example")
            assertThat(repo.getById("legacy@example")).isNull()
            repo.deleteAll()
            assertThat(repo.getAll()).isEmpty()
        } finally {
            db.close()
        }
    }

    @Test
    fun migration22To23_createsInstalledExtensionsTableAndValidatesSchema() {
        val dbName = "test_installed_extensions_22_23.db"
        helper.createDatabase(dbName, 22).close()

        val migrated = helper.runMigrationsAndValidate(dbName, 23, true, AppDatabase.MIGRATION_22_23)
        try {
            assertThat(migrated.version).isEqualTo(23)
            migrated.execSQL(
                """
                INSERT INTO installed_extensions
                (id, name, version, source, installUri, enabled, allowPrivateBrowsing, pinnedToMenu, isBuiltIn, description, homepageUrl, installedAt, updatedAt)
                VALUES ('dark@example', 'Dark Reader', '4.9', 'AMO', 'https://addons.mozilla.org/x.xpi', 1, 0, 1, 0, 'Dark mode', NULL, 1000, 1000)
                """.trimIndent(),
            )
            migrated.query("SELECT id, name, source, pinnedToMenu FROM installed_extensions").use { c ->
                assertThat(c.moveToFirst()).isTrue()
                assertThat(c.getString(0)).isEqualTo("dark@example")
                assertThat(c.getString(1)).isEqualTo("Dark Reader")
                assertThat(c.getString(2)).isEqualTo("AMO")
                assertThat(c.getInt(3)).isEqualTo(1)
            }
        } finally {
            migrated.close()
        }
    }
}
