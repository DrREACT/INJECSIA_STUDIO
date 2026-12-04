package injecsia.pro.feature.editor

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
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
fun EditorHomeScreen(modifier: Modifier = Modifier) {
    InjecsiaScreenContainer(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag("editor_home_screen"),
    ) {
        InjecsiaSectionHeader(
            title = stringResource(R.string.nav_editor),
            subtitle = stringResource(R.string.editor_subtitle),
        )

        StageHeroCard(
            badgeText = stringResource(R.string.editor_stage_badge),
            title = stringResource(R.string.editor_shell_title),
            description = stringResource(R.string.editor_shell_desc),
            icon = Icons.Filled.Tune,
            accentColor = MaterialTheme.colorScheme.tertiary,
            footerNote = stringResource(R.string.editor_next_stage_note),
        )

        ModuleScopeCard(
            headerTitle = stringResource(R.string.section_modules_label),
            items = listOf(
                stringResource(R.string.editor_scope_1),
                stringResource(R.string.editor_scope_2),
            ),
        )
    }
}
