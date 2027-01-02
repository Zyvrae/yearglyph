package io.github.zyvrae.yearglyph

import android.content.ActivityNotFoundException
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zyvrae.yearglyph.data.Day
import io.github.zyvrae.yearglyph.data.DayEditor
import io.github.zyvrae.yearglyph.data.MAX_PHOTOS
import io.github.zyvrae.yearglyph.ui.AppFrame
import io.github.zyvrae.yearglyph.ui.Black
import io.github.zyvrae.yearglyph.ui.DayActions
import io.github.zyvrae.yearglyph.ui.DayScreen
import io.github.zyvrae.yearglyph.ui.DayUi
import io.github.zyvrae.yearglyph.ui.LocalPhotos
import io.github.zyvrae.yearglyph.ui.LocalStill
import io.github.zyvrae.yearglyph.ui.MoodPad
import io.github.zyvrae.yearglyph.ui.NoJump
import io.github.zyvrae.yearglyph.ui.Panel
import io.github.zyvrae.yearglyph.ui.PhotoViewer
import io.github.zyvrae.yearglyph.ui.SettingsScreen
import io.github.zyvrae.yearglyph.ui.Tab
import io.github.zyvrae.yearglyph.ui.YearScreen
import io.github.zyvrae.yearglyph.ui.YearglyphTheme
import io.github.zyvrae.yearglyph.ui.big
import io.github.zyvrae.yearglyph.ui.savedLine
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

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
        vm.resumed()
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

@Composable
private fun Root(vm: MainViewModel) {
    val still = LocalStill.current
    val scope = rememberCoroutineScope()
    val padOpen = vm.moodFor != null
    val pager = rememberPagerState(vm.tab.ordinal) { Tab.entries.size }
    // Over once it is within a pixel: while the pages move they take every tap for themselves.
    val move = spring(dampingRatio = 0.86f, stiffness = 320f, visibilityThreshold = 1f)

    // A tap on the bar or the back button moves the pages; a finger that moved them tells the model where they stopped.
    LaunchedEffect(vm.tab) {
        if (pager.currentPage != vm.tab.ordinal) {
            if (!still) pager.animateScrollToPage(vm.tab.ordinal, animationSpec = move)
            pager.scrollToPage(vm.tab.ordinal) // The last pixel.
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.isScrollInProgress to pager.currentPage }.drop(1)
            .collect { (moving, page) -> if (!moving) vm.settled(Tab.entries[page]) }
    }
    // The neighbours are prepared once the first page is up, so that the start does not wait for them.
    var settledIn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(600); settledIn = true }

    BackHandler(vm.tab != Tab.Today) { vm.select(Tab.Today) }

    val grow = remember { Animatable(if (vm.opened != null) 1f else 0f) }
    var from by remember { mutableStateOf<Rect?>(null) }
    fun close(then: () -> Unit = {}) {
        scope.launch {
            if (from == null || still) grow.snapTo(0f) else grow.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
            vm.closeDay()
            then()
        }
    }

    Box(Modifier.fillMaxSize().background(Black)) {
        // While the mood pad covers the page, TalkBack must not wander behind it.
        AppFrame(
            vm.tab, { to -> if (vm.opened != null) close { vm.select(to) } else vm.select(to) },
            if (padOpen) Modifier.clearAndSetSemantics { } else Modifier,
            bar = vm.writingOn == null && !padOpen,
            position = { pager.currentPage + pager.currentPageOffsetFraction },
        ) { room ->
            val behind = if (vm.opened != null) Modifier.clearAndSetSemantics { } else Modifier
            HorizontalPager(
                pager, behind.fillMaxSize(),
                beyondViewportPageCount = if (settledIn) 1 else 0,
                bringIntoViewSpec = NoJump,
                userScrollEnabled = vm.writingOn == null && vm.opened == null && !padOpen,
                flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = move),
            ) { page ->
                // A page that is out of sight never takes the focus: with a keyboard, the pager would follow it there.
                Box(
                    Modifier.focusProperties { onEnter = { if (page != pager.targetPage || vm.opened != null) cancelFocusChange() } }.focusGroup(),
                ) {
                    when (Tab.entries[page]) {
                        // A day is never on two pages at once.
                        Tab.Today -> if (vm.opened !== vm.editor) DayPage(vm, vm.editor, null, {}, room)
                        Tab.Year -> YearPage(vm, room) { date, rect, write ->
                            if (vm.opened == null) scope.launch {
                                from = rect
                                grow.snapTo(if (rect == null || still) 1f else 0f)
                                vm.openFromYear(date)
                                if (write) vm.write(date)
                                if (grow.value < 1f) grow.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
                            }
                        }
                        Tab.Settings -> SettingsPage(vm, room)
                    }
                }
            }
            vm.opened?.let { editor ->
                BackHandler { close() }
                GrowingCard({ from }, { grow.value }) { DayPage(vm, editor, "Year", { close() }, room) }
            }
        }
        AnimatedVisibility(
            padOpen,
            enter = fadeIn(tween(if (still) 0 else 140)), exit = fadeOut(tween(if (still) 0 else 140)),
        ) {
            // The date the pad was opened for. It stays the same while the pad fades out.
            var opened by remember { mutableStateOf(vm.moodFor) }
            vm.moodFor?.let { opened = it }
            val date = opened ?: return@AnimatedVisibility
            val loaded by produceState<Day?>(null, date) { value = vm.journal.day(date) }
            val day = loaded?.takeIf { it.date == date }
            BackHandler(padOpen, vm::closeMood)
            day?.let { day ->
                MoodPad(
                    if (date == vm.today) "HOW WAS\nTODAY?" else "HOW WAS\n${date.big()}?",
                    day.moodX?.let { x -> day.moodY?.let { y -> x to y } },
                    onSet = { vm.setMood(date, it); vm.closeMood() },
                    onSkip = vm::closeMood,
                    onRemove = { vm.setMood(date, null); vm.closeMood() },
                )
            }
        }
    }
}

