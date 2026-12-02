package com.uniflow.app.feature.curriculum.subject

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.AcademicHistory
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CreditTransfer
import com.uniflow.app.domain.usecase.transfer.ObserveCreditTransferUseCase
import com.uniflow.app.domain.usecase.curriculum.CurriculumSubjectDetail
import com.uniflow.app.domain.usecase.curriculum.GetCurriculumSubjectDetailUseCase
import com.uniflow.app.domain.usecase.period.ObserveProgramAcademicPeriodsUseCase
import com.uniflow.app.domain.usecase.record.ObserveAcademicHistoryUseCase
import com.uniflow.app.feature.curriculum.navigation.CurriculumSubjectRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

/** Un intento listo para mostrar. */
data class AttemptRowUi(
    val attemptId: String,
    val attemptNumber: Int,
    val status: AttemptStatus,
    /** Nombre del período real; `null` si no se indicó. */
    val periodName: String?,
    val notes: String?,
    /** Optativa elegida en este intento (#155); `null` si no aplica o no se indicó. */
    val electiveChoice: String? = null,
)

/** Por qué no se puede registrar otro intento ahora. */
enum class RegisterBlock {
    /** Hay un intento en curso: primero se registra su resultado. */
    IN_PROGRESS,

    /** Ya está aprobada o exonerada. */
    APPROVED,

    /** Está convalidada (#27). */
    TRANSFERRED,
}

/** Convalidación lista para mostrar. */
data class TransferUi(val institution: String, val sourceSubjectName: String?, val resolutionDate: LocalDate?)

/**
 * Historial de la asignatura en el programa actual. [currentStatus] `null` = pendiente (sin intentos).
 * [attempts] van del primero al último: explican cómo se llegó al estado actual.
 */
data class SubjectHistoryUi(
    val currentStatus: AttemptStatus? = null,
    val attempts: List<AttemptRowUi> = emptyList(),
    val registerBlock: RegisterBlock? = null,
    val transfer: TransferUi? = null,
) {
    /** Se puede convalidar si no está aprobada, ni en curso, ni ya convalidada. */
    val canTransfer: Boolean get() = transfer == null && registerBlock == null
}

internal fun AcademicHistory?.toUi(periods: List<AcademicPeriod>, transfer: CreditTransfer? = null): SubjectHistoryUi {
    val transferUi = transfer?.let { TransferUi(it.sourceInstitution, it.sourceSubjectName, it.resolutionDate) }
    if (this == null) return SubjectHistoryUi(registerBlock = RegisterBlock.TRANSFERRED.takeIf { transfer != null }, transfer = transferUi)
    val periodNames = periods.associate { it.id to it.name }
    val last = attempts.lastOrNull()
    return SubjectHistoryUi(
        currentStatus = record.currentStatus,
        attempts = attempts.map { AttemptRowUi(it.id, it.attemptNumber, it.status, it.academicPeriodId?.let(periodNames::get), it.notes, it.electiveChoice) },
        transfer = transferUi,
        registerBlock = when {
            transfer != null -> RegisterBlock.TRANSFERRED
            last?.status == AttemptStatus.IN_PROGRESS -> RegisterBlock.IN_PROGRESS
            last?.status?.isApproved == true -> RegisterBlock.APPROVED
            else -> null
        },
    )
}

sealed interface SubjectDetailUiState {
    data object Loading : SubjectDetailUiState
    data object Error : SubjectDetailUiState

    /** No existe o no pertenece al plan del programa actual. */
    data object NotFound : SubjectDetailUiState
    data class Content(val detail: CurriculumSubjectDetail, val history: SubjectHistoryUi = SubjectHistoryUi()) : SubjectDetailUiState
}

/**
 * Detalle de una asignatura del plan con su historial académico. El historial se observa: al
 * volver de registrar o corregir un intento, la pantalla ya muestra el estado nuevo.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SubjectDetailViewModel @Inject constructor(
    private val getDetail: GetCurriculumSubjectDetailUseCase,
    private val observeHistory: ObserveAcademicHistoryUseCase,
    private val observePeriods: ObserveProgramAcademicPeriodsUseCase,
    private val observeTransfer: ObserveCreditTransferUseCase,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val curriculumSubjectId: String = checkNotNull(savedStateHandle[CurriculumSubjectRoute.ARG_ID])

    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<SubjectDetailUiState> = reloads.flatMapLatest {
        flow {
            val detail = getDetail(curriculumSubjectId)
            if (detail == null) {
                emit(SubjectDetailUiState.NotFound)
                return@flow
            }
            emitAll(
                combine(
                    observeHistory(detail.programId, detail.subject.subject.id),
                    observePeriods(detail.programId),
                    observeTransfer(detail.programId, detail.subject.subject.id),
                ) { history, periods, transfer -> SubjectDetailUiState.Content(detail, history.toUi(periods, transfer)) },
            )
        }
            .onStart<SubjectDetailUiState> { emit(SubjectDetailUiState.Loading) }
            .catch { emit(SubjectDetailUiState.Error) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubjectDetailUiState.Loading)

    fun retry() {
        reloads.value++
    }
}
