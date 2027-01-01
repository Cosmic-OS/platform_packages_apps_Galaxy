/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy.lock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.glass.GlassKind
import app.cosmic.glass.glass
import app.cosmic.hue.planetOf
import app.cosmic.lock.LockLook
import app.cosmic.world.Face
import app.cosmic.world.PhoneTheme
import java.text.NumberFormat
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.graphics.RectF
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import app.cosmic.glass.KnobGlass
import kotlin.math.abs

internal val LocalTheme = staticCompositionLocalOf { PhoneTheme.of(null) }

internal val BODY: FontFamily = Face(app.cosmic.R.font.cosmic_jost, 400, 16f, variable = true).family
internal val STRONG: FontFamily = Face(app.cosmic.R.font.cosmic_jost, 550, 16f, variable = true).family

private val INK = Color(0xFFF7F5F2)
private val QUIET = Color(0xB8F7F5F2)

/** The editor always lies on a dark picture, so its glass is dark by day as well. */
@Composable
internal fun Modifier.sheetGlass(corner: Int, kind: GlassKind = GlassKind.SHEET): Modifier {
    val sheet = LocalTheme.current.at(true).world.sheet
    return glass(corner.dp, Color(sheet.red * 0.45f, sheet.green * 0.45f, sheet.blue * 0.5f, 0.42f), kind, plain = Color(0xF0121218))
}

@Composable
internal fun Words(text: String, size: Int = 15, isStrong: Boolean = false, isQuiet: Boolean = false, colour: Color? = null, modifier: Modifier = Modifier) = BasicText(
    text, modifier, style = TextStyle(color = colour ?: if (isQuiet) QUIET else INK, fontSize = size.sp, fontFamily = if (isStrong) STRONG else BODY),
    maxLines = 2, overflow = TextOverflow.Ellipsis,
)

/** Something to choose among others beside it. */
@Composable
internal fun Chip(text: String, isChosen: Boolean, role: Role = Role.RadioButton, onClick: () -> Unit) {
    val theme = LocalTheme.current
    val row = LocalRow.current
    val touch = remember { MutableInteractionSource() }
    var from by remember { mutableIntStateOf(0) }
    var width by remember { mutableIntStateOf(0) }
    val margins = with(LocalDensity.current) { (ROW_MARGIN * 2).roundToPx() }
    // One that is cut off at the end of its row comes in whole. Only the row moves for it, not the page.
    LaunchedEffect(isChosen, row) {
        if (!isChosen || row == null) return@LaunchedEffect
        withFrameNanos { }
        val edge = from + width + margins - row.viewportSize
        if (from < row.value) row.animateScrollTo(from) else if (edge > row.value) row.animateScrollTo(edge)
    }
    Box(
        Modifier.onPlaced { from = it.positionInParent().x.toInt(); width = it.size.width }.heightIn(min = 44.dp)
            .then(if (isChosen) Modifier.glass(22.dp, theme.accent, GlassKind.CHOSEN, plain = theme.accent, touch = touch) else Modifier.drawBehind { drawRoundRect(Color(0x1FFFFFFF), cornerRadius = CornerRadius(size.height / 2)) })
            .selectable(isChosen, touch, LocalIndication.current, role = role, onClick = onClick).padding(horizontal = 17.dp),
        contentAlignment = Alignment.Center,
    ) { Words(text, 15, isStrong = isChosen, colour = if (isChosen) theme.onAccent else null) }
}

/** The room at both ends of a row. */
private val ROW_MARGIN = 20.dp

/** The row that a [Chip] stands in. */
private val LocalRow = staticCompositionLocalOf<ScrollState?> { null }

/** A row that goes on to the side. */
@Composable
internal fun Strip(content: @Composable RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    CompositionLocalProvider(LocalRow provides scroll) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = ROW_MARGIN, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }
}

@Composable
internal fun Headline(text: String) = Words(text, 14, isStrong = true, isQuiet = true, modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 8.dp))

/** Choices with a headline of their own. */
@Composable
internal fun <T> Choices(title: String, all: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    Headline(title)
    Strip { all.forEach { (value, name) -> Chip(name, value == chosen) { onChoose(value) } } }
}

