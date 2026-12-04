package injecsia.pro.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import injecsia.pro.R
import injecsia.pro.core.designsystem.components.InjecsiaScreenContainer
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.SettingsRowCard
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.navigation.SettingsDestination

@Composable
fun SettingsHomeScreen(
    onOpenSection: (SettingsDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    InjecsiaScreenContainer(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag("settings_home_screen"),
    ) {
        InjecsiaSectionHeader(
            title = stringResource(R.string.nav_settings),
            subtitle = stringResource(R.string.settings_subtitle),
        )

        StatusPill(text = stringResource(R.string.settings_hub_caption))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsDestination.entries.forEach { destination ->
                SettingsRowCard(
                    indexLabel = destination.orderNumber.toString(),
                    title = stringResource(destination.titleRes),
                    subtitle = stringResource(destination.descriptionRes),
                    icon = destination.icon,
                    badgeText = if (destination.isExperimental) {
                        stringResource(R.string.settings_license_badge)
                    } else {
                        null
                    },
                    onClick = { onOpenSection(destination) },
                    testTag = destination.testTag,
                )
            }
        }
    }
}
