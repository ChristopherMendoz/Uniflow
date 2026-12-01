package com.uniflow.app.domain.usecase.progress

import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlan
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.curriculum.ObserveCurriculumPlanUseCase
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Avance de un programa sobre su plan actual (PRODUCT_SPEC §6.8). Se mide **solo por asignaturas**:
 * UniFlow no maneja calificaciones ni créditos.
 *
 * Cada asignatura del plan cuenta una vez, según su estado consolidado (el de su último intento),
 * aunque tenga varios intentos. Todas las cifras se refieren a las asignaturas del plan: lo
 * cursado de otras versiones no cuenta hasta que lo traslade el motor de equivalencias.
 */
data class ProgramProgress(
    val totalSubjects: Int,
    /** Aprobadas o exoneradas. */
    val approved: Int,
    val inProgress: Int,
    /** Su último intento fue reprobado o retirado: siguen sin aprobar. */
    val toRetake: Int,
    /** Nunca cursadas. */
    val pending: Int,
) {
    /** Porcentaje entero (redondeado hacia abajo, para no anunciar 100 % antes de terminar). */
    val percent: Int get() = if (totalSubjects == 0) 0 else approved * 100 / totalSubjects

    /** Fracción para indicadores visuales, entre 0 y 1. */
    val fraction: Float get() = if (totalSubjects == 0) 0f else approved.toFloat() / totalSubjects

    /** Plan sin asignaturas: no hay base para calcular el avance. */
    val isEmpty: Boolean get() = totalSubjects == 0
}

/** Cálculo puro a partir del plan y los estados consolidados (por ID de asignatura). */
object ProgressCalculator {
    fun calculate(plan: CurriculumPlan): ProgramProgress {
        // Una convalidada (#27) cuenta como aprobada, tenga o no intentos previos.
        val statuses = plan.sections.flatMap { it.subjects }.map {
            if (it.subject.id in plan.transferredSubjects) AttemptStatus.PASSED else plan.recordStatusBySubject[it.subject.id]
        }
        return ProgramProgress(
            totalSubjects = statuses.size,
            approved = statuses.count { it?.isApproved == true },
            inProgress = statuses.count { it == AttemptStatus.IN_PROGRESS },
            toRetake = statuses.count { it == AttemptStatus.FAILED || it == AttemptStatus.WITHDRAWN },
            pending = statuses.count { it == null },
        )
    }
}

sealed interface ProgressState {
    /** No hay programa actual válido. */
    data object NoActiveProgram : ProgressState

    /** El programa actual no tiene plan: no hay sobre qué calcular. */
    data object NoCurriculum : ProgressState
    data class Ready(val progress: ProgramProgress) : ProgressState
}

/**
 * Avance del **programa actual**; se recalcula al registrar intentos o editar el plan.
 * [plans] es la fuente del plan (inyectable en pruebas sin base de datos).
 */
class ObserveProgramProgressUseCase(private val plans: () -> Flow<CurriculumPlanState>) {

    @Inject
    constructor(observePlan: ObserveCurriculumPlanUseCase) : this({ observePlan() })

    operator fun invoke(): Flow<ProgressState> = plans().map { state ->
        when (state) {
            CurriculumPlanState.NoActiveProgram -> ProgressState.NoActiveProgram
            is CurriculumPlanState.NoCurriculum -> ProgressState.NoCurriculum
            is CurriculumPlanState.Ready -> ProgressState.Ready(ProgressCalculator.calculate(state.plan))
        }
    }.distinctUntilChanged()
}


/**
 * Avance de **varios** programas a la vez (#133, «Mis programas»), por ID de programa. Un programa
 * sin plan no aparece en el mapa. [plans] da el plan de un programa (inyectable en pruebas).
 */
class ObserveProgramsProgressUseCase(private val plans: (StudentProgram) -> Flow<CurriculumPlanState>) {

    @Inject
    constructor(observePlan: ObserveCurriculumPlanUseCase) : this(observePlan::forProgram)

    operator fun invoke(programs: List<StudentProgram>): Flow<Map<String, ProgramProgress>> {
        if (programs.isEmpty()) return flowOf(emptyMap())
        val flows = programs.map { program ->
            plans(program).map { state -> program.id to (state as? CurriculumPlanState.Ready)?.let { ProgressCalculator.calculate(it.plan) } }
        }
        return combine(flows) { pairs -> pairs.mapNotNull { (id, progress) -> progress?.let { id to it } }.toMap() }.distinctUntilChanged()
    }
}