/** A number between [from] and [to]. [usual] has a mark on the rail, and the knob is drawn to it. */
@Composable
internal fun Rail(title: String, value: Float, from: Float = 0f, to: Float = 1f, usual: Float? = null, says: (Float) -> String = { NumberFormat.getPercentInstance().format((it - from) / (to - from)) }, onChange: (Float) -> Unit) {
    val theme = LocalTheme.current
    val change by rememberUpdatedState(onChange)
    val isFlipped = LocalLayoutDirection.current == LayoutDirection.Rtl
    val glass = remember { KnobGlass() }
    var isHeld by remember { mutableStateOf(false) }
    var isDragged by remember { mutableStateOf(false) }
    val clear by animateFloatAsState(if (isHeld) 1f else 0f, spring(0.6f, 500f), label = "drop")
    fun set(share: Float) {
        val at = (if (isFlipped) 1 - share else share).coerceIn(0f, 1f)
        val next = from + (to - from) * at
        change(if (usual != null && kotlin.math.abs(next - usual) < (to - from) * 0.018f) usual else next)
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp).semantics(mergeDescendants = true) {
            contentDescription = title
            stateDescription = says(value)
            progressBarRangeInfo = ProgressBarRangeInfo(value, from..to)
            setProgress { change(it.coerceIn(from, to)); true }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Words(title, 15, modifier = Modifier.weight(1f))
            Words(says(value), 14, isQuiet = true)
        }
        Canvas(
            Modifier.fillMaxWidth().height(36.dp)
                .pointerInput(isFlipped, from, to) {
                    detectTapGestures(
                        onPress = {
                            isHeld = true
                            // Whoever drags it takes over.
                            if (tryAwaitRelease() || !isDragged) isHeld = false
                        },
                    ) { set((it.x - 11.dp.toPx()) / (size.width - 22.dp.toPx())) }
                }
                .pointerInput(isFlipped, from, to) {
                    fun drop() {
                        isDragged = false
                        isHeld = false
                    }
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDragged = true
                            isHeld = true
                        },
                        onDragEnd = ::drop, onDragCancel = ::drop,
                    ) { touch, _ ->
                        touch.consume()
                        set((touch.position.x - 11.dp.toPx()) / (size.width - 22.dp.toPx()))
                    }
                },
        ) {
            val r = 11.dp.toPx()
            fun x(of: Float) = ((of - from) / (to - from)).coerceIn(0f, 1f).let { r + (if (isFlipped) 1 - it else it) * (size.width - 2 * r) }
            val y = size.height / 2
            val start = usual?.takeIf { it > from && it < to }?.let(::x) ?: x(from)
            drawLine(Color(0x33FFFFFF), Offset(r, y), Offset(size.width - r, y), 4.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(theme.accent, Offset(start, y), Offset(x(value), y), 4.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
            if (usual != null && usual > from && usual < to) drawCircle(Color(0xB3FFFFFF), 3.dp.toPx(), Offset(start, y))
            val drop = clear.coerceIn(0f, 1f)
            val at = x(value)
            drawCircle(Color(0x40000000), r + 1.5f.dp.toPx(), Offset(at, y + 1.dp.toPx()), alpha = 1f - drop)
            val rest = Color(0x33FFFFFF).toArgb()
            glass.draw(
                drawContext.canvas.nativeCanvas, at, y, r * 2, Color.White.toArgb(), drop, 0f,
                RectF(0f, y - 2.dp.toPx(), size.width, y + 2.dp.toPx()),
                (if (isFlipped) rest else theme.accent.toArgb()), (if (isFlipped) theme.accent.toArgb() else rest), at,
                RectF(-r, 0f, size.width + r, size.height), density,
            )
        }
    }
}

