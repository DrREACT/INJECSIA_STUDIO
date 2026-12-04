package injecsia.pro.feature.video

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import injecsia.pro.R
import injecsia.pro.core.designsystem.components.InjecsiaScreenContainer
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.ModuleScopeCard
import injecsia.pro.core.designsystem.components.StageHeroCard

@Composable
fun VideoHomeScreen(modifier: Modifier = Modifier) {
    InjecsiaScreenContainer(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag("video_home_screen"),
    ) {
        InjecsiaSectionHeader(
            title = stringResource(R.string.nav_video),
            subtitle = stringResource(R.string.video_subtitle),
        )

        StageHeroCard(
            badgeText = stringResource(R.string.video_stage_badge),
            title = stringResource(R.string.video_shell_title),
            description = stringResource(R.string.video_shell_desc),
            icon = Icons.Filled.Movie,
            accentColor = MaterialTheme.colorScheme.secondary,
            footerNote = stringResource(R.string.video_next_stage_note),
        )

        ModuleScopeCard(
            headerTitle = stringResource(R.string.section_modules_label),
            items = listOf(
                stringResource(R.string.video_scope_1),
                stringResource(R.string.video_scope_2),
            ),
        )
    }
}
