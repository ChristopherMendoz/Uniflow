package com.uniflow.app.testing

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.data.catalog.CatalogFixtures
import com.uniflow.app.data.catalog.CatalogInstaller
import com.uniflow.app.data.local.RoomTransactionRunner
import com.uniflow.app.data.repository.LocalCatalogRepository
import com.uniflow.app.domain.usecase.catalog.AdoptCatalogVersionUseCase
import com.uniflow.app.domain.usecase.catalog.BrowseCatalogUseCase
import com.uniflow.app.domain.usecase.catalog.GetCatalogVersionPreviewUseCase
import com.uniflow.app.domain.usecase.catalog.ObserveCatalogAvailabilityUseCase
import com.uniflow.app.data.repository.LocalAcademicPeriodRepository
import com.uniflow.app.data.repository.LocalAcademicRecordRepository
import com.uniflow.app.data.repository.LocalCreditTransferRepository
import com.uniflow.app.domain.usecase.transfer.DeleteCreditTransferUseCase
import com.uniflow.app.domain.usecase.transfer.ObserveCreditTransferUseCase
import com.uniflow.app.domain.usecase.transfer.RegisterCreditTransferUseCase
import com.uniflow.app.domain.usecase.transfer.UpdateCreditTransferUseCase
import com.uniflow.app.data.repository.LocalPlannedCourseRepository
import com.uniflow.app.data.repository.LocalScheduleRepository
import com.uniflow.app.data.repository.LocalOrganizationRepository
import com.uniflow.app.data.repository.LocalImportRepository
import com.uniflow.app.domain.usecase.importing.CancelImportUseCase
import com.uniflow.app.domain.usecase.importing.CompleteExtractionUseCase
import com.uniflow.app.domain.usecase.importing.DiscardImportUseCase
import com.uniflow.app.domain.usecase.importing.FailImportUseCase
import com.uniflow.app.domain.usecase.importing.GetImportReviewUseCase
import com.uniflow.app.domain.usecase.importing.ObserveImportsUseCase
import com.uniflow.app.domain.usecase.importing.ConfirmImportUseCase
import com.uniflow.app.domain.usecase.importing.DiscardImportReviewUseCase
import com.uniflow.app.domain.usecase.importing.StartImportReviewUseCase
import com.uniflow.app.domain.usecase.importing.SaveImportDraftUseCase
import com.uniflow.app.domain.usecase.importing.StartImportUseCase
import com.uniflow.app.domain.usecase.organization.DeleteExamUseCase
import com.uniflow.app.domain.usecase.organization.DeleteTaskUseCase
import com.uniflow.app.domain.usecase.organization.GetExamUseCase
import com.uniflow.app.domain.usecase.organization.GetOrganizationSubjectsUseCase
import com.uniflow.app.domain.usecase.organization.GetTaskUseCase
import com.uniflow.app.domain.usecase.organization.ObserveOrganizationUseCase
import com.uniflow.app.domain.usecase.organization.SaveExamUseCase
import com.uniflow.app.domain.usecase.organization.SaveTaskUseCase
import com.uniflow.app.domain.usecase.organization.SetTaskDoneUseCase
import com.uniflow.app.domain.usecase.dashboard.ObserveDashboardUseCase
import com.uniflow.app.domain.usecase.organization.GetReminderNoticeUseCase
import com.uniflow.app.domain.usecase.organization.ObserveRemindersEnabledUseCase
import com.uniflow.app.domain.usecase.organization.ReminderSync
import com.uniflow.app.domain.usecase.organization.SetRemindersEnabledUseCase
import com.uniflow.app.domain.usecase.schedule.CountScheduleBlocksInPeriodUseCase
import com.uniflow.app.domain.usecase.schedule.DeleteScheduleBlockUseCase
import com.uniflow.app.domain.usecase.schedule.GetScheduleBlockFormUseCase
import com.uniflow.app.domain.usecase.schedule.ObserveScheduleUseCase
import com.uniflow.app.domain.usecase.schedule.SaveScheduleBlockUseCase
import com.uniflow.app.domain.usecase.schedule.SetScheduleStatusUseCase
import com.uniflow.app.domain.usecase.eligibility.ObserveEligibilityUseCase
import com.uniflow.app.domain.usecase.planning.CountPlannedInPeriodUseCase
import com.uniflow.app.domain.usecase.planning.ObservePlanningUseCase
import com.uniflow.app.domain.usecase.planning.PlanSubjectsUseCase
import com.uniflow.app.domain.usecase.planning.RemovePlannedCourseUseCase
import com.uniflow.app.domain.usecase.planning.SetMaxLoadUseCase
import com.uniflow.app.data.repository.LocalCurriculumRepository
import com.uniflow.app.data.repository.LocalRequirementRepository
import com.uniflow.app.data.repository.LocalStudentCurriculumRepository
import com.uniflow.app.data.repository.LocalStudentProfileRepository
import com.uniflow.app.data.repository.LocalStudentProgramRepository
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.domain.repository.AcademicPeriodRepository
import com.uniflow.app.domain.repository.StudentCurriculumRepository
import com.uniflow.app.domain.usecase.period.CreateAcademicPeriodUseCase
import com.uniflow.app.domain.usecase.period.DeleteAcademicPeriodUseCase
import com.uniflow.app.domain.usecase.period.GetAcademicPeriodUseCase
import com.uniflow.app.domain.usecase.period.ObserveAcademicPeriodsUseCase
import com.uniflow.app.domain.usecase.period.SetAcademicPeriodStatusUseCase
import com.uniflow.app.domain.usecase.period.UpdateAcademicPeriodUseCase
import com.uniflow.app.domain.usecase.record.DeleteLastAttemptUseCase
import com.uniflow.app.domain.usecase.record.GetAttemptContextUseCase
import com.uniflow.app.domain.usecase.period.ObserveProgramAcademicPeriodsUseCase
import com.uniflow.app.domain.usecase.record.ObserveAcademicHistoryUseCase
import com.uniflow.app.domain.usecase.record.ObserveAcademicRecordsUseCase
import com.uniflow.app.domain.usecase.record.RegisterAttemptUseCase
import com.uniflow.app.domain.usecase.record.RegisterAttemptsInBulkUseCase
import com.uniflow.app.domain.usecase.record.UpdateAttemptUseCase
import com.uniflow.app.domain.usecase.curriculum.AddCurriculumPeriodUseCase
import com.uniflow.app.domain.usecase.curriculum.AddSubjectEquivalenceUseCase
import com.uniflow.app.domain.usecase.curriculum.DeleteRequirementGroupUseCase
import com.uniflow.app.domain.usecase.curriculum.ObserveSubjectRequirementsUseCase
import com.uniflow.app.domain.usecase.curriculum.RemoveSubjectEquivalenceUseCase
import com.uniflow.app.domain.usecase.curriculum.UpdateRequirementGroupUseCase
import com.uniflow.app.domain.usecase.curriculum.AddRequirementGroupUseCase
import com.uniflow.app.domain.usecase.curriculum.AddSubjectToCurriculumUseCase
import com.uniflow.app.domain.usecase.curriculum.AdoptCurriculumVersionUseCase
import com.uniflow.app.domain.usecase.curriculum.ConditionInput
import com.uniflow.app.domain.usecase.curriculum.CreateAndAdoptEmptyCustomCurriculumUseCase
import com.uniflow.app.domain.usecase.curriculum.CreateCustomCurriculumUseCase
import com.uniflow.app.domain.usecase.curriculum.CurriculumResult
import com.uniflow.app.domain.usecase.curriculum.DeleteCurriculumPeriodUseCase
import com.uniflow.app.domain.usecase.curriculum.DeleteCurriculumSubjectUseCase
import com.uniflow.app.domain.usecase.curriculum.GetCurriculumSubjectDetailUseCase
import com.uniflow.app.domain.usecase.curriculum.MoveCurriculumSubjectUseCase
import com.uniflow.app.domain.usecase.curriculum.ReorderCurriculumPeriodsUseCase
import com.uniflow.app.domain.usecase.curriculum.ReorderCurriculumSubjectsUseCase
import com.uniflow.app.domain.usecase.curriculum.UpdateCurriculumPeriodUseCase
import com.uniflow.app.domain.usecase.curriculum.UpdateCurriculumSubjectUseCase
import com.uniflow.app.domain.usecase.curriculum.ObserveCurriculumPlanUseCase
import com.uniflow.app.domain.usecase.curriculum.RequirementResult
import com.uniflow.app.domain.usecase.curriculum.SaveCurriculumSubjectEditUseCase
import com.uniflow.app.domain.usecase.curriculum.SubjectInput
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import kotlinx.coroutines.Dispatchers
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * Entorno de pruebas del plan curricular: Room en memoria (Robolectric) con repositorios y casos
 * de uso reales, y preferencias falsas para el programa actual.
 */
