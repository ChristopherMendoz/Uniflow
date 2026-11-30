package com.uniflow.app.feature.settings

import com.uniflow.app.domain.model.BackupExportResult
import com.uniflow.app.domain.model.BackupInspection
import com.uniflow.app.domain.model.BackupProblem
import com.uniflow.app.domain.model.BackupStatus
import com.uniflow.app.domain.model.BackupSummary
import com.uniflow.app.domain.model.RestoreOutcome
import com.uniflow.app.domain.repository.BackupRepository
import com.uniflow.app.domain.usecase.backup.CancelRestoreUseCase
import com.uniflow.app.domain.usecase.backup.ConfirmRestoreUseCase
import com.uniflow.app.domain.usecase.backup.ExportBackupUseCase
import com.uniflow.app.domain.usecase.backup.InspectBackupUseCase
import com.uniflow.app.domain.usecase.backup.ObserveBackupStatusUseCase
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** Contraseña del respaldo en Ajustes (#54), con un repositorio falso. */
class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeRepository : BackupRepository {
        var exportedWith: String? = "sin llamar"
        val inspectedWith = mutableListOf<String?>()
        var correct = "contraseña"

        override fun observeStatus(): Flow<BackupStatus> = flowOf(BackupStatus())
        override suspend fun export(destinationUri: String, password: CharArray?): BackupExportResult {
            exportedWith = password?.concatToString()
            return BackupExportResult.Success(Instant.EPOCH)
        }
        override suspend fun inspect(sourceUri: String, password: CharArray?): BackupInspection {
            inspectedWith += password?.concatToString()
            return when (password?.concatToString()) {
                null -> BackupInspection.NeedsPassword
                correct -> BackupInspection.Ready(BackupSummary(null, null, 20, 1, 0, 0))
                else -> BackupInspection.Invalid(BackupProblem.WRONG_PASSWORD)
            }
        }
        override suspend fun inspectUndo(): BackupInspection = BackupInspection.Invalid(BackupProblem.NOT_A_BACKUP)
        override suspend fun confirmRestore(): Boolean = false
        override suspend fun cancelRestore() = Unit
        override suspend fun consumeOutcome(): RestoreOutcome? = null
    }

    private val repository = FakeRepository()

    private fun viewModel() = mainDispatcherRule.track(
        SettingsViewModel(
            ObserveBackupStatusUseCase(repository),
            ExportBackupUseCase(repository),
            InspectBackupUseCase(repository),
            ConfirmRestoreUseCase(repository, { }),
            CancelRestoreUseCase(repository),
        ),
    )

    @Test
    fun exportar_conContrasena_laPasaYLaBorraDeLaMemoria() = runTest {
        val vm = viewModel()
        vm.onExport()
        assertTrue(vm.actions.value.exportOptions)
        vm.onExportOptionsChosen("corta".toCharArray())
        assertTrue("Una contraseña corta no continúa", vm.actions.value.exportOptions)

        val password = "contraseña larga".toCharArray()
        vm.onExportOptionsChosen(password)
        assertTrue(vm.actions.value.pickExportDestination)
        vm.onExportDestinationRequested()
        vm.onExportDestination("content://destino")
        assertEquals("contraseña larga", repository.exportedWith)
        assertTrue("Se borra de la memoria", password.all { it == ' ' })
        assertTrue(vm.actions.value.message is SettingsMessage.Exported)
    }

    @Test
    fun exportar_sinContrasena_oCancelando() = runTest {
        val vm = viewModel()
        vm.onExport()
        vm.onExportOptionsChosen(null)
        vm.onExportDestination("content://destino")
        assertNull(repository.exportedWith)

        repository.exportedWith = "sin llamar"
        vm.onExportOptionsChosen("contraseña larga".toCharArray())
        vm.onExportDestination(null)
        assertEquals("Si se cancela el destino no se exporta", "sin llamar", repository.exportedWith)
    }

    @Test
    fun restaurarCifrado_pideLaContrasena_yAvisaSiEsIncorrecta() = runTest {
        val vm = viewModel()
        vm.onRestoreSource("content://respaldo")
        assertEquals(PasswordPrompt("content://respaldo"), vm.actions.value.passwordPrompt)

        vm.onRestorePassword("otra".toCharArray())
        assertEquals(PasswordPrompt("content://respaldo", wrong = true), vm.actions.value.passwordPrompt)
        assertNull(vm.actions.value.message)

        vm.onRestorePassword("contraseña".toCharArray())
        assertNull(vm.actions.value.passwordPrompt)
        assertFalse(vm.actions.value.pendingRestore!!.isUndo)
        assertEquals(listOf(null, "otra", "contraseña"), repository.inspectedWith)
    }
}
