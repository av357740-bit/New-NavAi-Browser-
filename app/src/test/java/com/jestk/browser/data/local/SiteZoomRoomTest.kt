package com.jestk.browser.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.jestk.browser.data.local.entity.SiteZoomEntity
import com.jestk.browser.domain.model.SiteZoomPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class SiteZoomRoomTest {

    private lateinit var context: Context
    private lateinit var dbFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("test_site_zoom_21_22.db")
        dbFile.delete()
    }

    @After
    fun tearDown() {
        dbFile.delete()
    }

    @Test
    fun siteZoomDao_upsertReadAndDeleteRoundTrip() = runTest {
        val db = AppDatabase.createInMemory(context)
        try {
            val dao = db.siteZoomDao()
            dao.upsert(SiteZoomEntity(host = "example.com", zoomPercent = 125, scope = SiteZoomPolicy.SCOPE_SITE, updatedAt = 100L))
            dao.upsert(SiteZoomEntity(host = "wiki.org", zoomPercent = 150, scope = SiteZoomPolicy.SCOPE_SITE, updatedAt = 200L))
            dao.upsert(SiteZoomEntity(host = "example.com", zoomPercent = 110, scope = SiteZoomPolicy.SCOPE_SITE, updatedAt = 300L))

            val all = dao.observeAll().first()
            assertThat(all.map { it.host to it.zoomPercent }).containsExactly(
                "example.com" to 110,
                "wiki.org" to 150,
            ).inOrder()
            assertThat(dao.getByHost("example.com")?.zoomPercent).isEqualTo(110)

            dao.deleteByHost("wiki.org")
            assertThat(dao.getAll().map { it.host }).containsExactly("example.com")

            dao.deleteAll()
            assertThat(dao.getAll()).isEmpty()
        } finally {
            db.close()
        }
    }

    @Test
    fun migration21To22_createsSiteZoomTable() {
        val schema = JSONObject(File("schemas/com.jestk.browser.data.local.AppDatabase/21.json").readText())
            .getJSONObject("database")
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.name)
            .callback(object : SupportSQLiteOpenHelper.Callback(21) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    val entities = schema.getJSONArray("entities")
                    for (i in 0 until entities.length()) {
                        val entity = entities.getJSONObject(i)
                        val table = entity.getString("tableName")
                        db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                        val indices = entity.getJSONArray("indices")
                        for (j in 0 until indices.length()) {
                            db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                        }
                    }
                    val setupQueries = schema.getJSONArray("setupQueries")
                    for (i in 0 until setupQueries.length()) db.execSQL(setupQueries.getString(i))
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()
        FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase.close()

        val room = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.name)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val sqlDb = room.openHelper.writableDatabase
            assertThat(sqlDb.version).isEqualTo(AppDatabase.VERSION)
            sqlDb.execSQL("INSERT INTO site_zoom (host, zoomPercent, scope, updatedAt) VALUES ('example.com', 125, 'site', 1234)")
            sqlDb.query("SELECT host, zoomPercent, scope, updatedAt FROM site_zoom WHERE host = 'example.com'").use {
                assertThat(it.moveToFirst()).isTrue()
                assertThat(it.getString(0)).isEqualTo("example.com")
                assertThat(it.getInt(1)).isEqualTo(125)
                assertThat(it.getString(2)).isEqualTo("site")
                assertThat(it.getLong(3)).isEqualTo(1234L)
            }
        } finally {
            room.close()
        }
    }
}
