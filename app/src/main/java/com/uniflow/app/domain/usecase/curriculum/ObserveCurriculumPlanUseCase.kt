package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.Curriculum
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.CurriculumVersion
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.repository.AcademicRecordRepository
import com.uniflow.app.domain.repository.CreditTransferRepository
import com.uniflow.app.domain.repository.CurriculumRepository
import com.uniflow.app.domain.repository.RequirementRepository
import com.uniflow.app.domain.repository.StudentCurriculumRepository
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

/** Período curricular con sus asignaturas; `period == null` agrupa las que no tienen período. */
data class PlanSection(
    val period: CurriculumPeriod?,
    val subjects: List<PlacedSubject>,
)

data class CurriculumPlan(
    val program: StudentProgram,
    val curriculum: Curriculum,
    val version: CurriculumVersion,
    /** En orden de período curricular; las asignaturas sin período, al final. */
    val sections: List<PlanSection>,
    /** Alternativas de requisitos por asignatura (ID de su ubicación en el pensum). */
    val requirementsBySubject: Map<String, List<RequirementGroup>>,
    /**
     * Estado consolidado de las asignaturas cursadas en el programa, por ID de **asignatura**
     * (no de ubicación). Las que no aparecen están pendientes.
     */
    val recordStatusBySubject: Map<String, AttemptStatus> = emptyMap(),
    /** Asignaturas convalidadas en el programa (#27), por ID de asignatura: cuentan como aprobadas. */
    val transferredSubjects: Set<String> = emptySet(),
) {
    val subjectCount: Int get() = sections.sumOf { it.subjects.size }
}

sealed interface CurriculumPlanState {
    /** No hay programa actual válido (ver ActiveProgramState). */
    data object NoActiveProgram : CurriculumPlanState

    /** El programa actual no tiene pensum adoptado. */
    data class NoCurriculum(val program: StudentProgram) : CurriculumPlanState
    data class Ready(val plan: CurriculumPlan) : CurriculumPlanState
}

/**
 * Plan curricular del **programa actual**. Al cambiar de programa o de pensum, las consultas
 * anteriores se cancelan (`flatMapLatest`), así que nunca se mezclan datos de dos programas.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveCurriculumPlanUseCase @Inject constructor(
    private val observeActiveProgram: ObserveActiveProgramUseCase,
    private val studentCurriculumRepository: StudentCurriculumRepository,
    private val curriculumRepository: CurriculumRepository,
    private val requirementRepository: RequirementRepository,
    private val recordRepository: AcademicRecordRepository,
    private val transferRepository: CreditTransferRepository,
) {
    operator fun invoke(): Flow<CurriculumPlanState> =
        observeActiveProgram().flatMapLatest { active ->
            val program = (active as? ActiveProgramState.Selected)?.program
                ?: return@flatMapLatest flowOf(CurriculumPlanState.NoActiveProgram)
            forProgram(program)
        }.distinctUntilChanged()

    /** Plan de un programa concreto, sea o no el actual (p. ej. el avance de cada uno en «Mis programas», #133). */
    fun forProgram(program: StudentProgram): Flow<CurriculumPlanState> =
        studentCurriculumRepository.observeActive(program.id)
            .distinctUntilChanged { old, new -> old?.curriculumVersionId == new?.curriculumVersionId }
            .flatMapLatest { association ->
                if (association == null) flowOf(CurriculumPlanState.NoCurriculum(program)) else planFlow(program, association.curriculumVersionId)
            }
            .distinctUntilChanged()

    private fun planFlow(program: StudentProgram, versionId: String): Flow<CurriculumPlanState> = flow {
        val version = curriculumRepository.getVersion(versionId)
        val curriculum = version?.let { curriculumRepository.getCurriculum(it.curriculumId) }
        if (version == null || curriculum == null) {
            // La FK RESTRICT impide borrar una versión adoptada; si aun así faltara, no se inventa un plan.
            emit(CurriculumPlanState.NoCurriculum(program))
            return@flow
        }
        combine(
            curriculumRepository.observePeriods(versionId),
            curriculumRepository.observePlacedSubjects(versionId),
            requirementRepository.observeGroups(versionId),
            recordRepository.observeRecords(program.id),
            transferRepository.observeTransfers(program.id),
        ) { periods, subjects, groups, records, transfers ->
            CurriculumPlanState.Ready(
                CurriculumPlan(
                    program = program,
                    curriculum = curriculum,
                    version = version,
                    sections = buildSections(periods, subjects),
                    requirementsBySubject = groups.groupBy { it.targetCurriculumSubjectId },
                    recordStatusBySubject = records.associate { it.subjectId to it.currentStatus },
                    transferredSubjects = transfers.map { it.subjectId }.toSet(),
                ),
            )
        }.collect { emit(it) }
    }

    private fun buildSections(periods: List<CurriculumPeriod>, subjects: List<PlacedSubject>): List<PlanSection> {
        val byPeriod = subjects.groupBy { it.placement.curriculumPeriodId }
        val sections = periods.sortedBy { it.sequence }.map { period ->
            PlanSection(period, byPeriod[period.id].orEmpty().sortedBy { it.placement.displayOrder })
        }
        val unplaced = byPeriod[null].orEmpty().sortedBy { it.placement.displayOrder }
        return if (unplaced.isEmpty()) sections else sections + PlanSection(null, unplaced)
    }
}
