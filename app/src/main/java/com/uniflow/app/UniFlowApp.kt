package com.uniflow.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.navigation.UniFlowNavHost
import com.uniflow.app.feature.home.navigation.HomeRoute
import com.uniflow.app.feature.onboarding.navigation.OnboardingRoute
import com.uniflow.app.feature.settings.RestoreOutcomeDialog

/** Raíz de la interfaz: espera a conocer el destino inicial y monta el grafo de navegación. */
@Composable
fun UniFlowApp(
    modifier: Modifier = Modifier,
    viewModel: UniFlowAppViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Surface(modifier = modifier) {
        when (val current = state) {
            AppStartState.Loading -> LoadingState()
            AppStartState.Error -> ErrorState(
                title = stringResource(R.string.startup_error_title),
                message = stringResource(R.string.startup_error_message),
                onRetry = viewModel::retry,
            )
            is AppStartState.Ready -> {
                UniFlowNavHost(
                    startDestination = when (current.startDestination) {
                        StartDestination.ONBOARDING -> OnboardingRoute
                        StartDestination.HOME -> HomeRoute
                    },
                )
                // Resultado de una restauración aplicada al arrancar (#53).
                RestoreOutcomeDialog()
            }
        }
    }
}
