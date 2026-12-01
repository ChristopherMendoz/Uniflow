package com.uniflow.app.feature.about

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.IconCircle
import com.uniflow.app.core.designsystem.component.StatusPill
import com.uniflow.app.core.designsystem.component.UniFlowLogo
import com.uniflow.app.core.designsystem.component.UniFlowWordmark
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import kotlinx.coroutines.launch

/** Versión instalada, p. ej. «0.1.0-alpha.2» y 2; `null` si no se puede leer. */
data class AppVersion(val name: String, val code: Long)

/** Biblioteca o recurso de terceros incluido en la app, con su licencia. */
private data class License(val name: String, @StringRes val license: Int, val url: String)

private const val CREATOR = "ChristopherMendoz"
private const val CREATOR_URL = "https://github.com/ChristopherMendoz"
private const val REPOSITORY_URL = "https://github.com/ChristopherMendoz/Uniflow"
private const val ISSUES_URL = "https://github.com/ChristopherMendoz/Uniflow/issues"

private const val APACHE_2 = "https://www.apache.org/licenses/LICENSE-2.0"
private const val BSD_3 = "https://opensource.org/license/bsd-3-clause"
private const val OFL = "https://openfontlicense.org"
private const val MLKIT_TERMS = "https://developers.google.com/ml-kit/terms"

/** Tecnologías principales (las del stack de ARCHITECTURE §2). */
private val TECHNOLOGIES = listOf(
    "Kotlin", "Jetpack Compose", "Material 3", "Room · SQLite", "Hilt", "Coroutines · Flow", "DataStore",
    "Navigation Compose", "WorkManager", "kotlinx.serialization", "ML Kit (OCR local)", "PDFium",
)

/** Licencias de lo que se distribuye dentro del APK. */
private val LICENSES = listOf(
    License("AndroidX · Jetpack Compose · Material 3", R.string.about_license_apache, APACHE_2),
    License("Kotlin · Coroutines · kotlinx.serialization", R.string.about_license_apache, APACHE_2),
    License("Dagger · Hilt", R.string.about_license_apache, APACHE_2),
    License("PdfiumAndroidKt", R.string.about_license_apache, APACHE_2),
    License("PDFium", R.string.about_license_bsd, BSD_3),
    License("ML Kit Text Recognition", R.string.about_license_mlkit, MLKIT_TERMS),
    License("Material Icons", R.string.about_license_apache, APACHE_2),
    License("Plus Jakarta Sans", R.string.about_license_ofl, OFL),
)

private fun Context.appVersion(): AppVersion? = runCatching {
    val info = packageManager.getPackageInfo(packageName, 0)
    AppVersion(info.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(info))
}.getOrNull()

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember { context.appVersion() }
    AboutContent(version = version, onBack = onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutContent(version: AppVersion?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = UniFlowTheme.spacing
    val uriHandler = LocalUriHandler.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val noBrowser = stringResource(R.string.about_no_browser)
    // Los enlaces se abren en el navegador solo cuando la persona los toca: UniFlow no usa la red.
    val open: (String) -> Unit = { url ->
        try {
            uriHandler.openUri(url)
        } catch (e: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar(noBrowser) }
        } catch (e: IllegalArgumentException) {
            scope.launch { snackbar.showSnackbar(noBrowser) }
        }
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(
            Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Header(version)
                Group {
                    LinkRow(R.drawable.ic_person, stringResource(R.string.about_creator), CREATOR) { open(CREATOR_URL) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LinkRow(R.drawable.ic_code, stringResource(R.string.about_repository), REPOSITORY_URL.removePrefix("https://")) { open(REPOSITORY_URL) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LinkRow(R.drawable.ic_info, stringResource(R.string.about_report), stringResource(R.string.about_report_hint)) { open(ISSUES_URL) }
                }
                SectionTitle(R.string.about_privacy_title)
                Group {
                    Row(Modifier.padding(spacing.md), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        IconCircle(R.drawable.ic_lock, UniFlowTheme.semantic.successContainer, UniFlowTheme.semantic.onSuccessContainer, size = 40.dp)
                        Text(stringResource(R.string.about_privacy), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                }
                SectionTitle(R.string.about_technologies)
                Technologies()
                SectionTitle(R.string.about_licenses)
                Group {
                    LICENSES.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        LinkRow(null, item.name, stringResource(item.license)) { open(item.url) }
                    }
                }
                Text(
                    stringResource(R.string.about_licenses_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Header(version: AppVersion?) {
    val spacing = UniFlowTheme.spacing
    Column(Modifier.fillMaxWidth().padding(vertical = spacing.sm), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        UniFlowLogo(height = 72.dp)
        UniFlowWordmark(style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(R.string.brand_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (version != null) {
            StatusPill(
                stringResource(R.string.about_version, version.name, version.code),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun SectionTitle(@StringRes title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) { content() }
}

/** Fila que abre un enlace externo en el navegador. */
@Composable
private fun LinkRow(@DrawableRes icon: Int?, title: String, subtitle: String, onClick: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        if (icon != null) IconCircle(icon, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, size = 40.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Technologies() {
    val spacing = UniFlowTheme.spacing
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        TECHNOLOGIES.forEach { name ->
            StatusPill(name, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Preview(name = "Acerca de · oscuro", showBackground = true)
@Composable
private fun AboutPreview() {
    UniFlowTheme(darkTheme = true) {
        AboutContent(version = AppVersion("0.1.0-alpha.2", 2), onBack = {})
    }
}
