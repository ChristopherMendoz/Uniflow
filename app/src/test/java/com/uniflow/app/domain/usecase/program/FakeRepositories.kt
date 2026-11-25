package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal class FakeStudentProfileRepository(profile: StudentProfile? = null) : StudentProfileRepository {
    val profile = MutableStateFlow(profile)
    override fun observeProfile(): Flow<StudentProfile?> = profile
    override suspend fun getProfile(): StudentProfile? = profile.value
    override suspend fun createProfile(profile: StudentProfile) {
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

    override fun observePrograms(studentId: String, status: ProgramStatus): Flow<List<StudentProgram>> =
        programs.map { all ->
            all.values.filter { it.studentId == studentId && it.status == status }.sortedBy { it.createdAt }
        }

    override suspend fun getProgram(id: String): StudentProgram? = programs.value[id]

    override suspend fun createProgram(program: StudentProgram) {
        check(program.id !in programs.value) { "id duplicado" }
        programs.value = programs.value + (program.id to program)
    }

    override suspend fun updateProgram(program: StudentProgram): Boolean {
        if (program.id !in programs.value) return false
        programs.value = programs.value + (program.id to program)
        return true
    }
}