internal class CurriculumTestEnvironment(
    /** Base en archivo (`uniflow.db`) en lugar de en memoria: para el respaldo (#52, #53). */
    fileDatabase: Boolean = false,
    /** Permite sustituir el repositorio de períodos académicos (p. ej. para simular un borrado bloqueado). */
    wrapPeriods: (AcademicPeriodRepository) -> AcademicPeriodRepository = { it },
    /** Permite sustituir el repositorio de asociaciones (p. ej. para simular fallos). Último: admite lambda final. */
    wrapAssociations: (StudentCurriculumRepository) -> StudentCurriculumRepository = { it },
) {
    val database: AppDatabase = if (fileDatabase) {
        Room.databaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java, AppDatabase.NAME).build()
    } else {
        Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java,
        ).build()
    }

    private val io = Dispatchers.Unconfined
    private var nextId = 0
    val ids = { "id-${++nextId}" }
    val now: Instant = Instant.parse("2026-11-24T12:00:00Z")
    val clock: Clock = Clock.fixed(now, ZoneOffset.UTC)

    val preferences = FakeUserPreferencesRepository()
    val profiles = LocalStudentProfileRepository(database.studentProfileDao(), io)
    val programs = LocalStudentProgramRepository(database.studentProgramDao(), io)
    val curricula = LocalCurriculumRepository(database.curriculumDao(), io)
    val requirements = LocalRequirementRepository(database.requirementDao(), io)
    val associations: StudentCurriculumRepository = wrapAssociations(LocalStudentCurriculumRepository(database.studentCurriculumDao(), io))

    val observeActiveProgram = ObserveActiveProgramUseCase(profiles, programs, preferences)
    val createCurriculum = CreateCustomCurriculumUseCase(profiles, programs, curricula, ids, clock)
    val adopt = AdoptCurriculumVersionUseCase(profiles, programs, curricula, associations, ids, clock)
    val createAndAdopt = CreateAndAdoptEmptyCustomCurriculumUseCase(createCurriculum, adopt, RoomTransactionRunner(database))
    val addPeriod = AddCurriculumPeriodUseCase(curricula, ids)
    val addSubject = AddSubjectToCurriculumUseCase(curricula, ids)
    val addRequirement = AddRequirementGroupUseCase(curricula, requirements, ids)
    val reorderPeriods = ReorderCurriculumPeriodsUseCase(curricula)
    val deletePeriod = DeleteCurriculumPeriodUseCase(curricula)
    val reorderSubjects = ReorderCurriculumSubjectsUseCase(curricula)
    val deleteSubject = DeleteCurriculumSubjectUseCase(curricula, requirements)
    val updatePeriod = UpdateCurriculumPeriodUseCase(curricula)
    val updateSubject = UpdateCurriculumSubjectUseCase(curricula)
    val moveSubject = MoveCurriculumSubjectUseCase(curricula)
    val saveSubjectEdit = SaveCurriculumSubjectEditUseCase(updateSubject, moveSubject, RoomTransactionRunner(database))
    val updateRequirement = UpdateRequirementGroupUseCase(curricula, requirements, ids)
    val deleteRequirement = DeleteRequirementGroupUseCase(curricula, requirements)
    val addEquivalence = AddSubjectEquivalenceUseCase(curricula, requirements, ids)
    val removeEquivalence = RemoveSubjectEquivalenceUseCase(curricula, requirements)
    val records = LocalAcademicRecordRepository(database.academicRecordDao(), io)
    val transfers = LocalCreditTransferRepository(database.creditTransferDao(), io)
    val observePlan = ObserveCurriculumPlanUseCase(observeActiveProgram, associations, curricula, requirements, records, transfers)
    val observeSubjectRequirements by lazy { ObserveSubjectRequirementsUseCase(observePlan, requirements) }
    val subjectDetail = GetCurriculumSubjectDetailUseCase(observeActiveProgram, associations, curricula, requirements)

    // Períodos académicos reales (#24)
    val periods: AcademicPeriodRepository = wrapPeriods(LocalAcademicPeriodRepository(database.academicPeriodDao(), io))
    val createAcademicPeriod = CreateAcademicPeriodUseCase(profiles, programs, periods, ids, clock)
    val updateAcademicPeriod = UpdateAcademicPeriodUseCase(periods, clock)
    val setAcademicPeriodStatus = SetAcademicPeriodStatusUseCase(periods, clock)
    val deleteAcademicPeriod = DeleteAcademicPeriodUseCase(periods)
    val getAcademicPeriod = GetAcademicPeriodUseCase(periods)
    val observeAcademicPeriods = ObserveAcademicPeriodsUseCase(observeActiveProgram, periods)

    // Registro académico e intentos (#25)
    val registerAttempt = RegisterAttemptUseCase(profiles, programs, curricula, periods, records, transfers, RoomTransactionRunner(database), ids, clock)
    val updateAttempt = UpdateAttemptUseCase(curricula, periods, records, RoomTransactionRunner(database), clock)
    val deleteLastAttempt = DeleteLastAttemptUseCase(records, RoomTransactionRunner(database), clock)
    val observeAcademicHistory = ObserveAcademicHistoryUseCase(records)
    val observeAcademicRecords = ObserveAcademicRecordsUseCase(records)
    val getAttemptContext = GetAttemptContextUseCase(programs, curricula, associations, periods, records, requirements, transfers)
    val registerAttemptsInBulk = RegisterAttemptsInBulkUseCase(periods, registerAttempt, RoomTransactionRunner(database))
    val observeProgramPeriods = ObserveProgramAcademicPeriodsUseCase(periods)

    // Planificación (#33)
    val planned = LocalPlannedCourseRepository(database.plannedCourseDao(), io)
    val removePlanned = RemovePlannedCourseUseCase(planned)
    val countPlannedInPeriod = CountPlannedInPeriodUseCase(planned)
    val observeEligibility = ObserveEligibilityUseCase(observePlan, records, requirements)
    val observePlanning = ObservePlanningUseCase(observeEligibility, periods, planned)
    val planSubjects = PlanSubjectsUseCase(observePlanning, planned, RoomTransactionRunner(database), ids, clock)
    val setMaxLoad = SetMaxLoadUseCase(programs, clock)

    // Convalidaciones (#27)
    val registerTransfer = RegisterCreditTransferUseCase(programs, curricula, records, transfers, RoomTransactionRunner(database), ids, clock)
    val updateTransfer = UpdateCreditTransferUseCase(transfers, clock)
    val deleteTransfer = DeleteCreditTransferUseCase(transfers)
    val observeTransfer = ObserveCreditTransferUseCase(transfers)

    // Horarios (#37, #38)
    val schedules = LocalScheduleRepository(database.scheduleDao(), io)
    val observeSchedule = ObserveScheduleUseCase(observePlan, periods, schedules)
    val getScheduleBlockForm = GetScheduleBlockFormUseCase(observePlan, periods, schedules, records, planned)
    val saveScheduleBlock = SaveScheduleBlockUseCase(observePlan, periods, schedules, RoomTransactionRunner(database), ids, clock)
    val deleteScheduleBlock = DeleteScheduleBlockUseCase(schedules)
    val setScheduleStatus = SetScheduleStatusUseCase(periods, schedules, RoomTransactionRunner(database), ids, clock)
    val countScheduleBlocks = CountScheduleBlocksInPeriodUseCase(schedules)

    // Tareas y exámenes (#39, #40). Hoy = 2026-11-24, 12:00 (UTC).
    val organization = LocalOrganizationRepository(database.organizationDao(), io)
    val observeOrganization = ObserveOrganizationUseCase(observePlan, organization, clock, ZoneOffset.UTC)
    val getOrganizationSubjects = GetOrganizationSubjectsUseCase(observePlan)
    val getTask = GetTaskUseCase(organization)
    val getExam = GetExamUseCase(organization)
    // Recordatorios (#41): planificador en memoria.
    val reminderScheduler = FakeReminderScheduler()
    val reminderSync = ReminderSync(reminderScheduler, organization, preferences, clock, ZoneOffset.UTC)
    val getReminderNotice = GetReminderNoticeUseCase(organization, preferences)
    val setRemindersEnabled = SetRemindersEnabledUseCase(preferences, reminderSync)
    val observeRemindersEnabled = ObserveRemindersEnabledUseCase(preferences)
    val saveTask = SaveTaskUseCase(observePlan, organization, reminderSync, ids, clock)
    val setTaskDone = SetTaskDoneUseCase(organization, reminderSync, clock)
    val deleteTask = DeleteTaskUseCase(organization, reminderSync)
    val saveExam = SaveExamUseCase(observePlan, organization, reminderSync, ids, clock)
    val deleteExam = DeleteExamUseCase(organization, reminderSync)

    // Panel principal (#42)
    val observeDashboard by lazy { ObserveDashboardUseCase(observeOrganization, observeSchedule) }

    // Importación (#44)
    val imports = LocalImportRepository(database.importDao(), io)
    val startImport = StartImportUseCase(programs, imports, RoomTransactionRunner(database), ids, clock)
    val completeExtraction = CompleteExtractionUseCase(imports, RoomTransactionRunner(database), ids, clock)
    val failImport = FailImportUseCase(imports, clock)
    val cancelImport = CancelImportUseCase(imports, clock)
    val getImportReview = GetImportReviewUseCase(imports)
    val saveImportDraft = SaveImportDraftUseCase(getImportReview, imports, clock)
    val discardImport = DiscardImportUseCase(imports)
    val observeImports = ObserveImportsUseCase(imports)
    val startImportReview = StartImportReviewUseCase(startImport, completeExtraction, failImport)
    val discardImportReview = DiscardImportReviewUseCase(imports, discardImport)
    val confirmImport = ConfirmImportUseCase(getImportReview, imports, createCurriculum, addPeriod, addSubject, addRequirement, adopt, RoomTransactionRunner(database), clock)

    suspend fun createProfileAndProgram(programId: String = "prog", name: String = "Ingeniería de Sistemas") {
        if (profiles.getProfile() == null) profiles.createProfile(StudentProfile("perfil", "Ana", now, now))
        programs.createProgram(StudentProgram(programId, "perfil", name, StudyMode.SATURDAY, null, ProgramStatus.ACTIVE, null, null, now, now))
    }

    suspend fun selectProgram(programId: String) = preferences.setActiveProgramId(programId)

    /** Crea y adopta un pensum vacío y devuelve el ID de su versión. */
    suspend fun adoptEmptyCurriculum(programId: String = "prog"): String =
        (createAndAdopt(programId, "Pensum", "Personal") as CurriculumResult.Success).value.curriculumVersionId

    suspend fun period(versionId: String, name: String): String =
        (addPeriod(versionId, name, PeriodType.SEMESTER) as CurriculumResult.Success).value.id

    suspend fun subject(versionId: String, periodId: String?, name: String, code: String? = null): String =
        (addSubject(versionId, periodId, SubjectInput(name, code)) as CurriculumResult.Success).value.placement.id

    suspend fun requirement(target: String, vararg required: Pair<String, RequirementKind>) {
        check(addRequirement(target, required.map { ConditionInput(it.first, it.second) }) is RequirementResult.Success)
    }

    // ---- Catálogo (#22) ----
    val catalog = LocalCatalogRepository(database.catalogDao(), io)
    val catalogAvailability = ObserveCatalogAvailabilityUseCase(catalog)
    val browseCatalog = BrowseCatalogUseCase(catalog, curricula)
    val adoptCatalogVersion = AdoptCatalogVersionUseCase(curricula, adopt)
    val catalogPreview = GetCatalogVersionPreviewUseCase(curricula, requirements)

    /** Instala el catálogo **ficticio** de pruebas ([CatalogFixtures]). */
    suspend fun installTestCatalog() = CatalogInstaller(CatalogFixtures.source(), database.catalogImportDao(), RoomTransactionRunner(database), clock).installBundled()

    fun close() = database.close()
}
