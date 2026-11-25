package com.uniflow.app.domain.usecase.curriculum

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.data.local.curriculum.CurriculumEntity
import com.uniflow.app.data.local.curriculum.CurriculumSubjectEntity
import com.uniflow.app.data.local.curriculum.CurriculumVersionEntity
import com.uniflow.app.data.local.curriculum.SubjectEntity
import com.uniflow.app.data.repository.LocalCurriculumRepository
import com.uniflow.app.data.repository.LocalRequirementRepository
import com.uniflow.app.data.repository.LocalStudentProfileRepository
import com.uniflow.app.data.repository.LocalStudentProgramRepository
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.RequirementKind.PASSED
import com.uniflow.app.domain.model.RequirementKind.TAKEN
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class RequirementUseCasesTest {

    private lateinit var database: AppDatabase
    private lateinit var requirements: LocalRequirementRepository
    private lateinit var addGroup: AddRequirementGroupUseCase
    private lateinit var updateGroup: UpdateRequirementGroupUseCase
    private lateinit var deleteGroup: DeleteRequirementGroupUseCase
    private lateinit var addEquivalence: AddSubjectEquivalenceUseCase
    private lateinit var removeEquivalence: RemoveSubjectEquivalenceUseCase
    private lateinit var versionId: String

    /** IDs de ubicación por nombre: "Programación I" → id. */
    private val ids = mutableMapOf<String, String>()
    private val now = Instant.parse("2026-11-24T12:00:00Z")
    private var nextId = 0

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .build()
        val io = Dispatchers.Unconfined
        val profiles = LocalStudentProfileRepository(database.studentProfileDao(), io)
        val programs = LocalStudentProgramRepository(database.studentProgramDao(), io)
        val curricula = LocalCurriculumRepository(database.curriculumDao(), io)
        requirements = LocalRequirementRepository(database.requirementDao(), io)
        val idGen = { "id-${++nextId}" }
        addGroup = AddRequirementGroupUseCase(curricula, requirements, idGen)
        updateGroup = UpdateRequirementGroupUseCase(curricula, requirements, idGen)
        deleteGroup = DeleteRequirementGroupUseCase(curricula, requirements)
        addEquivalence = AddSubjectEquivalenceUseCase(curricula, requirements, idGen)
        removeEquivalence = RemoveSubjectEquivalenceUseCase(curricula, requirements)

        profiles.createProfile(StudentProfile("perfil", "Ana", now, now))
        programs.createProgram(StudentProgram("prog", "perfil", "Sistemas", StudyMode.SATURDAY, null, ProgramStatus.ACTIVE, null, null, now, now))
        versionId = (CreateCustomCurriculumUseCase(profiles, programs, curricula, idGen, Clock.fixed(now, ZoneOffset.UTC))(
            "prog", "Pensum", version = VersionInput("2024"),
        ) as CurriculumResult.Success).value.second.id
        val addPeriod = AddCurriculumPeriodUseCase(curricula, idGen)
        val periods = (1..3).map { (addPeriod(versionId, "Semestre $it", PeriodType.SEMESTER) as CurriculumResult.Success).value.id }
        val addSubject = AddSubjectToCurriculumUseCase(curricula, idGen)
        listOf(
            "Introducción a la programación" to 0, "Matemática I" to 0, "Programación I" to 1,
            "Programación II" to 2, "Geometría analítica" to 2,
        ).forEach { (name, period) ->
            ids[name] = (addSubject(versionId, periods[period], SubjectInput(name)) as CurriculumResult.Success).value.placement.id
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun id(name: String) = ids.getValue(name)

    @Test
    fun guardaAAndBOrC() = runTest {
        // Programación II requiere (Programación I aprobada y Matemática I cursada) o Introducción aprobada.
        val g1 = addGroup(id("Programación II"), listOf(ConditionInput(id("Programación I"), PASSED), ConditionInput(id("Matemática I"), TAKEN)))
        val g2 = addGroup(id("Programación II"), listOf(ConditionInput(id("Introducción a la programación"), PASSED)))
        assertTrue(g1 is RequirementResult.Success && g2 is RequirementResult.Success)

        val groups = requirements.observeGroups(versionId).first()
        assertEquals(2, groups.size)
        assertEquals(listOf(1, 2), groups.map { it.displayOrder })
        assertEquals(setOf(PASSED, TAKEN), groups[0].conditions.map { it.kind }.toSet())
    }

    @Test
    fun cicloDePrerrequisitos_seRechazaConExplicacionYNoSeGuarda() = runTest {
        addGroup(id("Programación II"), listOf(ConditionInput(id("Programación I"), PASSED)))

        val result = addGroup(id("Programación I"), listOf(ConditionInput(id("Programación II"), TAKEN)))

        val cycle = (result as RequirementResult.Invalid).errors.single() as RequirementError.Cycle
        assertEquals(listOf("Programación I", "Programación II", "Programación I"), cycle.pathNames)
        assertEquals(1, requirements.observeGroups(versionId).first().size)
    }

    @Test
    fun requeridaEnElMismoPeriodo_seGuardaConAviso() = runTest {
        val result = addGroup(id("Geometría analítica"), listOf(ConditionInput(id("Programación II"), TAKEN)))
        assertEquals(
            listOf(RequirementWarning.RequiredNotBefore(id("Programación II"))),
            (result as RequirementResult.Success).warnings,
        )
    }

    @Test
    fun editarYEliminarUnGrupo() = runTest {
        val group = (addGroup(id("Programación II"), listOf(ConditionInput(id("Programación I"), PASSED))) as RequirementResult.Success).value

        val updated = updateGroup(group.id, listOf(ConditionInput(id("Introducción a la programación"), PASSED), ConditionInput(id("Matemática I"), TAKEN)))
        assertTrue(updated is RequirementResult.Success)
        assertEquals(2, requirements.getGroup(group.id)!!.conditions.size)

        // Editar validando ciclos: Programación I no puede requerir Programación II si esta la requiere.
        addGroup(id("Programación I"), listOf(ConditionInput(id("Matemática I"), PASSED)))
        val cyc = requirements.observeGroups(versionId).first().first { it.targetCurriculumSubjectId == id("Programación I") }
        updateGroup(group.id, listOf(ConditionInput(id("Programación I"), PASSED)))
        assertTrue((updateGroup(cyc.id, listOf(ConditionInput(id("Programación II"), PASSED))) as RequirementResult.Invalid).errors.single() is RequirementError.Cycle)

        assertEquals(RequirementResult.Success(Unit), deleteGroup(group.id))
        assertEquals(RequirementResult.NotFound, deleteGroup(group.id))
    }

    @Test
    fun grupoVacio_seRechaza() = runTest {
        assertEquals(RequirementResult.Invalid(listOf(RequirementError.EmptyGroup)), addGroup(id("Programación II"), emptyList()))
    }

    @Test
    fun pensumDelCatalogo_noSeModifica() = runTest {
        val dao = database.curriculumDao()
        dao.insertCurriculumWithVersion(
            CurriculumEntity("cat", "catalog", null, null, "Oficial", null, "verified", null, 1L, 1L),
            CurriculumVersionEntity("cat-v", "cat", "2020", null, null, "active", null, 1L, 1L),
        )
        dao.addSubject(SubjectEntity("cs-a", "catalog", null, null, "A", null, null), CurriculumSubjectEntity("ca", "cat-v", "cs-a", null, 0, null, null, null))
        dao.addSubject(SubjectEntity("cs-b", "catalog", null, null, "B", null, null), CurriculumSubjectEntity("cb", "cat-v", "cs-b", null, 0, null, null, null))

        assertEquals(RequirementResult.NotEditable, addGroup("cb", listOf(ConditionInput("ca", PASSED))))
        assertEquals(RequirementResult.NotEditable, addEquivalence("cb", "ca"))
    }

    @Test
    fun equivalencias_anadirRechazarDuplicadoYQuitar() = runTest {
        val target = id("Programación I")
        val equivalent = id("Introducción a la programación")

        val created = addEquivalence(target, equivalent, "  Plan 2020 ") as RequirementResult.Success
        assertEquals("Plan 2020", created.value.notes)
        assertTrue(addEquivalence(target, equivalent) is RequirementResult.Invalid)
        assertEquals(RequirementResult.Invalid(listOf(RequirementError.SelfReference)), addEquivalence(target, target))

        assertEquals(RequirementResult.Success(Unit), removeEquivalence(created.value.id))
        assertTrue(requirements.observeEquivalences(target).first().isEmpty())
    }
}
