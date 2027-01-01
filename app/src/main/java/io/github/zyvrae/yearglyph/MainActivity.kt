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
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.viewModels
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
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
import io.github.zyvrae.yearglyph.ui.PhotoViewer
import io.github.zyvrae.yearglyph.ui.Tab
import io.github.zyvrae.yearglyph.ui.YearglyphTheme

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
    Box(Modifier.fillMaxSize().background(Black)) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            DayPage(vm, keyboard)
        }
    }
}

@Composable
private fun DayPage(vm: MainViewModel, keyboard: Boolean) {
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

    DayScreen(
        DayUi(
            day, vm.today, editor.field, editor.ready, editor.failed, vm.copying,
            yesterday = vm.yesterday.takeIf { !elsewhere },
            back = if (!elsewhere) null else if (vm.dayFromYear) "Year" else "Today",
            message = vm.message,
        ),
        DayActions(
            onText = editor::onChange,
            onAddPhoto = {
                vm.aboutToPick(null)
                when (MAX_PHOTOS - day.photos.size) { 1 -> one; 2 -> two; else -> three }.launch(images)
            },
            onPhoto = { focus.clearFocus(); viewing = it },
            onYesterday = vm::openYesterday,
            onBack = vm::back,
        ),
        writing = keyboard,
    )
    viewing?.let { id ->
        PhotoViewer(
            id,
            onReplace = { viewing = null; vm.aboutToPick(id); one.launch(images) },
            onRemove = { viewing = null; vm.removePhoto(id) },
            onClose = { viewing = null },
        )
    }
}
