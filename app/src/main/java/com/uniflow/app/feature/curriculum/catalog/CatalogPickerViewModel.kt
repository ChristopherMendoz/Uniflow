package com.uniflow.app.feature.curriculum.catalog

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.usecase.catalog.AdoptCatalogVersionUseCase
import com.uniflow.app.domain.usecase.catalog.BrowseCatalogUseCase
import com.uniflow.app.domain.usecase.catalog.CatalogPreview
import com.uniflow.app.domain.usecase.catalog.GetCatalogVersionPreviewUseCase
import com.uniflow.app.domain.usecase.curriculum.AdoptionResult
import com.uniflow.app.feature.curriculum.navigation.CatalogPickerRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.Normalizer
import javax.inject.Inject

/** Paso de la selección, de lo general a lo concreto (PRODUCT_SPEC §4.1). */
enum class CatalogStep { COUNTRY, UNIVERSITY, FACULTY, PROGRAM, VERSION }

/**
 * Una opción de la lista. [id] `null` en la de «todas las facultades». [detail]: dato
 * secundario (siglas, título, vigencia); [label] de una versión: su etiqueta.
 */
data class CatalogOptionUi(val id: String?, val name: String, val detail: String? = null, val label: String? = null)

/** Lo elegido hasta ahora, para mostrarlo arriba y volver atrás. */
data class CatalogChoice(val id: String?, val name: String)

sealed interface CatalogPickerUiState {
    data object Loading : CatalogPickerUiState
    data object Error : CatalogPickerUiState

    data class Content(
        val step: CatalogStep,
        /** Elecciones de los pasos anteriores, en orden. */
        val path: List<CatalogChoice>,
        val query: String,
        /** Opciones del paso, ya filtradas por [query]. */
        val options: List<CatalogOptionUi>,
        /** Había opciones antes de filtrar (para distinguir «sin resultados» de «vacío»). */
        val hasOptions: Boolean,
    ) : CatalogPickerUiState
}

/** Versión elegida, pendiente de confirmar. */
data class PendingAdoption(val versionId: String, val curriculumName: String, val versionLabel: String)

/** Vista de solo lectura de una versión del catálogo; no guarda nada. */
sealed interface CatalogPreviewUiState {
    data object Loading : CatalogPreviewUiState
    data object Error : CatalogPreviewUiState

    /** La versión ya no existe o no es del catálogo. */
    data object Unavailable : CatalogPreviewUiState
    data class Content(val target: PendingAdoption, val preview: CatalogPreview) : CatalogPreviewUiState
}

data class CatalogActionState(
    val pending: PendingAdoption? = null,
    val isAdopting: Boolean = false,
    val adoptFailed: Boolean = false,
    /** La versión se retiró del catálogo mientras se elegía. */
    val withdrawn: Boolean = false,
    /** Adoptada: la pantalla vuelve al plan. */
    val adopted: Boolean = false,
)

