package com.uniflow.app.domain.usecase.importing

import com.uniflow.app.domain.model.ExtractedSubject
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.ExtractionWarningCode
import com.uniflow.app.domain.model.FieldConfidence
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Interpretación del pensum (#49) con textos de muestra ficticios, como los entregan PDF (#46) y DOCX (#48). */
class CurriculumInterpreterTest {

    private fun text(vararg pages: String, truncated: Boolean = false) = DocumentText(
        pageCount = pages.size,
        pages = pages.mapIndexed { i, page -> PageText(i + 1, page, TextQuality.isUseful(page)) },
        truncated = truncated,
    )

    private fun interpret(vararg pages: String) = CurriculumInterpreter.interpret("pensum.pdf", text(*pages))

    private fun ExtractionResult.subject(code: String): ExtractedSubject = curriculum.allSubjects.single { it.code.value == code }

    private fun ExtractionResult.codes(warning: ExtractionWarningCode) = warnings.filter { it.code == warning }

    @Test
    fun pdfDigital_periodosAsignaturasYRequisitos() {
        val result = interpret(
            """
            Plan de estudios de prueba
            Semestre I
            MAT-101  Calculo I
            FIS-101  Fisica General
            PRG-101  Programacion I
            """.trimIndent(),
            """
            Semestre II
            MAT-102  Calculo II  Requisito: MAT-101
            PRG-102  Programacion II  Requisito: PRG-101
            """.trimIndent(),
        )
        assertEquals("Plan de estudios de prueba", result.curriculum.name.value)
        assertEquals(listOf("Semestre I", "Semestre II"), result.curriculum.periods.map { it.name.value })
        assertEquals(listOf(1, 2), result.curriculum.periods.map { it.sequence.value })
        assertEquals(listOf(PeriodType.SEMESTER, PeriodType.SEMESTER), result.curriculum.periods.map { it.periodType })
        assertEquals(listOf("Calculo I", "Fisica General", "Programacion I"), result.curriculum.periods[0].subjects.map { it.name.value })
        val calculo2 = result.subject("MAT-102")
        assertEquals("Calculo II", calculo2.name.value)
        val requirement = calculo2.requirements.single()
        assertEquals(RequirementKind.PASSED, requirement.kind)
        assertEquals(result.subject("MAT-101").key, requirement.resolvedSubjectKey)
        assertEquals(2, result.subject("PRG-102").name.source?.page)
        assertTrue("Sin advertencias: ${result.warnings}", result.warnings.isEmpty())
        assertFalse(result.isPartial)
        assertNull("Borrador coherente", ExtractionResultValidator.problem(result))
    }

    @Test
    fun tablaDocx_usaLasColumnasDeLaFilaDeTitulos() {
        // Como los entrega DocxParser: celdas separadas por tabulador, también las vacías del final.
        val header = listOf("Código", "Asignatura", "Créditos", "Prerrequisitos", "Correquisitos").joinToString("\t")
        val result = interpret(
            listOf(
                "Pensum de Ingeniería de prueba",
                "Primer semestre",
                header,
                listOf("MAT-101", "Cálculo I", "4", "", "").joinToString("\t"),
                listOf("FIS-101", "Física I", "4", "", "MAT-101").joinToString("\t"),
                "Segundo semestre",
                header,
                listOf("MAT-102", "Cálculo II", "4", "MAT-101", "").joinToString("\t"),
                listOf("INF-102", "Inglés 2", "2", "Ninguno", "").joinToString("\t"),
            ).joinToString("\n"),
        )
        assertEquals(listOf(1, 2), result.curriculum.periods.map { it.sequence.value })
        assertEquals("Cálculo I", result.subject("MAT-101").name.value)
        assertEquals("Los números del nombre se conservan", "Inglés 2", result.subject("INF-102").name.value)
        assertEquals(FieldConfidence.HIGH, result.subject("MAT-101").name.confidence)
        assertTrue("Ninguno: sin requisitos", result.subject("INF-102").requirements.isEmpty())
        val coreq = result.subject("FIS-101").requirements.single()
        assertEquals(RequirementKind.TAKEN, coreq.kind)
        assertEquals(result.subject("MAT-101").key, coreq.resolvedSubjectKey)
        assertEquals(RequirementKind.PASSED, result.subject("MAT-102").requirements.single().kind)
        assertTrue("Los créditos no se guardan en ningún lado", result.curriculum.allSubjects.none { it.name.value?.contains("4") == true })
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun encabezados_ordinalesRomanosYTipos() {
        val result = interpret(
            """
            Primer Semestre
            AAA-101  Uno
            II Cuatrimestre
            BBB-101  Dos
            Trimestre 3
            CCC-101  Tres
            Año 4:
            DDD-101  Cuatro
            3er Ciclo
            EEE-101  Cinco
            """.trimIndent(),
        )
        val periods = result.curriculum.periods
        assertEquals(listOf(1, 2, 3, 4, 3), periods.map { it.sequence.value })
        assertEquals(listOf(PeriodType.SEMESTER, PeriodType.QUADRIMESTER, PeriodType.TRIMESTER, PeriodType.YEAR, PeriodType.OTHER), periods.map { it.periodType })
        assertEquals("Año 4", periods[3].name.value)
    }

    @Test
    fun requisitos_alternativasYCondiciones() {
        val result = interpret(
            """
            Semestre 1
            MAT-101  Cálculo I
            FIS-101  Física I
            MAT-110  Matemática Básica
            Semestre 2
            MAT-201  Cálculo II  Requisitos: MAT-101 y FIS-101 o MAT-110
            """.trimIndent(),
        )
        val requirements = result.subject("MAT-201").requirements
        assertEquals(listOf(1, 1, 2), requirements.map { it.group })
        assertEquals(listOf("MAT-101", "FIS-101", "MAT-110"), requirements.map { it.reference.value })
        assertTrue(requirements.all { it.resolvedSubjectKey != null })
    }

    @Test
    fun requisitoDesconocido_yPorNombre() {
        val result = interpret(
            """
            Semestre I
            ALG-101  Álgebra
            Semestre II
            ALG-201  Álgebra Lineal  Prerrequisito: algebra
            ALG-202  Geometría  Prerrequisito: XYZ-999
            """.trimIndent(),
        )
        assertEquals("Por nombre, sin tildes ni mayúsculas", result.subject("ALG-101").key, result.subject("ALG-201").requirements.single().resolvedSubjectKey)
        val unknown = result.subject("ALG-202").requirements.single()
        assertNull(unknown.resolvedSubjectKey)
        assertTrue(unknown.reference.needsReview)
        assertEquals(listOf(result.subject("ALG-202").key), result.codes(ExtractionWarningCode.UNKNOWN_REQUIREMENT).map { it.subjectKey })
    }

    @Test
    fun sinCodigo_dentroDeUnPeriodo_esDudosa() {
        val result = interpret(
            """
            Semestre I
            Introducción a la Programación
            Total de créditos: 20
            """.trimIndent(),
        )
        val subject = result.curriculum.periods.single().subjects.single()
        assertEquals("Introducción a la Programación", subject.name.value)
        assertNull(subject.code.value)
        assertEquals(FieldConfidence.LOW, subject.name.confidence)
        assertTrue("Se marca para revisar", subject.name.needsReview)
    }

    @Test
    fun duplicadosYCiclos_seAdvierten() {
        val result = interpret(
            """
            Semestre I
            AAA-101  Programación  Requisito: BBB-101
            BBB-101  Algoritmos  Requisito: AAA-101
            AAA-101  Otra con el mismo código
            CCC-101  programación
            """.trimIndent(),
        )
        assertEquals(1, result.codes(ExtractionWarningCode.DUPLICATE_CODE).size)
        assertEquals(1, result.codes(ExtractionWarningCode.POSSIBLE_DUPLICATE_NAME).size)
        assertEquals(2, result.codes(ExtractionWarningCode.REQUIREMENT_CYCLE).size)
    }

    @Test
    fun antesDelPrimerPeriodo_sinPeriodo() {
        val result = interpret("XYZ-100  Curso propedéutico\nSemestre I\nAAA-101  Uno")
        assertEquals(listOf("Curso propedéutico"), result.curriculum.unassigned.map { it.name.value })
        assertEquals("Sin título: el nombre del archivo, a revisar", "pensum", result.curriculum.name.value)
        assertTrue(result.curriculum.name.needsReview)
    }

    @Test
    fun extraccionParcial_seIdentifica() {
        val text = DocumentText(2, listOf(PageText(1, "Semestre I\nAAA-101  Uno", true), PageText(2, "", false)))
        val result = CurriculumInterpreter.interpret("escaneado.pdf", text)
        assertTrue(result.isPartial)
        assertEquals(1, result.codes(ExtractionWarningCode.PARTIAL_EXTRACTION).size)
        assertTrue(CurriculumInterpreter.interpret("largo.pdf", text("Semestre I\nAAA-101  Uno", truncated = true)).isPartial)
    }

    @Test
    fun textoQueNoEsUnPensum_seAdvierte() {
        val result = interpret(
            """
            Querida familia: este documento resume las actividades del año.
            Hubo una reunión en marzo y otra en junio.
            Las inscripciones abren pronto.
            Recuerden traer la documentación completa.
            Gracias por su atención.
            Atentamente, la administración.
            """.trimIndent(),
        )
        assertTrue(result.curriculum.allSubjects.isEmpty())
        assertEquals(1, result.codes(ExtractionWarningCode.LOW_QUALITY_TEXT).size)
    }

    @Test
    fun noConfundeEncabezadosConFrases() {
        val result = interpret("Semestre 1 de la carrera de ingeniería en sistemas computacionales\nAAA-101  Uno")
        assertTrue(result.curriculum.periods.isEmpty())
    }
}
