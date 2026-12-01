package com.uniflow.app.data.catalog

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.data.local.RoomTransactionRunner
import com.uniflow.app.data.local.curriculum.CurriculumEntity
import com.uniflow.app.data.local.curriculum.CurriculumVersionEntity
import com.uniflow.app.data.local.profile.StudentProfileEntity
import com.uniflow.app.data.local.program.StudentProgramEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class CatalogInstallerTest {

    private lateinit var database: AppDatabase
    private val clock = Clock.fixed(Instant.parse("2026-11-24T12:00:00Z"), ZoneOffset.UTC)

    private fun installer(source: CatalogAssetSource = CatalogFixtures.source()) =
        CatalogInstaller(source, database.catalogImportDao(), RoomTransactionRunner(database), clock)

    private fun count(table: String) = database.openHelper.writableDatabase.query("SELECT COUNT(*) FROM $table").use {
        it.moveToFirst()
        it.getInt(0)
    }

    private val tables = listOf(
        "country", "university", "faculty", "academic_program", "curriculum", "curriculum_version",
        "curriculum_period", "subject", "curriculum_subject", "requirement_group", "requirement_condition", "catalog_revision",
    )

    private fun counts() = tables.associateWith { count(it) }

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun instalaElCatalogoCompletoConSusRequisitosAndOr() = runTest {
        assertEquals(CatalogInstallResult.Installed("2026.11.0"), installer().installBundled())

        assertEquals(
            mapOf(
                "country" to 1, "university" to 1, "faculty" to 1, "academic_program" to 1, "curriculum" to 1,
                "curriculum_version" to 1, "curriculum_period" to 3, "subject" to 4, "curriculum_subject" to 4,
                "requirement_group" to 3, "requirement_condition" to 4, "catalog_revision" to 1,
            ),
            counts(),
        )
        val curriculum = database.curriculumDao().getCurriculum("xx-up-sis-plan")!!
        assertEquals("catalog", curriculum.origin)
        assertEquals(null, curriculum.ownerProgramId)
        val groups = database.requirementDao().observeGroups("xx-up-sis-2015").first()
            .filter { it.group.targetCurriculumSubjectId == CatalogInstaller.placementId("xx-up-sis-2015", "prog2") }
        assertEquals(2, groups.size)
        assertEquals(setOf("passed", "taken"), groups.first { it.group.displayOrder == 1 }.conditions.map { it.kind }.toSet())
        val revision = database.catalogImportDao().revisions().single()
        assertEquals(64, revision.contentSha256.length)
        assertEquals(clock.millis(), revision.installedAt)
    }

    @Test
    fun repetirLaInicializacion_noDuplicaRegistros() = runTest {
        installer().installBundled()
        val before = counts()

        assertEquals(CatalogInstallResult.AlreadyInstalled("2026.11.0"), installer().installBundled())
        // Una versión nueva con los mismos datos tampoco duplica: las filas existentes se conservan.
        val newVersion = CatalogFixtures.MANIFEST.replace("2026.11.0", "2026.12.0")
        assertEquals(CatalogInstallResult.Installed("2026.12.0"), installer(CatalogFixtures.source(CatalogInstaller.MANIFEST to newVersion)).installBundled())
        assertEquals(before + ("catalog_revision" to 2), counts())
    }

    @Test
    fun archivoInvalido_seRechazaSinDejarDatosParciales() = runTest {
        // El primer archivo es válido, el segundo tiene un ciclo: no debe escribirse nada.
        val cyclic = CatalogFixtures.UNIVERSITY.replace(
            "\"requirements\": [",
            "\"requirements\": [ { \"subjectId\": \"intro\", \"options\": [ [ { \"subjectId\": \"prog2\", \"kind\": \"taken\" } ] ] },",
        )
        val result = installer(CatalogFixtures.source("test-university.json" to cyclic)).installBundled()

        assertTrue((result as CatalogInstallResult.Invalid).issues.any { it.message.startsWith("Ciclo de requisitos") })
        assertTrue(counts().values.all { it == 0 })
    }

    @Test
    fun jsonMalFormadoClaveDesconocidaOArchivoAusente_seRechazan() = runTest {
        val broken = installer(CatalogFixtures.source("countries.json" to "{ no es json")).installBundled()
        assertTrue(broken is CatalogInstallResult.Invalid)
        val unknownKey = installer(CatalogFixtures.source("countries.json" to CatalogFixtures.COUNTRIES.replace("\"name\"", "\"nombre\""))).installBundled()
        assertTrue(unknownKey is CatalogInstallResult.Invalid)
        val missing = installer(CatalogAssetSource { path -> if (path == CatalogInstaller.MANIFEST) CatalogFixtures.MANIFEST else throw java.io.IOException() }).installBundled()
        assertEquals(CatalogInstallResult.Invalid(listOf(CatalogIssue("countries.json", "No se pudo leer el archivo"))), missing)
        assertTrue(counts().values.all { it == 0 })
    }

    @Test
    fun noSobrescribePersonalizacionesDelUsuario() = runTest {
        // Un pensum personal que (por casualidad) usa el mismo ID que uno del catálogo se conserva intacto.
        database.studentProfileDao().insert(StudentProfileEntity("perfil", "Ana", 1L, 1L))
        database.studentProgramDao().insert(StudentProgramEntity("prog", "perfil", "Mi carrera", "day", null, "active", null, null, 1L, 1L))
        val personal = CurriculumEntity("xx-up-sis-plan", "custom", "prog", null, "Mi pensum", null, null, null, 1L, 1L)
        database.curriculumDao().insertCurriculumWithVersion(personal, CurriculumVersionEntity("mi-version", "xx-up-sis-plan", "Personal", null, null, "active", null, 1L, 1L))

        installer().installBundled()

        assertEquals(personal, database.curriculumDao().getCurriculum("xx-up-sis-plan"))
    }

    private val bundled = CatalogAssetSource { path -> File("src/catalog-default/catalog", path).readText() }

    @Test
    fun elManifiestoIncluidoEnLaApp_esValidoYSeInstala() = runTest {
        val result = installer(bundled).installBundled()
        assertTrue("Catálogo incluido inválido: $result", result is CatalogInstallResult.Installed)
        assertEquals(1, count("catalog_revision"))
    }
}
