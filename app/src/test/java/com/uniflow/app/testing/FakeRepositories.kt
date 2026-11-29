package com.uniflow.app.testing

import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.UserPreferences
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import com.uniflow.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import com.uniflow.app.domain.common.ReminderTarget
import com.uniflow.app.domain.common.ReminderScheduler

internal class FakeStudentProfileRepository(profile: StudentProfile? = null) : StudentProfileRepository {
    val profile = MutableStateFlow(profile)
    var createCalls = 0

    /** Si no es nulo, las operaciones lanzan este error (simula un fallo de almacenamiento). */
    var failure: Throwable? = null

    override fun observeProfile(): Flow<StudentProfile?> = flow {
        failure?.let { throw it }
        emitAll(profile)
    }
    override suspend fun getProfile(): StudentProfile? {
        failure?.let { throw it }
        return profile.value
    }
    override suspend fun createProfile(profile: StudentProfile) {
        failure?.let { throw it }
        // Como Room con OnConflictStrategy.ABORT: nunca sobrescribe.
        check(this.profile.value == null) { "ya existe un perfil" }
        createCalls++
        this.profile.value = profile
    }
    override suspend fun updateProfile(profile: StudentProfile): Boolean {
        if (this.profile.value?.id != profile.id) return false
        this.profile.value = profile
        return true
    }
}

internal class FakeStudentProgramRepository : StudentProgramRepository {
    val programs = MutableStateFlow<Map<String, StudentProgram>>(emptyMap())

    /** Si no es nulo, las operaciones lanzan este error (simula un fallo de almacenamiento). */
    var failure: Throwable? = null

    override fun observePrograms(studentId: String, status: ProgramStatus): Flow<List<StudentProgram>> = flow {
        failure?.let { throw it }
        emitAll(
            programs.map { all ->
                all.values.filter { it.studentId == studentId && it.status == status }.sortedBy { it.createdAt }
            },
        )
    }

    override suspend fun getProgram(id: String): StudentProgram? {
        failure?.let { throw it }
        return programs.value[id]
    }

    override suspend fun createProgram(program: StudentProgram) {
        failure?.let { throw it }
        check(program.id !in programs.value) { "id duplicado" }
        programs.value = programs.value + (program.id to program)
    }

    override suspend fun updateProgram(program: StudentProgram): Boolean {
        failure?.let { throw it }
        if (program.id !in programs.value) return false
        programs.value = programs.value + (program.id to program)
        return true
    }
}

internal class FakeUserPreferencesRepository(initial: UserPreferences = UserPreferences.DEFAULT) : UserPreferencesRepository {
    val state = MutableStateFlow(initial)

    /** Si no es nulo, las escrituras lanzan este error. */
    var writeFailure: Throwable? = null

    override val preferences: Flow<UserPreferences> = state

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        writeFailure?.let { throw it }
        state.value = state.value.copy(onboardingCompleted = completed)
    }

    override suspend fun setActiveProgramId(programId: String?) {
        writeFailure?.let { throw it }
        state.value = state.value.copy(activeProgramId = programId)
    }

    override suspend fun setRemindersEnabled(enabled: Boolean) {
        writeFailure?.let { throw it }
        state.value = state.value.copy(remindersEnabled = enabled)
    }
}

/** Planificador de recordatorios en memoria: registra qué está programado y para cuándo. */
internal class FakeReminderScheduler : ReminderScheduler {
    val scheduled = mutableMapOf<ReminderTarget, Instant>()
    var cancelAllCount = 0

    override fun schedule(target: ReminderTarget, at: Instant) {
        scheduled[target] = at
    }

    override fun cancel(target: ReminderTarget) {
        scheduled.remove(target)
    }

    override fun cancelAll() {
        cancelAllCount++
        scheduled.clear()
    }
}
