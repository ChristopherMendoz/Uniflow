package com.uniflow.app.feature.eligibility

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.OfferingRule
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.eligibility.EligibilityState
import com.uniflow.app.domain.usecase.eligibility.ObserveEligibilityUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Una condición que falta, lista para explicar ("Aprobar Programación I (reprobada)"). */
data class MissingConditionUi(
    val kind: RequirementKind,
    val requiredName: String,
    /** Estado de la requerida; `null` = nunca cursada. */
    val requiredStatus: AttemptStatus?,
    val requiredInProgress: Boolean,
)

data class EligibilityRowUi(
    val curriculumSubjectId: String,
    val name: String,
    val code: String?,
    /** Período curricular original; `null` = sin período en el plan. */
    val periodName: String?,
    val eligibility: Eligibility,
    /** Estado propio (p. ej. reprobada: disponible para repetir); `null` = nunca cursada. */
    val ownStatus: AttemptStatus?,
    /** Si está bloqueada, lo que falta de la alternativa más cercana. */
    val missing: List<MissingConditionUi> = emptyList(),
    /** Número de alternativas de requisitos (para decir "opción más cercana" si hay varias). */
    val alternativeCount: Int = 0,
    /** Aprobada, o con los requisitos cumplidos, gracias a una equivalencia. */
    val viaEquivalence: Boolean = false,
    /** Parte del año en que se ofrece (#92) y tipo de período para nombrarla; `null` si no aplica. */
    val offeredTerm: Int? = null,
    val periodType: PeriodType? = null,
    /** Convalidada (#27). */
    val transferred: Boolean = false,
    /** Disponible solo si se lleva en el mismo período con estas (cursar a la vez, #122). */
    val togetherWith: List<String> = emptyList(),
)

sealed interface EligibilityUiState {
    data object Loading : EligibilityUiState
    data object Error : EligibilityUiState
    data object NoActiveProgram : EligibilityUiState
    data object NoCurriculum : EligibilityUiState

    /** [rows] ya filtradas por [filter]; [counts] tiene el total de cada filtro. */
    data class Content(
        val filter: Eligibility,
        val counts: Map<Eligibility, Int>,
        val rows: List<EligibilityRowUi>,
    ) : EligibilityUiState
}

/** Orden de las pestañas: lo que se puede inscribir primero. */
val ELIGIBILITY_FILTERS = listOf(Eligibility.AVAILABLE, Eligibility.BLOCKED, Eligibility.IN_PROGRESS, Eligibility.APPROVED)

internal fun EligibilityState.Ready.toRows(): List<EligibilityRowUi> {
    val placed = plan.sections.flatMap { section -> section.subjects.map { it to section.period } }
    val namesById = placed.associate { (subject, _) -> subject.placement.id to subject.subject.name }
    return placed.mapNotNull { (subject, period) ->
        val result = byCurriculumSubject[subject.placement.id] ?: return@mapNotNull null
        EligibilityRowUi(
            curriculumSubjectId = subject.placement.id,
            name = subject.subject.name,
            code = subject.subject.code,
            periodName = period?.name,
            offeredTerm = period?.let(OfferingRule::curricularTerm),
            periodType = period?.periodType,
            transferred = result.standing.transferred,
            eligibility = result.eligibility,
            ownStatus = result.standing.ownStatus,
            missing = result.missing.map {
                MissingConditionUi(it.kind, namesById[it.requiredCurriculumSubjectId].orEmpty(), it.requiredStatus, it.requiredInProgress)
            },
            alternativeCount = result.alternatives.size,
            togetherWith = result.togetherWith.map { namesById[it].orEmpty() },
            viaEquivalence = result.standing.approvedViaEquivalence ||
                (result.eligibility == Eligibility.AVAILABLE && result.explainingAlternative?.conditions?.any { it.viaEquivalence } == true),
        )
    }
}

/**
 * Asignaturas del plan del **programa actual** clasificadas por elegibilidad, con la explicación
 * de cada bloqueo (motor de #29). El filtro elegido sobrevive a la recreación del proceso.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EligibilityViewModel @Inject constructor(
    observeEligibility: ObserveEligibilityUseCase,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)
    private val filter = MutableStateFlow(
        savedStateHandle.get<String>(KEY_FILTER)?.let { runCatching { Eligibility.valueOf(it) }.getOrNull() } ?: Eligibility.AVAILABLE,
    )

    /** Datos del motor, o carga/error, antes de aplicar el filtro. */
    private sealed interface Source {
        data object Loading : Source
        data object Error : Source
        data class Loaded(val state: EligibilityState) : Source
    }

    private val source = reloads.flatMapLatest {
        observeEligibility()
            .map<EligibilityState, Source> { Source.Loaded(it) }
            .onStart { emit(Source.Loading) }
            .catch { emit(Source.Error) }
    }

    val uiState: StateFlow<EligibilityUiState> = combine(source, filter) { source, selected ->
        when (val state = (source as? Source.Loaded)?.state) {
            null -> if (source == Source.Error) EligibilityUiState.Error else EligibilityUiState.Loading
            is EligibilityState.Ready -> {
                val rows = state.toRows()
                EligibilityUiState.Content(
                    filter = selected,
                    counts = ELIGIBILITY_FILTERS.associateWith { f -> rows.count { it.eligibility == f } },
                    rows = rows.filter { it.eligibility == selected },
                )
            }
            EligibilityState.NoActiveProgram -> EligibilityUiState.NoActiveProgram
            EligibilityState.NoCurriculum -> EligibilityUiState.NoCurriculum
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EligibilityUiState.Loading)

    fun onFilterChange(eligibility: Eligibility) {
        filter.value = eligibility
        savedStateHandle[KEY_FILTER] = eligibility.name
    }

    fun retry() {
        reloads.value++
    }

    private companion object {
        const val KEY_FILTER = "eligibility_filter"
    }
}
