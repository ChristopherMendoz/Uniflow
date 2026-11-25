package com.uniflow.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.domain.model.AcademicProgram
import com.uniflow.app.domain.model.CatalogEntryStatus
import com.uniflow.app.domain.model.CatalogSourceStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalCatalogRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: LocalCatalogRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .build()
        repository = LocalCatalogRepository(database.catalogDao(), Dispatchers.Unconfined)
        database.openHelper.writableDatabase.apply {
            execSQL("INSERT INTO country (id, iso_code, name) VALUES ('ni', 'NI', 'Nicaragua')")
            execSQL(
                "INSERT INTO university (id, country_id, name, short_name, website, source_status, status) " +
                    "VALUES ('uni', 'ni', 'Universidad Nacional de Ingeniería', 'UNI', NULL, 'verified', 'active')",
            )
            execSQL(
                "INSERT INTO academic_program (id, university_id, faculty_id, name, degree_title, description, " +
                    "source_status, status) VALUES ('sist', 'uni', NULL, 'Ingeniería de Sistemas', NULL, NULL, 'unverified', 'active')",
            )
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun exponeElCatalogoComoModelosDeDominio() = runTest {
        assertEquals(listOf("NI"), repository.observeCountries().first().map { it.isoCode })
        assertEquals(listOf("UNI"), repository.observeUniversities("ni").first().map { it.shortName })

        val expected = AcademicProgram(
            id = "sist", universityId = "uni", facultyId = null, name = "Ingeniería de Sistemas", degreeTitle = null,
            description = null, sourceStatus = CatalogSourceStatus.UNVERIFIED, status = CatalogEntryStatus.ACTIVE,
        )
        assertEquals(listOf(expected), repository.observeAcademicPrograms("uni").first())
        assertEquals(expected, repository.getAcademicProgram("sist"))
    }
}
