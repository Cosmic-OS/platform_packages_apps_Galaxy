/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy.lock

import android.app.TimePickerDialog
import android.graphics.Color as AndroidColor
import android.graphics.PointF
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.cosmic.glass.Backdrop
import app.cosmic.glass.GlassKind
import app.cosmic.glass.LocalBackdrop
import app.cosmic.glass.keepFor
import app.cosmic.hue.PickColour
import app.cosmic.lock.AodNews
import app.cosmic.lock.ClockFaces
import app.cosmic.lock.LockLook
import app.cosmic.lock.LockLook.Aod
import app.cosmic.lock.LockLook.Clock
import app.cosmic.lock.LockScenes
import app.cosmic.lock.LockStage
import app.cosmic.lock.StageState
import app.cosmic.lock.placeInPicture
import app.cosmic.world.PhoneTheme
import app.cosmic.world.Worlds
import com.cosmic.galaxy.R
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Where the lock screen and the always-on display are made. The whole screen is what they will look like: the clock is moved,
 * sized and turned with the fingers, and everything else lies on a sheet of glass below it.
 */
class LockEditor : ComponentActivity() {
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        enableEdgeToEdge(SystemBarStyle.dark(AndroidColor.TRANSPARENT), SystemBarStyle.dark(AndroidColor.TRANSPARENT))
        window.isNavigationBarContrastEnforced = false
        val startAsleep = intent.getBooleanExtra(EXTRA_AOD, false)
        setContent { Editor(startAsleep, ::finish) }
    }

    companion object {
        /** Whether it opens at the always-on display. */
        const val EXTRA_AOD = "aod"
    }
}

private enum class Tab(val title: Int) {
    SCENE(R.string.lock_tab_scene), CLOCK(R.string.lock_tab_clock), COLOUR(R.string.lock_tab_colour), FINISH(R.string.lock_tab_finish), PLACE(R.string.lock_tab_place),
    DATE(R.string.lock_tab_date), PICTURE(R.string.lock_tab_picture),
}

private enum class AodTab(val title: Int) { FACE(R.string.lock_tab_face), LIGHT(R.string.lock_tab_light), SHOWS(R.string.lock_tab_shows), REST(R.string.lock_tab_rest) }

/** What the colour picker is open for. */
private class Picking(val title: Int, val colour: Int, val put: (Int) -> Unit)

