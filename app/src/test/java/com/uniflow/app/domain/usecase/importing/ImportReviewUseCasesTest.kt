package com.uniflow.app.domain.usecase.importing

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.ExtractedCurriculum
import com.uniflow.app.domain.model.ExtractedField
import com.uniflow.app.domain.model.ExtractedPeriod
import com.uniflow.app.domain.model.ExtractedRequirement
import com.uniflow.app.domain.model.ExtractedSubject
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.FieldConfidence
import com.uniflow.app.domain.model.ImportReviewStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.data.local.RoomTransactionRunner
import com.uniflow.app.domain.repository.ImportRepository
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** Revisión y confirmación del pensum importado (#50), con datos de prueba y Room real. */
@RunWith(AndroidJUnit4::class)
class ImportReviewUseCasesTest {

    private lateinit var env: CurriculumTestEnvironment

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.selectProgram("prog")
    }

    @After
    fun tearDown() = env.close()

    private val document = DocumentInput("malla.pdf", "application/pdf", 1_000, "content://doc/1")

    private fun subject(key: String, name: String, vararg requires: Pair<String, RequirementKind>, code: String? = null) = ExtractedSubject(
        key = key,
        code = ExtractedField(code, needsReview = false),
        name = ExtractedField(name, FieldConfidence.MEDIUM, needsReview = false),
        requirements = requires.map { (required, kind) -> ExtractedRequirement(kind, 1, ExtractedField(required, needsReview = false), required) },
    )

    /** Dos semestres: Cálculo I y Física I → Cálculo II (aprobada) y Física II (cursada). */
    private fun draft() = ExtractionResult(
        documentName = "malla.pdf",
        detectedLanguage = "es",
        pageCount = 1,
        curriculum = ExtractedCurriculum(
            name = ExtractedField("Plan de prueba"),
            periods = listOf(
                ExtractedPeriod("p1", ExtractedField("Semestre I"), ExtractedField(1), listOf(subject("s1", "Cálculo I"), subject("s2", "Física I")), PeriodType.SEMESTER),
                ExtractedPeriod(
                    "p2", ExtractedField("Semestre II"), ExtractedField(2),
                    listOf(subject("s3", "Cálculo II", "s1" to RequirementKind.PASSED), subject("s4", "Física II", "s2" to RequirementKind.TAKEN)),
                    PeriodType.SEMESTER,
                ),
            ),
        ),
    )

    private suspend fun review(result: ExtractionResult = draft()) =
        (env.startImportReview("prog", document, result) as ImportResult.Success).value

    private suspend fun plan() = (env.observePlan().first() as CurriculumPlanState.Ready).plan

    @Test
    fun confirmar_creaElPensumConPeriodosAsignaturasYRequisitos() = runTest {
        val reviewId = review()

        val result = env.confirmImport("prog", reviewId, draft(), "Importado")

        assertTrue(result is ConfirmImportResult.Success)
        val plan = plan()
        assertEquals("Plan de prueba", plan.curriculum.name)
        assertEquals(listOf("Semestre I", "Semestre II"), plan.sections.mapNotNull { it.period?.name })
        assertEquals(listOf("Cálculo II", "Física II"), plan.sections[1].subjects.map { it.subject.name })
        val byName = plan.sections.flatMap { it.subjects }.associateBy { it.subject.name }
        val calculo2 = plan.requirementsBySubject.getValue(byName.getValue("Cálculo II").placement.id).single().conditions.single()
        assertEquals(byName.getValue("Cálculo I").placement.id, calculo2.requiredCurriculumSubjectId)
        assertEquals(RequirementKind.PASSED, calculo2.kind)
        val fisica2 = plan.requirementsBySubject.getValue(byName.getValue("Física II").placement.id).single().conditions.single()
        assertEquals(RequirementKind.TAKEN, fisica2.kind)
        val closed = (env.getImportReview("prog", reviewId) as ImportResult.Success).value
        assertEquals(ImportReviewStatus.CONFIRMED, closed.status)
        assertEquals("No se confirma dos veces", ConfirmImportResult.NotFound, env.confirmImport("prog", reviewId, draft(), "Importado"))
    }

    @Test
    fun omitidasYCorregidas_seRespetan() = runTest {
        val reviewId = review()
        var edited = ImportDraftEditor.setSkipped(draft(), "s4", skipped = true)
        edited = ImportDraftEditor.editSubject(edited, "s1", "Cálculo Diferencial", "MAT-101")
        edited = ImportDraftEditor.renameCurriculum(edited, "Mi plan")

        assertTrue(env.confirmImport("prog", reviewId, edited, "Importado") is ConfirmImportResult.Success)
        val plan = plan()
        assertEquals("Mi plan", plan.curriculum.name)
        val names = plan.sections.flatMap { it.subjects }.map { it.subject.name }
        assertFalse("Omitida", "Física II" in names)
        assertEquals("MAT-101", plan.sections.flatMap { it.subjects }.single { it.subject.name == "Cálculo Diferencial" }.subject.code)
    }

    @Test
    fun problemas_impidenConfirmarSinTocarNada() = runTest {
        val reviewId = review()
        val unresolved = draft().let { d ->
            val periods = d.curriculum.periods.map { p ->
                p.copy(subjects = p.subjects.map { s -> if (s.key == "s3") s.copy(requirements = listOf(ExtractedRequirement(RequirementKind.PASSED, 1, ExtractedField("XYZ-999")))) else s })
            }
            d.copy(curriculum = d.curriculum.copy(periods = periods))
        }

        val result = env.confirmImport("prog", reviewId, unresolved, "Importado")

        assertEquals(ConfirmImportResult.Blocked(listOf(DraftProblem.UnresolvedRequirement("s3"))), result)
        assertTrue("Sigue sin pensum", env.observePlan().first() is CurriculumPlanState.NoCurriculum)
        assertEquals(ImportReviewStatus.IN_REVIEW, (env.getImportReview("prog", reviewId) as ImportResult.Success).value.status)
    }

    @Test
    fun falloAlFinal_revierteTodo() = runTest {
        val reviewId = review()
        // Falla el último paso (cerrar la revisión), cuando ya se crearon el pensum y sus datos.
        val failingImports = object : ImportRepository by env.imports {
            override suspend fun closeReview(reviewId: String, status: ImportReviewStatus, at: Instant): Boolean = false
        }
        val confirm = ConfirmImportUseCase(
            env.getImportReview, failingImports, env.createCurriculum, env.addPeriod, env.addSubject, env.addRequirement, env.adopt,
            RoomTransactionRunner(env.database), env.clock,
        )

        assertEquals(ConfirmImportResult.NotFound, confirm("prog", reviewId, draft(), "Importado"))

        assertTrue("No quedó un pensum a medias", env.observePlan().first() is CurriculumPlanState.NoCurriculum)
        assertTrue(env.curricula.observeCustomCurricula("prog").first().isEmpty())
        assertEquals(ImportReviewStatus.IN_REVIEW, (env.getImportReview("prog", reviewId) as ImportResult.Success).value.status)
    }

    @Test
    fun revisionDescartada_noSeConfirma() = runTest {
        val reviewId = review()
        assertEquals(ImportResult.Success(Unit), env.discardImportReview("prog", reviewId))
        assertEquals(ConfirmImportResult.NotFound, env.confirmImport("prog", reviewId, draft(), "Importado"))
        assertTrue(env.curricula.observeCustomCurricula("prog").first().isEmpty())
    }

    @Test
    fun descartar_borraElBorradorYNoCambiaElPensum() = runTest {
        val versionId = env.adoptEmptyCurriculum()
        val reviewId = review()

        assertEquals(ImportResult.Success(Unit), env.discardImportReview("prog", reviewId))

        assertEquals(ImportResult.NotFound, env.getImportReview("prog", reviewId))
        assertEquals(versionId, plan().version.id)
    }

    @Test
    fun conPensumActivo_elImportadoPasaASerElActivoYElAnteriorQuedaEnElHistorial() = runTest {
        val previous = env.adoptEmptyCurriculum()
        val reviewId = review()

        val result = env.confirmImport("prog", reviewId, draft(), "Importado") as ConfirmImportResult.Success

        assertEquals(result.curriculumVersionId, plan().version.id)
        val history = env.associations.observeHistory("prog").first()
        assertEquals(listOf(result.curriculumVersionId, previous), history.map { it.curriculumVersionId })
    }

    // ---- Ediciones y comprobaciones puras ----

    @Test
    fun comprobacion_detectaLoQueImpediriaGuardar() {
        val cycle = draft().let { d ->
            ImportDraftEditor.addRequirement(d, "s1", "s3", RequirementKind.PASSED)
        }
        assertTrue(ImportDraftCheck.problems(cycle).any { it is DraftProblem.Cycle })

        val skippedRequired = ImportDraftEditor.setSkipped(draft(), "s1", skipped = true)
        assertEquals(listOf(DraftProblem.RequiresSkipped("s3", "s1")), ImportDraftCheck.problems(skippedRequired))

        val noType = draft().let { d -> d.copy(curriculum = d.curriculum.copy(periods = d.curriculum.periods.map { it.copy(periodType = null) })) }
        assertEquals(2, ImportDraftCheck.problems(noType).count { it is DraftProblem.PeriodWithoutType })
        assertTrue(ImportDraftCheck.problems(ImportDraftEditor.setMissingPeriodTypes(noType, PeriodType.QUADRIMESTER)).isEmpty())

        val duplicated = ImportDraftEditor.editSubject(draft(), "s2", "cálculo i", null)
        assertEquals(listOf(DraftProblem.DuplicateNameInPeriod("s2")), ImportDraftCheck.problems(duplicated))
    }

    @Test
    fun edicion_moverResolverYMarcarRevisada() {
        val moved = ImportDraftEditor.moveSubject(draft(), "s2", "p2")
        assertEquals(listOf("s3", "s4", "s2"), moved.curriculum.periods[1].subjects.map { it.key })
        assertEquals(listOf("s1"), moved.curriculum.periods[0].subjects.map { it.key })
        assertEquals(listOf("s1"), ImportDraftEditor.moveSubject(draft(), "s1", null).curriculum.unassigned.map { it.key })

        val doubtful = draft().let { d ->
            val periods = d.curriculum.periods.map { p ->
                p.copy(subjects = p.subjects.map { s -> if (s.key == "s3") s.copy(name = s.name.copy(needsReview = true), requirements = listOf(ExtractedRequirement(RequirementKind.PASSED, 1, ExtractedField("Calculo")))) else s })
            }
            d.copy(curriculum = d.curriculum.copy(periods = periods))
        }
        val resolved = ImportDraftEditor.resolveRequirement(doubtful, "s3", 0, "s1")
        val requirement = resolved.curriculum.allSubjects.single { it.key == "s3" }.requirements.single()
        assertEquals("s1", requirement.resolvedSubjectKey)
        assertEquals("Cálculo I", requirement.reference.value)
        val reviewed = ImportDraftEditor.markReviewed(resolved, "s3").curriculum.allSubjects.single { it.key == "s3" }
        assertFalse(reviewed.name.needsReview)
        assertFalse(reviewed.requirements.single().reference.needsReview)
    }

    @Test
    fun anadirRequisito_conAlternativas_seAnadeACadaUna() {
        val withOptions = draft().let { d ->
            val periods = d.curriculum.periods.map { p ->
                p.copy(
                    subjects = p.subjects.map { s ->
                        if (s.key != "s3") s else s.copy(
                            requirements = listOf(
                                ExtractedRequirement(RequirementKind.PASSED, 1, ExtractedField("Cálculo I", needsReview = false), "s1"),
                                ExtractedRequirement(RequirementKind.PASSED, 2, ExtractedField("Física I", needsReview = false), "s2"),
                            ),
                        )
                    },
                )
            }
            d.copy(curriculum = d.curriculum.copy(periods = periods))
        }
        val added = ImportDraftEditor.addRequirement(withOptions, "s3", "s4", RequirementKind.TAKEN)
        val requirements = added.curriculum.allSubjects.single { it.key == "s3" }.requirements
        assertEquals(listOf(1, 2), requirements.filter { it.resolvedSubjectKey == "s4" }.map { it.group })
    }

    @Test
    fun sugerencias_seriesNumeradas() {
        val draft = ExtractionResult(
            documentName = "malla.pdf",
            detectedLanguage = "es",
            pageCount = 1,
            curriculum = ExtractedCurriculum(
                name = ExtractedField("Plan"),
                periods = listOf(
                    ExtractedPeriod("p1", ExtractedField("Semestre I"), ExtractedField(1), listOf(subject("a", "Matemática"), subject("x", "Inglés 1")), PeriodType.SEMESTER),
                    ExtractedPeriod("p2", ExtractedField("Semestre II"), ExtractedField(2), listOf(subject("b", "Matemática I"), subject("y", "Inglés")), PeriodType.SEMESTER),
                    ExtractedPeriod("p3", ExtractedField("Semestre III"), ExtractedField(3), listOf(subject("c", "Matematica III")), PeriodType.SEMESTER),
                ),
            ),
        )
        assertNull("La siguiente ya es la I: no hay número anterior que proponer", ImportNameSuggestions.suggestion(draft, "a"))

        // Al corregir la primera, la siguiente propone el número que sigue.
        val corrected = ImportDraftEditor.editSubject(draft, "a", "Matemática I", null)
        assertEquals("Matemática II", ImportNameSuggestions.suggestion(corrected, "b"))
        assertNull("Ya encaja (sin tildes da igual)", ImportNameSuggestions.suggestion(ImportDraftEditor.editSubject(corrected, "b", "Matemática II", null), "c"))

        assertEquals("Se respeta el estilo arábigo", "Inglés 2", ImportNameSuggestions.suggestion(draft, "y"))
        assertNull(ImportNameSuggestions.suggestion(draft, "x"))
    }

    @Test
    fun sugerencias_numeroMalLeidoComoBarra() {
        // El OCR leyó el número romano como «|»: no se sabe si era I o II, así que se numera por orden.
        val draft = ExtractionResult(
            documentName = "malla.pdf",
            detectedLanguage = "es",
            pageCount = 1,
            curriculum = ExtractedCurriculum(
                name = ExtractedField("Plan"),
                periods = listOf(
                    ExtractedPeriod("p1", ExtractedField("Semestre I"), ExtractedField(1), listOf(subject("a", "Programación")), PeriodType.SEMESTER),
                    ExtractedPeriod("p2", ExtractedField("Semestre II"), ExtractedField(2), listOf(subject("b", "Programación |")), PeriodType.SEMESTER),
                ),
            ),
        )
        assertEquals("Programación I", ImportNameSuggestions.suggestion(draft, "a"))
        assertEquals("Programación II", ImportNameSuggestions.suggestion(draft, "b"))

        // Con la primera corregida, la barra se resuelve a partir de ella.
        val corrected = ImportDraftEditor.editSubject(draft, "a", "Programación I", null)
        assertNull(ImportNameSuggestions.suggestion(corrected, "a"))
        assertEquals("Programación II", ImportNameSuggestions.suggestion(corrected, "b"))
    }
}