/** A page that grows out of a card at [from] and shrinks back into it. Only drawing changes on the way. */
@Composable
private fun GrowingCard(from: () -> Rect?, progress: () -> Float, content: @Composable () -> Unit) = Box(
    Modifier.fillMaxSize()
        .graphicsLayer {
            val p = progress()
            val card = from() ?: Rect(0f, 0f, size.width, size.height)
            if (p >= 1f) return@graphicsLayer
            val scale = lerp(card.width / size.width, 1f, p)
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
            translationX = lerp(card.left, 0f, p)
            translationY = lerp(card.top, 0f, p)
            clip = true
            shape = TopPart(lerp(card.height, size.height, p) / scale, lerp(24.dp.toPx(), 0f, p) / scale)
            alpha = (p * 5).coerceAtMost(1f) // The card itself lies below and shows through at the very start.
        }
        .drawBehind { drawRect(lerp(Panel, Black, progress().coerceIn(0f, 1f))) }
        .pointerInput(Unit) { },
) {
    Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = ((progress() - 0.15f) / 0.5f).coerceIn(0f, 1f) }) { content() }
}

private data class TopPart(val height: Float, val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(0f, 0f, size.width, height, CornerRadius(radius)))
}

@Composable
private fun YearPage(vm: MainViewModel, room: Dp, onOpen: (LocalDate, Rect?, Boolean) -> Unit) {
    val days by vm.days.collectAsStateWithLifecycle()
    YearScreen(days, vm.today, onOpen, room)
}

@Composable
private fun SettingsPage(vm: MainViewModel, room: Dp) {
    val export = rememberLauncherForActivityResult(CreateDocument("application/zip"), vm::export)
    val import = rememberLauncherForActivityResult(OpenDocument(), vm::import)
    SettingsScreen(
        vm.backupState,
        onExport = { export.launch("yearglyph-${vm.today}.zip") },
        // Some file apps label a zip as plain data.
        onImport = { import.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
        onReplace = { vm.answerImport(true) },
        onKeep = { vm.answerImport(false) },
        onCancel = vm::cancelImport,
        room = room,
    )
}

@Composable
private fun DayPage(vm: MainViewModel, editor: DayEditor, back: String?, onBack: () -> Unit, room: Dp) {
    val date = editor.date
    key(date) {
        val stored = remember(editor) { vm.journal.watch(date) }
            .collectAsStateWithLifecycle(remember { vm.days.value.find { it.date == date } })
        val day = stored.value
        val writing = vm.writingOn == date
        val viewing = vm.viewing?.takeIf { it.date == date }

        val one = rememberLauncherForActivityResult(PickVisualMedia()) { vm.picked(listOfNotNull(it)) }
        val two = rememberLauncherForActivityResult(PickMultipleVisualMedia(2)) { vm.picked(it) }
        val three = rememberLauncherForActivityResult(PickMultipleVisualMedia(3)) { vm.picked(it) }
        fun pick(replace: String?, launcher: ActivityResultLauncher<PickVisualMediaRequest>) {
            if (!vm.aboutToPick(date, replace)) return
            try {
                launcher.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            } catch (_: ActivityNotFoundException) {
                vm.picked(emptyList()) // No picker on this phone: nothing will ever come back.
            }
        }

        val elsewhere = date != vm.today
        BackHandler(elsewhere && back == null && vm.tab == Tab.Today) { vm.select(Tab.Today) }
        BackHandler(writing, vm::doneWriting)

        val leave by rememberUpdatedState(onBack)
        val actions = remember(editor) {
            DayActions(
                onWrite = { vm.write(date) },
                onDone = vm::doneWriting,
                onMood = { vm.openMood(date) },
                onAddPhoto = {
                    pick(null, when (MAX_PHOTOS - (stored.value?.photos?.size ?: 0)) { 1 -> one; 2 -> two; else -> three })
                },
                onPhoto = { vm.view(date, it) },
                onYesterday = vm::openYesterday,
                onBack = { if (back == null) vm.select(Tab.Today) else leave() },
            )
        }
        DayScreen(
            DayUi(
                date, vm.today, day?.photos.orEmpty(), day?.moodX, day != null && editor.ready,
                vm.copying, canAdd = !vm.busy,
                yesterday = vm.yesterday.takeIf { !elsewhere },
                back = back ?: if (elsewhere) "Today" else null,
                message = vm.notice?.takeIf { it.date == date }?.text,
            ),
            editor,
            saved = {
                if (editor.problem != null) editor.problem
                else stored.value?.takeIf { !it.isEmpty }?.let { savedLine(it.editedAt, vm.today) }
            },
            actions, writing, room = room, paused = vm.moodFor != null,
        )
        if (viewing != null && day != null) PhotoViewer(
            day.photos, viewing.id,
            canReplace = !vm.busy,
            onShown = { vm.view(date, it) },
            onReplace = { pick(it, one); vm.closePhoto() },
            onRemove = { vm.removePhoto(date, it); vm.closePhoto() },
            onClose = vm::closePhoto,
        )
    }
}
