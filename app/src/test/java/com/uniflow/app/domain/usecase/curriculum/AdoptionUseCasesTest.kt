package com.uniflow.app.domain.usecase.curriculum

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.data.local.RoomTransactionRunner
import com.uniflow.app.data.local.curriculum.CurriculumEntity
import com.uniflow.app.data.local.curriculum.CurriculumVersionEntity
import com.uniflow.app.data.repository.LocalCurriculumRepository
import com.uniflow.app.data.repository.LocalStudentCurriculumRepository
import com.uniflow.app.data.repository.LocalStudentProfileRepository
import com.uniflow.app.data.repository.LocalStudentProgramRepository
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentCurriculum
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.domain.repository.StudentCurriculumRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class AdoptionUseCasesTest {

    private lateinit var database: AppDatabase
    private lateinit var profiles: LocalStudentProfileRepository
    private lateinit var programs: LocalStudentProgramRepository
    private lateinit var curricula: LocalCurriculumRepository
    private lateinit var associations: LocalStudentCurriculumRepository
    private lateinit var adopt: AdoptCurriculumVersionUseCase

    private var nextId = 0
    private val ids = { "id-${++nextId}" }
    private var now = Instant.parse("2026-11-24T12:00:00Z")
    private val clock: Clock get() = Clock.fixed(now, ZoneOffset.UTC)

    private fun build(io: CoroutineDispatcher) {
        profiles = LocalStudentProfileRepository(database.studentProfileDao(), io)
        programs = LocalStudentProgramRepository(database.studentProgramDao(), io)
        curricula = LocalCurriculumRepository(database.curriculumDao(), io)
        associations = LocalStudentCurriculumRepository(database.studentCurriculumDao(), io)
        adopt = AdoptCurriculumVersionUseCase(profiles, programs, curricula, associations, ids, clock)
    }

    private fun createAndAdopt(adoptUseCase: AdoptCurriculumVersionUseCase = adopt) = CreateAndAdoptEmptyCustomCurriculumUseCase(
        CreateCustomCurriculumUseCase(profiles, programs, curricula, ids, clock),
        adoptUseCase,
        RoomTransactionRunner(database),
    )

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .build()
        build(Dispatchers.Unconfined)
        profiles.createProfile(StudentProfile("perfil", "Ana", now, now))
        listOf("prog", "prog2").forEach {
            programs.createProgram(StudentProgram(it, "perfil", it, StudyMode.SATURDAY, null, ProgramStatus.ACTIVE, null, null, now, now))
        }
        val dao = database.curriculumDao()
        dao.insertCurriculumWithVersion(
            CurriculumEntity("cat", "catalog", null, null, "Oficial", null, "verified", null, 1L, 1L),
            CurriculumVersionEntity("cat-2020", "cat", "2020", null, null, "active", null, 1L, 1L),
        )
        dao.insertVersion(CurriculumVersionEntity("cat-2024", "cat", "2024", null, null, "active", null, 1L, 1L))
        dao.insertVersion(CurriculumVersionEntity("cat-old", "cat", "2010", null, null, "withdrawn", null, 1L, 1L))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun adoptarUnPensumDelCatalogo() = runTest {
        val result = adopt("prog", "cat-2020") as AdoptionResult.Success
        assertEquals("cat-2020", associations.getActive("prog")?.curriculumVersionId)
        assertEquals(now, result.association.adoptedAt)
    }

    @Test
    fun cambiarDePensum_conservaElAnteriorComoHistorialSinReescribirlo() = runTest {
        adopt("prog", "cat-2020")
        val first = associations.getActive("prog")!!
        now = now.plusSeconds(3600)
        build(Dispatchers.Unconfined) // El reloj fijo se captura al construir el caso de uso.
        adopt("prog", "cat-2024")

        val history = associations.observeHistory("prog").first()
        assertEquals(listOf("cat-2024", "cat-2020"), history.map { it.curriculumVersionId })
        val previous = history.last()
        assertEquals(first.copy(endedAt = now, isActive = false), previous)
    }

    @Test
    fun adoptarLaVersionYaActiva_noCambiaNada() = runTest {
        val first = (adopt("prog", "cat-2020") as AdoptionResult.Success).association
        assertEquals(AdoptionResult.Success(first), adopt("prog", "cat-2020"))
        assertEquals(1, associations.observeHistory("prog").first().size)
    }

    @Test
    fun cadaProgramaMantieneSuPropioPensum() = runTest {
        adopt("prog", "cat-2020")
        adopt("prog2", "cat-2024")
        val own = createAndAdopt()("prog2", "Mi pensum", "Personal") as CurriculumResult.Success

        assertEquals("cat-2020", associations.getActive("prog")?.curriculumVersionId)
        assertEquals(own.value.curriculumVersionId, associations.getActive("prog2")?.curriculumVersionId)
        // El pensum personal de prog2 no se puede adoptar en prog.
        assertEquals(AdoptionResult.BelongsToOtherProgram, adopt("prog", own.value.curriculumVersionId))
        assertEquals("cat-2020", associations.getActive("prog")?.curriculumVersionId)
    }

    @Test
    fun versionRetiradaOInexistente_noSeAdopta() = runTest {
        assertEquals(AdoptionResult.VersionWithdrawn, adopt("prog", "cat-old"))
        assertEquals(AdoptionResult.NotFound, adopt("prog", "no-existe"))
        assertEquals(AdoptionResult.NotFound, adopt("no-existe", "cat-2020"))
        assertNull(associations.getActive("prog"))
    }

    @Test
    fun crearYAdoptarUnPensumPersonalVacio() = runTest {
        val result = createAndAdopt()("prog", "Pensum de Sistemas", "Personal") as CurriculumResult.Success

        val version = curricula.getVersion(result.value.curriculumVersionId)!!
        val curriculum = curricula.getCurriculum(version.curriculumId)!!
        assertEquals("prog", curriculum.ownerProgramId)
        assertEquals("Personal", version.versionLabel)
        assertTrue(curricula.observePeriods(version.id).first().isEmpty())
        assertTrue(result.value.isActive)
    }

    @Test
    fun crearYAdoptar_conDatosInvalidos_noGuardaNada() = runTest {
        assertTrue(createAndAdopt()("prog", " ", "Personal") is CurriculumResult.Invalid)
        assertTrue(curricula.observeCustomCurricula("prog").first().isEmpty())
        assertNull(associations.getActive("prog"))
    }

    @Test
    fun siLaAdopcionFalla_seRevierteTambienElPensumCreado() = runTest {
        val failing = object : StudentCurriculumRepository by associations {
            override suspend fun adopt(newAssociation: StudentCurriculum) = throw IllegalStateException("fallo simulado")
        }
        val adoptThatFails = AdoptCurriculumVersionUseCase(profiles, programs, curricula, failing, ids, clock)

        assertThrows(IllegalStateException::class.java) { runBlocking { createAndAdopt(adoptThatFails)("prog", "Pensum", "Personal") } }
        assertTrue("El pensum no queda a medias", curricula.observeCustomCurricula("prog").first().isEmpty())
    }

    @Test
    fun conElDispatcherDeEntradaSalidaReal_laTransaccionNoSeBloquea() = runBlocking {
        build(Dispatchers.IO)
        val result = withTimeout(10_000) { createAndAdopt()("prog", "Pensum", "Personal") }
        assertNotNull((result as CurriculumResult.Success).value)
        assertEquals(result.value.id, associations.getActive("prog")?.id)
    }
}
