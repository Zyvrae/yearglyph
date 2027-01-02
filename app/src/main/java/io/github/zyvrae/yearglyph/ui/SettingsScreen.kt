package io.github.zyvrae.yearglyph.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.zyvrae.yearglyph.BuildConfig
import java.time.LocalDate

sealed interface BackupState {
    data object Idle : BackupState
    data class Working(val what: String) : BackupState
    data class Done(val message: String) : BackupState
    /** Some days in the backup exist already. Nothing has been changed yet. */
    data class Asking(val existing: List<LocalDate>, val total: Int) : BackupState
}

@Composable
fun SettingsScreen(
    state: BackupState, onExport: () -> Unit, onImport: () -> Unit,
    onReplace: () -> Unit, onKeep: () -> Unit, onCancel: () -> Unit,
    room: Dp = 0.dp, insets: WindowInsets = screenInsets,
) {
    var licences by remember { mutableStateOf(false) }
    val busy = state is BackupState.Working || state is BackupState.Asking
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().sinkAtTop(insets, { scroll.value }).verticalScroll(scroll).windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = 20.dp)) {
        BasicText("Settings", Modifier.padding(top = 20.dp, bottom = 20.dp).semantics { heading() }, style = Type.title)
        Entry("Export my year", "Every entry and photo in one zip file. Save it somewhere other than this phone.", !busy, onExport)
        Entry("Import", "Bring back a file you exported.", !busy, onImport)
        when (state) {
            BackupState.Idle -> Unit
            is BackupState.Working -> Note(state.what)
            is BackupState.Done -> Note(state.message)
            is BackupState.Asking -> Ask(state, onReplace, onKeep, onCancel)
        }
        BasicText(
            "Android's own backup keeps your words, but not your photos. Export to keep both.",
            Modifier.padding(top = 20.dp), style = Type.quiet,
        )
        Entry("Font licences", "Doto and Onest, SIL Open Font License", true, { licences = true }, Modifier.padding(top = 28.dp))
        BasicText("yearglyph ${BuildConfig.VERSION_NAME}", Modifier.padding(top = 12.dp, bottom = room + 8.dp), style = Type.small)
    }
    if (licences) Dialog({ licences = false }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val context = LocalContext.current
        val text = remember {
            listOf("Doto", "Onest").joinToString("\n\n\n") { name ->
                context.assets.open("licences/$name-OFL.txt").bufferedReader().use { it.readText() }
            }
        }
        Column(Modifier.fillMaxSize().background(Black).safeDrawingPadding()) {
            PillButton("Close", { licences = false }, filled = false)
            BasicText(text, Modifier.verticalScroll(rememberScrollState()).padding(20.dp), style = Type.small)
        }
    }
}

@Composable
private fun Entry(title: String, detail: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel)
            .clickable(enabled, role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(18.dp),
        Arrangement.Center,
    ) {
        BasicText(title, style = Type.label.copy(color = if (enabled) Ink else Quiet))
        BasicText(detail, Modifier.padding(top = 4.dp), style = Type.small)
    }
}

@Composable
private fun Note(text: String) =
    BasicText(text, Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.label)

@Composable
private fun Ask(state: BackupState.Asking, onReplace: () -> Unit, onKeep: () -> Unit, onCancel: () -> Unit) {
    val names = state.existing.take(3).joinToString(", ") { it.plain() }
    val more = state.existing.size - 3
    Column(Modifier.padding(top = 12.dp)) {
        Note(
            (if (state.existing.size == 1) "$names is already written here. Replace it with the one in the backup?"
            else "${state.existing.size} days are already written here: $names${if (more > 0) " and $more more" else ""}. Replace them with the ones in the backup?") +
                " The backup holds ${state.total} ${if (state.total == 1) "day" else "days"}.",
        )
        FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) {
            PillButton("Keep mine", onKeep)
            PillButton("Replace", onReplace, filled = false)
            PillButton("Cancel", onCancel, filled = false)
        }
    }
}
