package com.uniflow.app

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.navigation.TopLevelDestination
import com.uniflow.app.core.navigation.UniFlowBottomBar
import com.uniflow.app.core.navigation.UniFlowNavHost
import com.uniflow.app.core.navigation.navigateToTopLevel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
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
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val destination = backStackEntry?.destination
                Scaffold(
                    // Cada pantalla gestiona sus márgenes; aquí solo se reserva la barra inferior.
                    contentWindowInsets = WindowInsets(0),
                    bottomBar = {
                        if (TopLevelDestination.of(destination) != null) {
                            UniFlowBottomBar(destination, onSelect = { navController.navigateToTopLevel(it) })
                        }
                    },
                ) { innerPadding ->
                    UniFlowNavHost(
                        startDestination = when (current.startDestination) {
                            StartDestination.ONBOARDING -> OnboardingRoute
                            StartDestination.HOME -> HomeRoute
                        },
                        navController = navController,
                        modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
                    )
                }
                // Resultado de una restauración aplicada al arrancar (#53).
                RestoreOutcomeDialog()
            }
        }
    }
}
