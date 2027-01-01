package io.github.zyvrae.yearglyph

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zyvrae.yearglyph.data.Day
import io.github.zyvrae.yearglyph.data.MAX_PHOTOS
import io.github.zyvrae.yearglyph.ui.Black
import io.github.zyvrae.yearglyph.ui.BottomBar
import io.github.zyvrae.yearglyph.ui.DayActions
import io.github.zyvrae.yearglyph.ui.DayScreen
import io.github.zyvrae.yearglyph.ui.DayUi
import io.github.zyvrae.yearglyph.ui.LocalPhotos
import io.github.zyvrae.yearglyph.ui.LocalStill
import io.github.zyvrae.yearglyph.ui.MoodPad
import io.github.zyvrae.yearglyph.ui.PhotoViewer
import io.github.zyvrae.yearglyph.ui.SettingsScreen
import io.github.zyvrae.yearglyph.ui.Tab
import io.github.zyvrae.yearglyph.ui.YearScreen
import io.github.zyvrae.yearglyph.ui.YearglyphTheme
import io.github.zyvrae.yearglyph.ui.big

class MainActivity : ComponentActivity() {
    private val vm by viewModels<MainViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent {
            YearglyphTheme {
                CompositionLocalProvider(LocalPhotos provides vm.journal.photos) { Root(vm) }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.checkDate()
    }

    /** Blocks for the moment one small write takes, so the text is on disk before the app can be closed. */
    override fun onPause() {
        vm.leaving()
        super.onPause()
    }

    override fun onStop() {
        vm.leaving()
        super.onStop()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Root(vm: MainViewModel) {
    val keyboard = WindowInsets.isImeVisible
    LaunchedEffect(keyboard) {
        vm.writing = keyboard
        vm.checkDate()
    }
    val page = if (vm.tab == Tab.Year && vm.dayFromYear) Tab.Today else vm.tab
    val still = LocalStill.current
    var moodOpen by rememberSaveable { mutableStateOf(false) }
    val padOpen = moodOpen && page == Tab.Today
    Box(Modifier.fillMaxSize().background(Black)) {
        // While the mood pad covers the page, TalkBack must not wander behind it.
        val behind = if (padOpen) Modifier.clearAndSetSemantics { } else Modifier
        Box(behind.fillMaxSize().safeDrawingPadding().imePadding()) {
            Crossfade(page, animationSpec = tween(if (still) 0 else 140), label = "page") {
                when (it) {
                    Tab.Today -> DayPage(vm, keyboard) { moodOpen = true }
                    Tab.Year -> YearPage(vm)
                    Tab.Settings -> SettingsPage(vm)
                }
            }
        }
        if (!keyboard && !padOpen) BottomBar(
            vm.tab, vm::select,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
        )
        AnimatedVisibility(
            padOpen,
            enter = fadeIn(tween(if (still) 0 else 140)), exit = fadeOut(tween(if (still) 0 else 140)),
        ) {
            val day by vm.day.collectAsStateWithLifecycle()
            val date = vm.editor.date
            BackHandler { moodOpen = false }
            if (day.date == date) MoodPad(
                if (date == vm.today) "HOW WAS\nTODAY?" else "HOW WAS\n${date.big()}?",
                day.moodX?.let { x -> day.moodY?.let { y -> x to y } },
                onSet = { moodOpen = false; vm.setMood(it) },
                onSkip = { moodOpen = false },
                onRemove = { moodOpen = false; vm.setMood(null) },
            )
        }
    }
}

@Composable
private fun YearPage(vm: MainViewModel) {
    val days by vm.days.collectAsStateWithLifecycle()
    BackHandler { vm.select(Tab.Today) }
    YearScreen(days, vm.today, vm::openFromYear)
}

@Composable
private fun SettingsPage(vm: MainViewModel) {
    val export = rememberLauncherForActivityResult(CreateDocument("application/zip"), vm::export)
    val import = rememberLauncherForActivityResult(OpenDocument(), vm::import)
    BackHandler { vm.select(Tab.Today) }
    SettingsScreen(
        vm.backupState,
        onExport = { export.launch("yearglyph-${vm.today}.zip") },
        // Some file apps label a zip as plain data.
        onImport = { import.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
        onReplace = { vm.answerImport(true) },
        onKeep = { vm.answerImport(false) },
        onCancel = vm::cancelImport,
    )
}

@Composable
private fun DayPage(vm: MainViewModel, keyboard: Boolean, onMood: () -> Unit) {
    val stored by vm.day.collectAsStateWithLifecycle()
    val editor = vm.editor
    val day = if (stored.date == editor.date) stored else Day(editor.date)
    val focus = LocalFocusManager.current
    var viewing by remember { mutableStateOf<String?>(null) }

    val one = rememberLauncherForActivityResult(PickVisualMedia()) { vm.picked(listOfNotNull(it)) }
    val two = rememberLauncherForActivityResult(PickMultipleVisualMedia(2)) { vm.picked(it) }
    val three = rememberLauncherForActivityResult(PickMultipleVisualMedia(3)) { vm.picked(it) }
    val images = PickVisualMediaRequest(PickVisualMedia.ImageOnly)

    val elsewhere = editor.date != vm.today
    BackHandler(elsewhere) { vm.back() }

    key(editor.date) { DayScreen(
        DayUi(
            day, vm.today, editor.field, editor.ready, editor.failed, vm.copying,
            yesterday = vm.yesterday.takeIf { !elsewhere },
            back = if (!elsewhere) null else if (vm.dayFromYear) "Year" else "Today",
            message = vm.message,
        ),
        DayActions(
            onText = editor::onChange,
            onMood = { focus.clearFocus(); onMood() },
            onAddPhoto = {
                vm.aboutToPick(null)
                when (MAX_PHOTOS - day.photos.size) { 1 -> one; 2 -> two; else -> three }.launch(images)
            },
            onPhoto = { focus.clearFocus(); viewing = it },
            onYesterday = vm::openYesterday,
            onBack = vm::back,
        ),
        writing = keyboard,
    ) }
    viewing?.let { id ->
        PhotoViewer(
            id,
            onReplace = { viewing = null; vm.aboutToPick(id); one.launch(images) },
            onRemove = { viewing = null; vm.removePhoto(id) },
            onClose = { viewing = null },
        )
    }
}