/** Something that is on or off. */
@Composable
internal fun Toggle(title: String, isOn: Boolean, line: String? = null, onChange: (Boolean) -> Unit) {
    val theme = LocalTheme.current
    val touch = remember { MutableInteractionSource() }
    val isPressed by touch.collectIsPressedAsState()
    val knob by animateFloatAsState(if (isOn) 1f else 0f, spring(0.75f, 420f), label = "switch")
    // It stays a drop until it has arrived.
    val clear by animateFloatAsState(if (isPressed || abs(knob - if (isOn) 1f else 0f) > 0.04f) 1f else 0f, spring(0.6f, 500f), label = "drop")
    val glass = remember { KnobGlass() }
    Row(
        Modifier.fillMaxWidth().toggleable(isOn, touch, LocalIndication.current, role = Role.Switch, onValueChange = onChange).padding(horizontal = 22.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Words(title)
            if (line != null) Words(line, 13, isQuiet = true)
        }
        Spacer(Modifier.width(14.dp))
        Canvas(Modifier.size(50.dp, 28.dp)) {
            val r = CornerRadius(size.height / 2)
            val share = knob.coerceIn(0f, 1f)
            val track = lerp(Color(0x33FFFFFF), theme.accent, share)
            drawRoundRect(track, cornerRadius = r)
            drawRoundRect(Color(0x4DFFFFFF), Offset(1f, 1f), Size(size.width - 2, size.height - 2), r, Stroke(1.dp.toPx()), alpha = 1f - share)
            val along = if (layoutDirection == LayoutDirection.Ltr) share else 1f - share
            val lane = RectF(0f, 0f, size.width, size.height)
            glass.draw(
                drawContext.canvas.nativeCanvas, size.height / 2 + (size.width - size.height) * along, size.height / 2, size.height - 8.dp.toPx(),
                lerp(Color.White, theme.onAccent, share).toArgb(), clear.coerceIn(0f, 1f), 0f, lane, track.toArgb(), track.toArgb(), 0f,
                RectF(lane).apply { inset(0f, -2.dp.toPx()) }, density,
            )
        }
    }
}

/** A colour as a planet: the one that follows the picture, the theme's, and one of somebody's own. */
@Composable
internal fun ColourRow(title: String, chosen: Int?, light: Color, accent: Color, none: String? = null, onNone: () -> Unit = {}, onPick: () -> Unit, onChoose: (Int) -> Unit) {
    Headline(title)
    Strip {
        if (none != null) Chip(none, chosen == null, onClick = onNone)
        Planet(stringResource(com.cosmic.galaxy.R.string.lock_colour_light), light, chosen == LockLook.LIGHT) { onChoose(LockLook.LIGHT) }
        Planet(stringResource(com.cosmic.galaxy.R.string.lock_colour_accent), accent, chosen == LockLook.ACCENT) { onChoose(LockLook.ACCENT) }
        val own = chosen?.takeIf { it != LockLook.LIGHT && it != LockLook.ACCENT }
        if (own != null) Planet(stringResource(com.cosmic.galaxy.R.string.lock_colour_own), Color(own), true, onPick)
        Chip(stringResource(com.cosmic.galaxy.R.string.lock_colour_pick), false, Role.Button, onPick)
    }
}

@Composable
private fun Planet(name: String, colour: Color, isChosen: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(46.dp).selectable(isChosen, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name }
        .drawBehind { if (isChosen) drawCircle(Color.White, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx())) }.padding(6.dp).planetOf(colour),
)

/** A line of somebody's own. */
@Composable
internal fun Line(title: String, hint: String, text: String, onChange: (String) -> Unit) {
    val theme = LocalTheme.current
    Headline(title)
    BasicTextField(
        text, { onChange(it.replace("\n", " ").take(LockLook.MOST_WORDS)) }, Modifier.fillMaxWidth().padding(horizontal = 20.dp).semantics { contentDescription = title },
        textStyle = TextStyle(color = INK, fontSize = 16.sp, fontFamily = BODY), singleLine = true, cursorBrush = SolidColor(theme.accent),
        decorationBox = { field ->
            Box(Modifier.heightIn(min = 48.dp).drawBehind { drawRoundRect(Color(0x1FFFFFFF), cornerRadius = CornerRadius(size.height / 2)) }.padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) Words(hint, 16, isQuiet = true)
                field()
            }
        },
    )
}

@Composable
internal fun Dressed(theme: PhoneTheme, content: @Composable () -> Unit) = CompositionLocalProvider(LocalTheme provides theme, content = content)