@Composable
private fun Editor(startAsleep: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val theme = remember { PhoneTheme.read(resolver) }
    var look by remember { mutableStateOf(LockLook.read(resolver)) }
    var isAsleep by rememberSaveable { mutableStateOf(startAsleep) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var isFull by rememberSaveable { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Picking?>(null) }
    // Null unless somebody points at what is to stand in front of the clock. Then it is what they pointed at.
    var places by remember { mutableStateOf<List<PointF>?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val doze by animateFloatAsState(if (isAsleep) 1f else 0f, tween(700), label = "doze")
    val state = remember { StageState(doze = { doze }) }
    val backdrop = remember { Backdrop() }
    val view = LocalView.current
    val inks = LockScenes.inks(look, theme.world.id, theme.accent)
    // What is shown is set by the theme until somebody touches it. From then on it is theirs.
    val clock = LockScenes.worn(look, theme.world.id).clock

    // Every change is kept a moment after it was made, so that a finger on a rail doesn't write a hundred times.
    var isTouched by remember { mutableStateOf(false) }
    fun change(next: LockLook) {
        look = next
        isTouched = true
    }
    LaunchedEffect(look) {
        if (!isTouched) return@LaunchedEffect
        delay(350)
        LockLook.write(resolver, look)
    }
    fun done() {
        if (isTouched) LockLook.write(resolver, look)
        onDone()
    }
    // The preview fills the whole window.
    suspend fun placed(next: LockLook) = withContext(Dispatchers.IO) { Spot(context, IntSize(view.width, view.height), ScenesProvider.front(context)).placed(next) }
    fun clock(how: (Clock) -> Clock) = change(look.copy(clock = how(LockScenes.worn(look, theme.world.id).clock)))
    fun aod(how: (Aod) -> Aod) = change(look.copy(aod = how(look.aod)))

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val kept = withContext(Dispatchers.IO) {
                runCatching {
                    ScenesProvider.keep(context, uri)
                    // Most photos have something in their middle. It stands in front until somebody says otherwise.
                    runCatching { ScenesProvider.stand(context, listOf(PointF(0.5f, 0.6f)), likely = true) }.onFailure { Log.w("LockEditor", "Could not cut", it) }
                }.onFailure { Log.w("LockEditor", "Could not keep the picture", it) }.isSuccess
            }
            if (!kept) return@launch Toast.makeText(context, R.string.lock_photo_failed, Toast.LENGTH_LONG).show()
            // Unless the clock was made by hand, it goes back to one that any picture can bear.
            change(placed(look.copy(scene = LockScenes.PHOTO, own = look.own + 1, depth = true, clock = if (look.scene == LockScenes.PHOTO) look.clock else Clock(size = 0.6f, tall = 1.3f, weight = 0.3f, y = 0.26f, shadow = 0.25f))))
        }
    }
    fun stand(next: List<PointF>) {
        if (isBusy) return
        isBusy = true
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { ScenesProvider.stand(context, next) }.onFailure { Log.w("LockEditor", "Could not cut", it) }.getOrDefault(false) }
            isBusy = false
            if (!found && next.isNotEmpty()) return@launch Toast.makeText(context, R.string.lock_cut_nothing, Toast.LENGTH_SHORT).show()
            places = next
            change(placed(look.copy(own = look.own + 1, depth = true)))
        }
    }
    fun choosePhoto() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    BackHandler {
        when {
            picking != null -> picking = null
            places != null -> places = null
            isFull -> isFull = false
            else -> done()
        }
    }

    CompositionLocalProvider(LocalBackdrop provides backdrop) {
        Dressed(theme.at(true)) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                // Below the buttons it is a little smaller, so that nothing covers the date.
                val aside by animateFloatAsState(if (isFull || places != null) 0f else 1f, label = "aside")
                val top = WindowInsets.statusBars.getTop(LocalDensity.current)
                Box(Modifier.fillMaxSize().keepFor(backdrop, view) { doze + aside }) {
                    val news by produceState(AodNews(battery = 82), look.aod.music) { value = AodNews(82, song = context.getString(R.string.lock_sample_song), artist = context.getString(R.string.lock_sample_artist)) }
                    val small = Modifier.graphicsLayer {
                        scaleX = 1 - (1 - SMALL) * aside
                        scaleY = scaleX
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        translationY = (top + 68.dp.toPx()) * aside
                        shape = RoundedCornerShape((36 * aside).dp)
                        clip = aside > 0f
                    }
                    LockStage(look, theme, small, state, news = { news }, isAlive = !isAsleep && places == null)
                }
                val pointed = places
                if (pointed != null) {
                    val size = remember(look.own) { ScenesProvider.size(context) }
                    val says = stringResource(R.string.lock_cut_line)
                    Box(
                        Modifier.fillMaxSize().semantics { contentDescription = says }.pointerInput(size, pointed, isBusy) {
                            detectTapGestures { at -> if (size != null) placeInPicture(at, this.size, size.width, size.height).let { stand(pointed + PointF(it.x, it.y)) } }
                        },
                    )
                } else Hand(clock, enabled = !isAsleep && picking == null, scale = if (isFull) 1f else SMALL, onTap = { isFull = !isFull }) { next -> clock { next } }

                AnimatedVisibility(!isFull && places == null, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
                    Row(Modifier.statusBarsPadding().padding(top = 8.dp, start = 16.dp, end = 16.dp).fillMaxWidth().widthIn(max = 620.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.sheetGlass(25, GlassKind.CHIP).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Side(stringResource(R.string.lock_side_lock), !isAsleep) { isAsleep = false; tab = 0 }
                            Side(stringResource(R.string.lock_side_aod), isAsleep) { isAsleep = true; tab = 0; picking = null }
                        }
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.sheetGlass(25, GlassKind.CHIP).selectable(false, role = Role.Button, onClick = ::done).heightIn(min = 50.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                            Words(stringResource(R.string.lock_done), 15, isStrong = true)
                        }
                    }
                }

                AnimatedVisibility(
                    !isFull, Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
                ) {
                    Column(Modifier.imePadding().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp).widthIn(max = 620.dp).sheetGlass(32).clip(RoundedCornerShape(32.dp))) {
                        if (places != null) {
                            Column(Modifier.padding(horizontal = 22.dp, vertical = 16.dp)) {
                                Words(stringResource(if (isBusy) R.string.lock_cut_busy else R.string.lock_cut_line))
                                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                                    Chip(stringResource(R.string.lock_cut_again), false, Role.Button) { stand(emptyList()) }
                                    Chip(stringResource(R.string.lock_done), true, Role.Button) { places = null }
                                }
                            }
                            return@Column
                        }
                        val asked = picking
                        if (asked != null) {
                            Row(Modifier.padding(start = 22.dp, end = 14.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Words(stringResource(asked.title), 17, isStrong = true, modifier = Modifier.weight(1f))
                                Chip(stringResource(R.string.lock_done), false, Role.Button) { picking = null }
                            }
                            PickColour(asked.colour, { asked.put(it) }, Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp))
                            return@Column
                        }
                        Spacer(Modifier.height(12.dp))
                        Strip {
                            if (isAsleep) {
                                AodTab.entries.forEach { Chip(stringResource(it.title), tab == it.ordinal, Role.Tab) { tab = it.ordinal } }
                            } else {
                                Tab.entries.forEach { Chip(stringResource(it.title), tab == it.ordinal, Role.Tab) { tab = it.ordinal } }
                            }
                        }
                        Column(Modifier.fillMaxWidth().height(292.dp).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                            val pick = { next: Picking -> picking = next }
                            val light = Color(inks.light)
                            if (isAsleep) {
                                when (AodTab.entries.getOrElse(tab) { AodTab.FACE }) {
                                    AodTab.FACE -> AodFace(look.aod, ::aod)
                                    AodTab.LIGHT -> AodLight(look.aod, light, theme.accent, ::aod, pick)
                                    AodTab.SHOWS -> AodShows(look.aod, ::aod)
                                    AodTab.REST -> AodRest(look.aod, ::aod)
                                }
                            } else {
                                when (Tab.entries.getOrElse(tab) { Tab.SCENE }) {
                                    Tab.SCENE -> Scenes(look, theme, ::choosePhoto) { next -> change(next) }
                                    Tab.CLOCK -> ClockTab(clock, ::clock)
                                    Tab.COLOUR -> ColourTab(clock, light, theme.accent, inks, ::clock, pick)
                                    Tab.FINISH -> FinishTab(clock, light, theme.accent, inks, ::clock, pick)
                                    Tab.PLACE -> PlaceTab(clock, ::clock)
                                    Tab.DATE -> DateTab(clock, light, theme.accent, inks, ::clock, pick)
                                    Tab.PICTURE -> PictureTab(look, onCut = { places = emptyList() }) { next -> change(next) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** How large the preview is while the buttons are there. */
private const val SMALL = 0.84f

/** One finger moves the clock, two size and turn it. It rests where it is straight and in the middle. */
@Composable
private fun Hand(clock: Clock, enabled: Boolean, scale: Float, onTap: () -> Unit, onChange: (Clock) -> Unit) {
    val now by rememberUpdatedState(clock)
    val change by rememberUpdatedState(onChange)
    val tap by rememberUpdatedState(onTap)
    val shown by rememberUpdatedState(scale)
    val says = stringResource(R.string.lock_preview)
    Box(
        Modifier.fillMaxSize().semantics { contentDescription = says }
            .pointerInput(Unit) { detectTapGestures { tap() } }
            .then(
                if (!enabled) Modifier else Modifier.pointerInput(Unit) {
                    // Where the fingers really are. What is shown may rest a little beside it.
                    var x = 0f
                    var y = 0f
                    var turn = 0f
                    var last: Clock? = null
                    detectTransformGestures { _, pan, zoom, rotation ->
                        val from = now
                        if (last != from) {
                            x = from.x
                            y = from.y
                            turn = from.turn
                        }
                        x = (x + pan.x / size.width / shown).coerceIn(0f, 1f)
                        y = (y + pan.y / size.height / shown).coerceIn(0.06f, 0.94f)
                        turn = ((turn + rotation + 540f) % 360f) - 180f
                        val next = from.copy(
                            x = if (abs(x - 0.5f) < 0.018f) 0.5f else x, y = y, size = (from.size * zoom).coerceIn(0.15f, 1.4f),
                            turn = listOf(0f, 90f, -90f, 180f, -180f).firstOrNull { abs(turn - it) < 4f } ?: turn,
                        )
                        last = next
                        change(next)
                    }
                },
            ),
    )
}

@Composable
private fun Side(text: String, isChosen: Boolean, onClick: () -> Unit) = Chip(text, isChosen, Role.Tab, onClick)

@Composable
private fun Scenes(look: LockLook, theme: PhoneTheme, choosePhoto: () -> Unit, onChange: (LockLook) -> Unit) {
    val context = LocalContext.current
    Spacer(Modifier.height(14.dp))
    fun with(id: String): LockLook {
        // A scene brings its clock and its air along. What was set for the always-on display stays.
        val comes = LockScenes.byId(id)?.look ?: LockLook()
        return look.copy(scene = id, clock = comes.clock.copy(whole = look.clock.whole, seconds = look.clock.seconds, words = look.clock.words), dust = comes.dust)
    }
    Strip {
        SceneCard(stringResource(R.string.lock_scene_theme), LockScenes.ofWorld(theme.world.id).id, look.scene == LockScenes.THEME, theme) { onChange(look.copy(scene = LockScenes.THEME, clock = Clock(), dust = LockLook.Dust.NONE)) }
        LockScenes.all.forEach { scene -> SceneCard(stringResource(scene.name), scene.id, look.scene == scene.id, theme) { onChange(with(scene.id)) } }
        val hasPhoto = remember(look.scene) { ScenesProvider.has(context) }
        SceneCard(stringResource(R.string.lock_scene_photo), if (hasPhoto) LockScenes.PHOTO else null, look.scene == LockScenes.PHOTO, theme, look.own, R.drawable.ic_lock_photo, choosePhoto)
        SceneCard(stringResource(R.string.lock_scene_none), null, look.scene == LockLook.NONE, theme, icon = R.drawable.ic_lock_wallpaper) { onChange(look.copy(scene = LockLook.NONE)) }
    }
    if (look.scene == LockLook.NONE) Words(stringResource(R.string.lock_scene_none_line), 14, isQuiet = true, modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp))
}

/** A scene as it will look, small and still. */
@Composable
private fun SceneCard(name: String, id: String?, isChosen: Boolean, theme: PhoneTheme, own: Int = 0, @DrawableRes icon: Int = 0, onClick: () -> Unit) {
    Column(Modifier.width(104.dp).selectable(isChosen, role = Role.RadioButton, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(100.dp, 204.dp).clip(RoundedCornerShape(20.dp)).background(if (isChosen) LocalTheme.current.accent else Color(0x1FFFFFFF)).padding(if (isChosen) 2.5.dp else 1.dp)
                .clip(RoundedCornerShape(18.dp)).background(Color(0xFF101016)).clearAndSetSemantics { },
        ) {
            if (id != null) {
                val look = remember(id, own) { LockScenes.byId(id)?.look ?: LockLook(scene = id, own = own) }
                LockStage(look, theme, isAlive = false, isSmall = true)
            } else if (icon != 0) {
                Image(painterResource(icon), null, Modifier.align(Alignment.Center).size(30.dp), colorFilter = ColorFilter.tint(LocalTheme.current.accent))
            }
        }
        Words(name, 13, isStrong = isChosen, isQuiet = !isChosen, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
    }
}

@Composable
private fun faceName(id: String): String = when (id) {
    ClockFaces.TALL -> stringResource(R.string.lock_face_tall)
    ClockFaces.SQUARE -> stringResource(R.string.lock_face_square)
    "slab" -> stringResource(R.string.lock_face_slab)
    "fine" -> stringResource(R.string.lock_face_fine)
    "cockpit" -> stringResource(R.string.lock_face_cockpit)
    else -> Worlds.byId(id).name
}

@Composable
private fun ClockTab(clock: Clock, change: ((Clock) -> Clock) -> Unit) {
    Choices(stringResource(R.string.lock_letters), ClockFaces.all.map { it to faceName(it) }, clock.face) { change { c -> c.copy(face = it) } }
    Choices(
        stringResource(R.string.lock_lines),
        listOf(LockLook.Lines.ONE to stringResource(R.string.lock_lines_one), LockLook.Lines.TWO to stringResource(R.string.lock_lines_two), LockLook.Lines.SIDEWAYS to stringResource(R.string.lock_lines_sideways)), clock.lines,
    ) { change { c -> c.copy(lines = it) } }
    Spacer(Modifier.height(12.dp))
    Rail(stringResource(R.string.lock_size), clock.size, 0.15f, 1.4f) { change { c -> c.copy(size = it) } }
    Rail(stringResource(R.string.lock_tall), clock.tall, 0.5f, 3f, usual = 1f, says = ::times) { change { c -> c.copy(tall = it) } }
    Rail(stringResource(R.string.lock_weight), clock.weight) { change { c -> c.copy(weight = it) } }
    Rail(stringResource(R.string.lock_gap), clock.gap) { change { c -> c.copy(gap = it) } }
    if (clock.lines == LockLook.Lines.TWO) Rail(stringResource(R.string.lock_lead), clock.lead) { change { c -> c.copy(lead = it) } }
    Choices(
        stringResource(R.string.lock_hours),
        listOf(null to stringResource(R.string.lock_hours_phone), true to stringResource(R.string.lock_hours_24), false to stringResource(R.string.lock_hours_12)), clock.whole,
    ) { change { c -> c.copy(whole = it) } }
    Spacer(Modifier.height(6.dp))
    Toggle(stringResource(R.string.lock_zero), clock.zero) { change { c -> c.copy(zero = it) } }
    Toggle(stringResource(R.string.lock_colon), clock.colon) { change { c -> c.copy(colon = it) } }
    Toggle(stringResource(R.string.lock_seconds), clock.seconds, stringResource(R.string.lock_seconds_line)) { change { c -> c.copy(seconds = it) } }
}

@Composable
private fun ColourTab(clock: Clock, light: Color, accent: Color, inks: app.cosmic.lock.ClockPainter.Inks, change: ((Clock) -> Clock) -> Unit, pick: (Picking) -> Unit) {
    ColourRow(
        stringResource(R.string.lock_colour_hours), clock.hours, light, accent,
        onPick = { pick(Picking(R.string.lock_colour_hours, inks.of(clock.hours)) { next -> change { c -> c.copy(hours = next) } }) },
    ) { change { c -> c.copy(hours = it) } }
    ColourRow(
        stringResource(R.string.lock_colour_minutes), clock.minutes, light, accent,
        onPick = { pick(Picking(R.string.lock_colour_minutes, inks.of(clock.minutes)) { next -> change { c -> c.copy(minutes = next) } }) },
    ) { change { c -> c.copy(minutes = it) } }
    ColourRow(
        stringResource(R.string.lock_colour_into), clock.into, light, accent, none = stringResource(R.string.lock_none), onNone = { change { c -> c.copy(into = null) } },
        onPick = { pick(Picking(R.string.lock_colour_into, inks.of(clock.into ?: LockLook.ACCENT)) { next -> change { c -> c.copy(into = next) } }) },
    ) { change { c -> c.copy(into = it) } }
    Spacer(Modifier.height(12.dp))
    if (clock.into != null) Rail(stringResource(R.string.lock_angle), clock.angle, 0f, 360f, usual = 90f, says = ::degrees) { change { c -> c.copy(angle = it) } }
    Rail(stringResource(R.string.lock_opacity), clock.opacity, 0.05f, 1f, says = ::percent) { change { c -> c.copy(opacity = it) } }
    Rail(stringResource(R.string.lock_fade), clock.fade) { change { c -> c.copy(fade = it) } }
}

@Composable
private fun FinishTab(clock: Clock, light: Color, accent: Color, inks: app.cosmic.lock.ClockPainter.Inks, change: ((Clock) -> Clock) -> Unit, pick: (Picking) -> Unit) {
    Choices(
        stringResource(R.string.lock_fill),
        listOf(LockLook.Fill.SOLID to stringResource(R.string.lock_fill_solid), LockLook.Fill.GLASS to stringResource(R.string.lock_fill_glass), LockLook.Fill.OUTLINE to stringResource(R.string.lock_fill_outline)), clock.fill,
    ) { change { c -> c.copy(fill = it) } }
    Spacer(Modifier.height(12.dp))
    Rail(stringResource(R.string.lock_rim), clock.rim) { change { c -> c.copy(rim = it) } }
    if (clock.rim > 0.01f && clock.fill != LockLook.Fill.OUTLINE) {
        ColourRow(
            stringResource(R.string.lock_colour_rim), clock.rimColour, light, accent,
            onPick = { pick(Picking(R.string.lock_colour_rim, inks.of(clock.rimColour)) { next -> change { c -> c.copy(rimColour = next) } }) },
        ) { change { c -> c.copy(rimColour = it) } }
        Spacer(Modifier.height(12.dp))
    }
    Rail(stringResource(R.string.lock_shadow), clock.shadow) { change { c -> c.copy(shadow = it) } }
    if (clock.shadow > 0.01f) {
        ColourRow(
            stringResource(R.string.lock_colour_shadow), clock.shadowColour, light, accent,
            onPick = { pick(Picking(R.string.lock_colour_shadow, inks.of(clock.shadowColour)) { next -> change { c -> c.copy(shadowColour = next) } }) },
        ) { change { c -> c.copy(shadowColour = it) } }
        Spacer(Modifier.height(8.dp))
    }
    Toggle(stringResource(R.string.lock_mirror), clock.mirror) { change { c -> c.copy(mirror = it) } }
}

@Composable
private fun PlaceTab(clock: Clock, change: ((Clock) -> Clock) -> Unit) {
    Words(stringResource(R.string.lock_place_line), 14, isQuiet = true, modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 10.dp))
    Rail(stringResource(R.string.lock_x), clock.x, usual = 0.5f) { change { c -> c.copy(x = it) } }
    Rail(stringResource(R.string.lock_y), clock.y, 0.06f, 0.94f) { change { c -> c.copy(y = it) } }
    Rail(stringResource(R.string.lock_turn), clock.turn, -180f, 180f, usual = 0f, says = ::degrees) { change { c -> c.copy(turn = it) } }
    Rail(stringResource(R.string.lock_lean), clock.lean, -30f, 30f, usual = 0f, says = ::degrees) { change { c -> c.copy(lean = it) } }
    Rail(stringResource(R.string.lock_tilt), clock.tilt, -60f, 60f, usual = 0f, says = ::degrees) { change { c -> c.copy(tilt = it) } }
    Rail(stringResource(R.string.lock_pan), clock.pan, -60f, 60f, usual = 0f, says = ::degrees) { change { c -> c.copy(pan = it) } }
    Strip { Chip(stringResource(R.string.lock_straight), false, Role.Button) { change { c -> c.copy(x = 0.5f, turn = 0f, lean = 0f, tilt = 0f, pan = 0f) } } }
}

@Composable
private fun DateTab(clock: Clock, light: Color, accent: Color, inks: app.cosmic.lock.ClockPainter.Inks, change: ((Clock) -> Clock) -> Unit, pick: (Picking) -> Unit) {
    Choices(
        stringResource(R.string.lock_date_place),
        listOf(LockLook.Place.ABOVE to stringResource(R.string.lock_above), LockLook.Place.BELOW to stringResource(R.string.lock_below), LockLook.Place.NONE to stringResource(R.string.lock_none)), clock.dateAt,
    ) { change { c -> c.copy(dateAt = it) } }
    if (clock.dateAt != LockLook.Place.NONE) {
        // Each is written as it will look today.
        Choices(stringResource(R.string.lock_date_format), LockLook.DateLine.entries.map { it to app.cosmic.lock.Moment.dateOf(it, false) }, clock.date) { change { c -> c.copy(date = it) } }
    }
    Line(stringResource(R.string.lock_words), stringResource(R.string.lock_words_hint), clock.words) { change { c -> c.copy(words = it) } }
    ColourRow(
        stringResource(R.string.lock_colour), clock.dateColour, light, accent,
        onPick = { pick(Picking(R.string.lock_colour, inks.of(clock.dateColour)) { next -> change { c -> c.copy(dateColour = next) } }) },
    ) { change { c -> c.copy(dateColour = it) } }
    Spacer(Modifier.height(12.dp))
    Rail(stringResource(R.string.lock_size), clock.dateSize) { change { c -> c.copy(dateSize = it) } }
    Rail(stringResource(R.string.lock_distance), clock.dateGap) { change { c -> c.copy(dateGap = it) } }
    Toggle(stringResource(R.string.lock_caps), clock.caps) { change { c -> c.copy(caps = it) } }
}

@Composable
private fun PictureTab(look: LockLook, onCut: () -> Unit, change: (LockLook) -> Unit) {
    Spacer(Modifier.height(10.dp))
    if (look.scene == LockScenes.PHOTO) {
        Headline(stringResource(R.string.lock_cut))
        Strip { Chip(stringResource(R.string.lock_cut_choose), false, Role.Button, onCut) }
    }
    Toggle(stringResource(R.string.lock_depth), look.depth, stringResource(R.string.lock_depth_line)) { change(look.copy(depth = it)) }
    Rail(stringResource(R.string.lock_sway), look.sway) { change(look.copy(sway = it)) }
    Rail(stringResource(R.string.lock_clock_sway), look.clockSway) { change(look.copy(clockSway = it)) }
    Rail(stringResource(R.string.lock_dim), look.dim) { change(look.copy(dim = it)) }
    Rail(stringResource(R.string.lock_blur), look.blur) { change(look.copy(blur = it)) }
    Rail(stringResource(R.string.lock_dye), look.dye) { change(look.copy(dye = it)) }
    Choices(
        stringResource(R.string.lock_dust),
        listOf(
            LockLook.Dust.NONE to stringResource(R.string.lock_none), LockLook.Dust.MOTES to stringResource(R.string.lock_dust_motes), LockLook.Dust.EMBERS to stringResource(R.string.lock_dust_embers),
            LockLook.Dust.SNOW to stringResource(R.string.lock_dust_snow), LockLook.Dust.STARS to stringResource(R.string.lock_dust_stars),
        ),
        look.dust,
    ) { change(look.copy(dust = it)) }
}

@Composable
private fun AodFace(aod: Aod, change: ((Aod) -> Aod) -> Unit) {
    Choices(
        stringResource(R.string.lock_aod_style),
        listOf(
            LockLook.Style.SAME to stringResource(R.string.lock_aod_same), LockLook.Style.THIN to stringResource(R.string.lock_aod_thin), LockLook.Style.ORBIT to stringResource(R.string.lock_aod_orbit),
            LockLook.Style.EDGE to stringResource(R.string.lock_aod_edge), LockLook.Style.DIAL to stringResource(R.string.lock_aod_dial), LockLook.Style.ARC to stringResource(R.string.lock_aod_arc),
            LockLook.Style.WORDS to stringResource(R.string.lock_aod_words), LockLook.Style.SMALL to stringResource(R.string.lock_aod_small),
        ),
        aod.style,
    ) { change { a -> a.copy(style = it) } }
    if (aod.style == LockLook.Style.SAME) {
        Words(stringResource(R.string.lock_aod_same_line), 14, isQuiet = true, modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp))
    } else {
        Spacer(Modifier.height(12.dp))
        Rail(stringResource(R.string.lock_size), aod.size) { change { a -> a.copy(size = it) } }
    }
    Rail(stringResource(R.string.lock_aod_picture), aod.picture) { change { a -> a.copy(picture = it) } }
}

@Composable
private fun AodLight(aod: Aod, light: Color, accent: Color, change: ((Aod) -> Aod) -> Unit, pick: (Picking) -> Unit) {
    val inks = app.cosmic.lock.ClockPainter.Inks(android.graphics.Color.WHITE, android.graphics.Color.WHITE)
    ColourRow(
        stringResource(R.string.lock_colour), aod.colour, light, accent,
        onPick = { pick(Picking(R.string.lock_colour, inks.of(aod.colour)) { next -> change { a -> a.copy(colour = next) } }) },
    ) { change { a -> a.copy(colour = it) } }
    Spacer(Modifier.height(12.dp))
    Rail(stringResource(R.string.lock_aod_bright), aod.light, 0.2f, 1f, says = ::percent) { change { a -> a.copy(light = it) } }
    val minutes = listOf(0, 1, 5, 10, 30, 60)
    Choices(stringResource(R.string.lock_aod_dim), minutes.map { it to after(it) }, aod.dimAfter) { change { a -> a.copy(dimAfter = it) } }
}

@Composable
private fun AodShows(aod: Aod, change: ((Aod) -> Aod) -> Unit) {
    Choices(
        stringResource(R.string.lock_aod_music),
        listOf(LockLook.Music.LINE to stringResource(R.string.lock_music_line), LockLook.Music.WAVE to stringResource(R.string.lock_music_wave), LockLook.Music.NONE to stringResource(R.string.lock_none)), aod.music,
    ) { change { a -> a.copy(music = it) } }
    Line(stringResource(R.string.lock_words), stringResource(R.string.lock_words_hint), aod.words) { change { a -> a.copy(words = it) } }
    Spacer(Modifier.height(8.dp))
    Toggle(stringResource(R.string.lock_aod_date), aod.date) { change { a -> a.copy(date = it) } }
    Toggle(stringResource(R.string.lock_aod_battery), aod.battery) { change { a -> a.copy(battery = it) } }
    Toggle(stringResource(R.string.lock_aod_notes), aod.notes) { change { a -> a.copy(notes = it) } }
}

@Composable
private fun AodRest(aod: Aod, change: ((Aod) -> Aod) -> Unit) {
    val context = LocalContext.current
    Choices(stringResource(R.string.lock_aod_sleep), listOf(0, 5, 10, 30, 60, 180).map { it to after(it) }, aod.sleepAfter) { change { a -> a.copy(sleepAfter = it) } }
    Headline(stringResource(R.string.lock_aod_dark))
    val isOn = aod.darkFrom != aod.darkUntil
    fun time(minute: Int) = DateFormat.getTimeFormat(context).format(java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, minute / 60); set(java.util.Calendar.MINUTE, minute % 60) }.time)
    fun ask(at: Int, put: (Int) -> Unit) = TimePickerDialog(context, { _, hour, minute -> put(hour * 60 + minute) }, at / 60, at % 60, DateFormat.is24HourFormat(context)).show()
    Toggle(stringResource(R.string.lock_aod_dark_on), isOn) { on -> change { a -> if (on) a.copy(darkFrom = 23 * 60, darkUntil = 7 * 60) else a.copy(darkFrom = 0, darkUntil = 0) } }
    if (isOn) {
        Strip {
            Chip(stringResource(R.string.lock_aod_from, time(aod.darkFrom)), false, Role.Button) { ask(aod.darkFrom) { next -> change { a -> a.copy(darkFrom = next) } } }
            Chip(stringResource(R.string.lock_aod_until, time(aod.darkUntil)), false, Role.Button) { ask(aod.darkUntil) { next -> change { a -> a.copy(darkUntil = next) } } }
        }
    }
}

@Composable
private fun after(minutes: Int): String {
    val context = LocalContext.current
    if (minutes == 0) return stringResource(R.string.lock_never)
    val measure = if (minutes % 60 == 0) android.icu.util.Measure(minutes / 60, android.icu.util.MeasureUnit.HOUR) else android.icu.util.Measure(minutes, android.icu.util.MeasureUnit.MINUTE)
    return android.icu.text.MeasureFormat.getInstance(context.resources.configuration.locales[0], android.icu.text.MeasureFormat.FormatWidth.SHORT).formatMeasures(measure)
}

private fun degrees(value: Float) = "${value.roundToInt()}°"

private fun percent(value: Float): String = java.text.NumberFormat.getPercentInstance().format(value.toDouble())

private fun times(value: Float): String = java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(value.toDouble()) + "×"