/**
 * Elegir un pensum del catálogo para el programa (#22). Cada elección se guarda en el
 * [SavedStateHandle], así que la selección sobrevive a la recreación del proceso. Elegir la
 * versión pide confirmación y la adopta; los datos del catálogo no se modifican.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CatalogPickerViewModel @Inject constructor(
    private val browse: BrowseCatalogUseCase,
    private val adoptVersion: AdoptCatalogVersionUseCase,
    private val getPreview: GetCatalogVersionPreviewUseCase,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val programId: String = checkNotNull(savedStateHandle[CatalogPickerRoute.ARG_PROGRAM_ID])

    /** Selección: país, universidad, facultad (`null` = todas) y carrera, con su nombre. */
    private data class Selection(
        val country: CatalogChoice? = null,
        val university: CatalogChoice? = null,
        /** Se eligió (o se saltó por no haber facultades); su id `null` = todas. */
        val faculty: CatalogChoice? = null,
        val program: CatalogChoice? = null,
        /** La universidad no tiene facultades en el catálogo: el paso se saltó solo. */
        val facultySkipped: Boolean = false,
    ) {
        val step: CatalogStep
            get() = when {
                country == null -> CatalogStep.COUNTRY
                university == null -> CatalogStep.UNIVERSITY
                faculty == null -> CatalogStep.FACULTY
                program == null -> CatalogStep.PROGRAM
                else -> CatalogStep.VERSION
            }

        val path: List<CatalogChoice>
            get() = listOfNotNull(country, university, faculty?.takeIf { it.id != null }, program)
    }

    private val selection = MutableStateFlow(restore())
    private val query = MutableStateFlow(savedStateHandle.get<String>(KEY_QUERY).orEmpty())
    private val reloads = MutableStateFlow(0)

    /** Versión que se está revisando (sobrevive a la recreación del proceso); `null` = ninguna. */
    private val reviewing = MutableStateFlow(
        savedStateHandle.get<ArrayList<String>>(KEY_REVIEW)?.let { PendingAdoption(it[0], it[1], it[2]) },
    )

    val preview: StateFlow<CatalogPreviewUiState?> = combine(reviewing, reloads) { target, _ -> target }
        .flatMapLatest { target ->
            if (target == null) {
                flowOf<CatalogPreviewUiState?>(null)
            } else {
                flow<CatalogPreviewUiState?> {
                    emit(CatalogPreviewUiState.Loading)
                    val result: CatalogPreviewUiState = try {
                        getPreview(target.versionId)?.let { CatalogPreviewUiState.Content(target, it) } ?: CatalogPreviewUiState.Unavailable
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        CatalogPreviewUiState.Error
                    }
                    emit(result)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _actions = MutableStateFlow(CatalogActionState())
    val actions: StateFlow<CatalogActionState> = _actions.asStateFlow()

    val uiState: StateFlow<CatalogPickerUiState> = combine(selection, reloads) { s, _ -> s }
        .flatMapLatest { s ->
            options(s)
                .combine(query) { all, q ->
                    CatalogPickerUiState.Content(s.step, s.path, q, all.filter { it.matches(q) }, hasOptions = all.isNotEmpty()) as CatalogPickerUiState
                }
                .onStart { emit(CatalogPickerUiState.Loading) }
                .catch { emit(CatalogPickerUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogPickerUiState.Loading)

    private fun options(s: Selection): Flow<List<CatalogOptionUi>> = when (s.step) {
        CatalogStep.COUNTRY -> browse.countries().map { list -> list.map { CatalogOptionUi(it.id, it.name) } }
        CatalogStep.UNIVERSITY -> browse.universities(s.country!!.id!!).map { list -> list.map { CatalogOptionUi(it.id, it.name, it.shortName) } }
        // «Todas» va primero: una carrera puede no tener facultad en el catálogo.
        CatalogStep.FACULTY -> browse.faculties(s.university!!.id!!).map { list -> listOf(CatalogOptionUi(null, "")) + list.map { CatalogOptionUi(it.id, it.name) } }
        CatalogStep.PROGRAM -> browse.programs(s.university!!.id!!, s.faculty!!.id).map { list -> list.map { CatalogOptionUi(it.id, it.name, it.degreeTitle) } }
        CatalogStep.VERSION -> browse.versions(s.program!!.id!!).map { list ->
            list.map { CatalogOptionUi(it.version.id, it.curriculum.name, it.version.effectiveFrom?.year?.toString(), it.version.versionLabel) }
        }
    }

    fun retry() {
        reloads.value++
    }

    fun onQueryChange(text: String) {
        query.value = text
        savedStateHandle[KEY_QUERY] = text
    }

    /** Elige [option] en el paso actual. En el de versión, pide confirmación. */
    fun onSelect(option: CatalogOptionUi) {
        val current = uiState.value as? CatalogPickerUiState.Content ?: return
        if (current.step == CatalogStep.VERSION) {
            val id = option.id ?: return
            _actions.value = CatalogActionState(pending = PendingAdoption(id, option.name, option.label.orEmpty()))
            return
        }
        val choice = CatalogChoice(option.id, option.name)
        update {
            when (current.step) {
                CatalogStep.COUNTRY -> it.copy(country = choice)
                CatalogStep.UNIVERSITY -> it.copy(university = choice)
                CatalogStep.FACULTY -> it.copy(faculty = choice)
                CatalogStep.PROGRAM -> it.copy(program = choice)
                CatalogStep.VERSION -> it
            }
        }
        // Sin facultades en el catálogo, el paso se salta (todas).
        if (current.step == CatalogStep.UNIVERSITY) skipFacultiesIfNone(choice.id!!)
    }

    /** Abre la vista de solo lectura de [option] (una versión). No asocia ni modifica nada. */
    fun onReview(option: CatalogOptionUi) {
        val id = option.id ?: return
        val target = PendingAdoption(id, option.name, option.label.orEmpty())
        reviewing.value = target
        savedStateHandle[KEY_REVIEW] = arrayListOf(target.versionId, target.curriculumName, target.versionLabel)
    }

    fun onCloseReview() {
        reviewing.value = null
        savedStateHandle[KEY_REVIEW] = null
    }

    /** Desde la revisión: pide confirmar el uso de esa versión, igual que desde la lista. */
    fun onUseReviewed() {
        val target = reviewing.value ?: return
        _actions.value = CatalogActionState(pending = target)
    }

    private fun skipFacultiesIfNone(universityId: String) {
        viewModelScope.launch {
            val none = try {
                browse.faculties(universityId).first().isEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            if (none && selection.value.university?.id == universityId && selection.value.faculty == null) {
                update { it.copy(faculty = CatalogChoice(null, ""), facultySkipped = true) }
            }
        }
    }

    /** Vuelve al paso anterior; `false` si ya está en el primero (la pantalla se cierra). */
    fun onBack(): Boolean {
        if (reviewing.value != null) {
            onCloseReview()
            return true
        }
        val s = selection.value
        val previous = when {
            s.program != null -> s.copy(program = null)
            // Si la facultad se saltó sola, se vuelve a elegir la universidad.
            s.faculty != null && s.facultySkipped -> s.copy(faculty = null, facultySkipped = false, university = null)
            s.faculty != null -> s.copy(faculty = null)
            s.university != null -> s.copy(university = null)
            s.country != null -> s.copy(country = null)
            else -> return false
        }
        update { previous }
        return true
    }

    fun onDismissConfirm() = _actions.update { it.copy(pending = null) }

    fun onConfirm() {
        val pending = _actions.value.pending ?: return
        if (_actions.value.isAdopting) return
        _actions.value = CatalogActionState(pending = pending, isAdopting = true)
        viewModelScope.launch {
            val result = try {
                adoptVersion(programId, pending.versionId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _actions.value = when (result) {
                is AdoptionResult.Success -> CatalogActionState(adopted = true)
                AdoptionResult.VersionWithdrawn -> CatalogActionState(withdrawn = true)
                else -> CatalogActionState(adoptFailed = true)
            }
        }
    }

    private fun update(transform: (Selection) -> Selection) {
        val next = transform(selection.value)
        selection.value = next
        query.value = ""
        savedStateHandle[KEY_QUERY] = ""
        save(next)
    }

    private fun save(s: Selection) {
        listOf(KEY_COUNTRY to s.country, KEY_UNIVERSITY to s.university, KEY_FACULTY to s.faculty, KEY_PROGRAM to s.program).forEach { (key, choice) ->
            // Facultad «todas»: id vacío, para distinguirla de «sin elegir».
            savedStateHandle[key] = choice?.let { arrayListOf(it.id.orEmpty(), it.name) }
        }
        savedStateHandle[KEY_FACULTY_SKIPPED] = s.facultySkipped
    }

    private fun restore(): Selection {
        fun read(key: String): CatalogChoice? = savedStateHandle.get<ArrayList<String>>(key)?.let { CatalogChoice(it[0].ifEmpty { null }, it[1]) }
        return Selection(read(KEY_COUNTRY), read(KEY_UNIVERSITY), read(KEY_FACULTY), read(KEY_PROGRAM), savedStateHandle.get<Boolean>(KEY_FACULTY_SKIPPED) == true)
    }

    private companion object {
        const val KEY_COUNTRY = "catalog_country"
        const val KEY_UNIVERSITY = "catalog_university"
        const val KEY_FACULTY = "catalog_faculty"
        const val KEY_PROGRAM = "catalog_program"
        const val KEY_REVIEW = "catalog_review"
        const val KEY_QUERY = "catalog_query"
        const val KEY_FACULTY_SKIPPED = "catalog_faculty_skipped"
    }
}

/** Sin tildes ni mayúsculas: «matematica» encuentra «Matemática». La opción «todas» siempre se ve. */
internal fun CatalogOptionUi.matches(query: String): Boolean {
    if (query.isBlank() || id == null) return true
    val needle = query.plain()
    return name.plain().contains(needle) || detail?.plain()?.contains(needle) == true || label?.plain()?.contains(needle) == true
}

private fun String.plain(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "").lowercase().trim()
