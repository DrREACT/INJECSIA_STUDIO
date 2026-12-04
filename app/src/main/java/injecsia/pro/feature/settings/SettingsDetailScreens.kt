package injecsia.pro.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.VideoSettings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import injecsia.pro.R
import injecsia.pro.core.designsystem.components.InfoKeyValueCard
import injecsia.pro.core.designsystem.components.InjecsiaScreenContainer
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StageHeroCard
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.domain.GetAppMetadataUseCase

@Composable
fun SettingsGeneralScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPlannedDetailScreen(
        title = stringResource(R.string.settings_general_title),
        subtitle = stringResource(R.string.settings_general_desc),
        bodyNote = stringResource(R.string.settings_general_body),
        icon = Icons.Outlined.Tune,
        screenTestTag = "settings_general_screen",
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
fun SettingsAudioScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDspStudio: () -> Unit = {},
    onOpenAudiophileOutput: () -> Unit = {},
    onOpenPathInspector: () -> Unit = {},
) {
    val sectionTitles = listOf(
        "1. Equalizer (10/15/20/31 Band)",
        "2. Parametric EQ (8 Filtr Növü)",
        "3. Preamp & Gain / AGC",
        "4. Bass & Treble (Tonal)",
        "5. Channel Control & M/S Width",
        "6. Dynamics (Compressor / Limiter / Clipper)",
        "7. Dedicated Filters (Subsonic / HPF / LPF / Ultrasonic)",
        "8. DSP Profiles (Output Route Auto-Switch)",
        "9. Presets (15 Zavod + CRUD / Import / Export)",
    )
    val audiophileSections = listOf(
        "1. Automatic Output & USB DAC Prioriteti",
        "2. Hi-Res PCM Output",
        "3. USB DAC & API 34+ AudioMixerAttributes",
        "4. Bit-Perfect Playback & DSD/DoP Analizi",
        "5. Windowed Sinc Polyphase Resampler",
        "6. TPDF Dither & Noise Shaping",
        "7. Output Diagnostics & Audio Path Inspector",
    )
    InjecsiaScreenContainer(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag("settings_audio_screen"),
    ) {
        InjecsiaSectionHeader(
            title = stringResource(R.string.settings_audio_title),
            subtitle = stringResource(R.string.settings_audio_desc),
            onBackClick = onBack,
            backTestTag = "settings_audio_back",
        )

        StageHeroCard(
            badgeText = "Media3 Real-Time DSP Engine",
            title = stringResource(R.string.audio_dsp_settings_title),
            description = stringResource(R.string.audio_dsp_settings_desc),
            icon = Icons.Outlined.GraphicEq,
            accentColor = MaterialTheme.colorScheme.primary,
            footerNote = sectionTitles.joinToString("\n"),
        )

        androidx.compose.material3.Button(
            onClick = onOpenDspStudio,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_audio_open_dsp_button"),
        ) {
            Text(stringResource(R.string.audio_dsp_settings_open_btn))
        }

        StageHeroCard(
            badgeText = "Audiophile Engine • Mərhələ 5.0",
            title = stringResource(R.string.audio_audiophile_settings_title),
            description = stringResource(R.string.audio_audiophile_settings_desc),
            icon = Icons.Outlined.Usb,
            accentColor = MaterialTheme.colorScheme.tertiary,
            footerNote = audiophileSections.joinToString("\n"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            androidx.compose.material3.Button(
                onClick = onOpenAudiophileOutput,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_audio_open_audiophile_button"),
            ) {
                Text(stringResource(R.string.audio_audiophile_settings_open_btn))
            }
            androidx.compose.material3.OutlinedButton(
                onClick = onOpenPathInspector,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_audio_open_path_inspector_button"),
            ) {
                Text(stringResource(R.string.audio_path_inspector_open_btn))
            }
        }
    }
}

@Composable
fun SettingsVideoScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPlannedDetailScreen(
        title = stringResource(R.string.settings_video_title),
        subtitle = stringResource(R.string.settings_video_desc),
        bodyNote = stringResource(R.string.settings_video_body),
        icon = Icons.Outlined.VideoSettings,
        screenTestTag = "settings_video_screen",
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
fun SettingsEditorScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPlannedDetailScreen(
        title = stringResource(R.string.settings_editor_title),
        subtitle = stringResource(R.string.settings_editor_desc),
        bodyNote = stringResource(R.string.settings_editor_body),
        icon = Icons.Outlined.AutoFixHigh,
        screenTestTag = "settings_editor_screen",
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
fun SettingsAboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    getAppMetadataUseCase: GetAppMetadataUseCase = remember { GetAppMetadataUseCase() },
) {
    val metadata = remember(getAppMetadataUseCase) { getAppMetadataUseCase() }

    InjecsiaScreenContainer(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag("settings_about_screen"),
    ) {
        InjecsiaSectionHeader(
            title = stringResource(R.string.settings_about_title),
            subtitle = stringResource(R.string.settings_about_desc),
            onBackClick = onBack,
            backTestTag = "settings_about_back",
        )

        InfoKeyValueCard(
            rows = listOf(
                stringResource(R.string.settings_about_label_app) to metadata.appName,
                stringResource(R.string.settings_about_label_package) to metadata.packageName,
                stringResource(R.string.settings_about_label_version) to metadata.versionName,
                stringResource(R.string.settings_about_label_author) to metadata.author,
                stringResource(R.string.settings_about_label_platform) to stringResource(R.string.settings_about_platform_value),
            ),
        )
    }
}

@Composable
fun SettingsAuthorScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    getAppMetadataUseCase: GetAppMetadataUseCase = remember { GetAppMetadataUseCase() },
) {
    val metadata = remember(getAppMetadataUseCase) { getAppMetadataUseCase() }

    InjecsiaScreenContainer(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag("settings_author_screen"),
    ) {
        InjecsiaSectionHeader(
            title = stringResource(R.string.settings_author_title),
            subtitle = stringResource(R.string.settings_author_desc),
            onBackClick = onBack,
            backTestTag = "settings_author_back",
        )

        InfoKeyValueCard(
            rows = listOf(
                stringResource(R.string.settings_author_label) to metadata.author,
            ),
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Text(
                text = stringResource(R.string.settings_author_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
fun SettingsLicenseScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Intentionally empty experimental section per Phase 0.1 specification:
    // no licensing mechanism, verification, activation, or payment UI.
    InjecsiaScreenContainer(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag("settings_license_screen"),
    ) {
        InjecsiaSectionHeader(
            title = stringResource(R.string.settings_license_title),
            subtitle = stringResource(R.string.settings_license_desc),
            onBackClick = onBack,
            backTestTag = "settings_license_back",
        )

        StatusPill(
            text = stringResource(R.string.settings_license_badge),
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_license_empty_container"),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_license_empty_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsPlannedDetailScreen(
    title: String,
    subtitle: String,
    bodyNote: String,
    icon: ImageVector,
    screenTestTag: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InjecsiaScreenContainer(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag(screenTestTag),
    ) {
        InjecsiaSectionHeader(
            title = title,
            subtitle = subtitle,
            onBackClick = onBack,
            backTestTag = "${screenTestTag}_back",
        )

        StageHeroCard(
            badgeText = stringResource(R.string.status_planned_stage),
            title = title,
            description = subtitle,
            icon = icon,
            accentColor = MaterialTheme.colorScheme.primary,
            footerNote = bodyNote,
        )
    }
}
