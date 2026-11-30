package app.structuredonwrist

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.Typography
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// Shared with CraftOnWrist: a Nothing-inspired OLED system. Black canvas, neutral greys,
// one red reserved for "now" and attention. Primary actions are white pills with mono text.
internal val ink = Color(0xFF000000)          // canvas
internal val panel = Color(0xFF141414)        // surface
internal val panelHigh = Color(0xFF1E1E1E)    // raised / active surface
internal val rail = Color(0xFF2A2A2A)         // lines and the timeline rail
internal val unlit = Color(0xFF262626)        // unlit dots in rings and meters
internal val gridDot = Color(0xFF1A1A1A)      // background dot grid
internal val paper = Color(0xFFF2F2F2)        // primary text, lit dots
internal val fog = Color(0xFF8E8E8E)          // secondary text
internal val smoke = Color(0xFF585858)        // tertiary text
internal val blush = Color(0xFFF0282D)        // the one red: now, live progress, attention
internal val wine = Color(0xFF2A0B0C)         // destructive container

/** Doto at ROND 100, weight 900: numerals and screen headlines. */
internal val dotMatrix = FontFamily(Font(R.font.doto_black, FontWeight.Black))
/** Space Mono bold: uppercase tracked labels, times and values. */
internal val mono = FontFamily(Font(R.font.space_mono_bold, FontWeight.Bold))
/** Space Grotesk: body and task titles. */
internal val grotesk = FontFamily(
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

/** Small uppercase, tracked mono label used for overlines, section headers and metadata. */
internal val overline = TextStyle(fontFamily = mono, fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)

/** Mono figures for times and durations so they line up and do not jitter. */
internal val figures = TextStyle(fontFamily = mono, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)

/** Dot-matrix headline style. */
internal fun dotHeadline(size: Int = 24) = TextStyle(fontFamily = dotMatrix, fontSize = size.sp, fontWeight = FontWeight.Black,
    letterSpacing = 0.5.sp, lineHeight = (size * 1.05f).sp)

private val wristColors = ColorScheme(
    primary = paper, primaryDim = fog, onPrimary = ink,
    primaryContainer = wine, onPrimaryContainer = blush,
    secondary = paper, onSecondary = ink,
    secondaryContainer = panel, onSecondaryContainer = paper,
    secondaryDim = fog,
    tertiary = blush, tertiaryDim = smoke, onTertiary = ink,
    tertiaryContainer = panel, onTertiaryContainer = paper,
    background = ink, onBackground = paper,
    surfaceContainerLow = panel, surfaceContainer = panel, surfaceContainerHigh = panelHigh,
    onSurface = paper, onSurfaceVariant = fog,
    outline = rail, outlineVariant = rail,
    error = blush, onError = ink, errorContainer = wine, onErrorContainer = blush
)

private val wristTypography = Typography().let { base ->
    Typography(
        arcLarge = base.arcLarge.copy(fontFamily = grotesk),
        arcMedium = base.arcMedium.copy(fontFamily = grotesk),
        arcSmall = base.arcSmall.copy(fontFamily = grotesk),
        displayLarge = base.displayLarge.copy(fontFamily = grotesk),
        displayMedium = base.displayMedium.copy(fontFamily = grotesk),
        displaySmall = base.displaySmall.copy(fontFamily = grotesk),
        titleLarge = base.titleLarge.copy(fontFamily = grotesk),
        titleMedium = base.titleMedium.copy(fontFamily = grotesk),
        titleSmall = base.titleSmall.copy(fontFamily = grotesk),
        labelLarge = base.labelLarge.copy(fontFamily = grotesk),
        labelMedium = base.labelMedium.copy(fontFamily = grotesk),
        labelSmall = base.labelSmall.copy(fontFamily = grotesk),
        bodyLarge = base.bodyLarge.copy(fontFamily = grotesk),
        bodyMedium = base.bodyMedium.copy(fontFamily = grotesk),
        bodySmall = base.bodySmall.copy(fontFamily = grotesk),
        bodyExtraSmall = base.bodyExtraSmall.copy(fontFamily = grotesk),
        numeralExtraLarge = base.numeralExtraLarge.copy(fontFamily = grotesk),
        numeralLarge = base.numeralLarge.copy(fontFamily = grotesk),
        numeralMedium = base.numeralMedium.copy(fontFamily = grotesk),
        numeralSmall = base.numeralSmall.copy(fontFamily = grotesk),
        numeralExtraSmall = base.numeralExtraSmall.copy(fontFamily = grotesk),
    )
}

@Composable
internal fun WristTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = wristColors, typography = wristTypography, content = content)
}

/** The faint Nothing dot grid behind every screen. */
internal fun Modifier.dotGrid(): Modifier = drawBehind {
    drawRect(ink)
    val step = 12.dp.toPx()
    val radius = 0.6.dp.toPx()
    val offsetX = (size.width % step) / 2
    val offsetY = (size.height % step) / 2
    var y = offsetY
    while (y <= size.height) {
        var x = offsetX
        while (x <= size.width) {
            drawCircle(gridDot, radius, Offset(x, y))
            x += step
        }
        y += step
    }
}

@Composable
internal fun WristButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    primary: Boolean = false,
    destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val surface = when {
        primary -> paper
        destructive -> wine
        else -> panel
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = (if (compact) modifier else modifier.fillMaxWidth(0.8f)).heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = surface,
            contentColor = when {
                primary -> ink
                destructive -> blush
                else -> paper
            },
            disabledContainerColor = lerp(ink, surface, 0.4f),
            disabledContentColor = smoke
        ),
        content = content
    )
}

/** Primary action label: uppercase mono, as on Nothing's white pills. */
@Composable
internal fun ActionLabel(text: String, color: Color = Color.Unspecified) {
    Text(text.uppercase(), style = overline.copy(fontSize = 12.sp, letterSpacing = 1.2.sp), color = color, maxLines = 1)
}

/** A settings-style row: a label with its current value underneath in mono. */
@Composable
internal fun ValueButton(
    label: String,
    value: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    glyph: Glyph? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(0.86f),
        colors = ButtonDefaults.buttonColors(
            containerColor = panel, contentColor = paper, secondaryContentColor = fog, iconColor = fog,
            disabledContainerColor = lerp(ink, panel, 0.5f), disabledContentColor = smoke,
            disabledSecondaryContentColor = smoke
        ),
        icon = glyph?.let { { GlyphIcon(it, if (enabled) fog else smoke) } },
        secondaryLabel = { Text(value.uppercase(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = overline) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium) }
    )
}

/** On/off row with a Nothing-style pill switch: one dot that slides and lights red when on. */
@Composable
internal fun WristSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit, detail: String? = null) {
    val haptics = LocalHapticFeedback.current
    Button(
        onClick = {
            haptics.performHapticFeedback(if (checked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
            onChange(!checked)
        },
        modifier = Modifier.fillMaxWidth(0.86f).semantics {
            role = Role.Switch
            stateDescription = if (checked) "On" else "Off"
        },
        colors = ButtonDefaults.buttonColors(containerColor = if (checked) panelHigh else panel, contentColor = paper,
            secondaryContentColor = fog),
        secondaryLabel = detail?.let { { Text(it.uppercase(), style = overline, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        label = {
            Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            DotSwitch(checked)
        }
    )
}

@Composable
internal fun DotSwitch(checked: Boolean) {
    val x by animateDpAsState(if (checked) 14.dp else 2.dp, label = "dot")
    val dot by animateColorAsState(if (checked) blush else smoke, label = "dotColor")
    Box(Modifier.padding(start = 6.dp).size(30.dp, 18.dp)
        .border(1.2.dp, if (checked) fog else rail, CircleShape)) {
        Box(Modifier.offset(x = x, y = 3.dp).size(12.dp).background(dot, CircleShape))
    }
}

/** Quiet, container-less action for Back/Cancel at the end of a list. */
@Composable
internal fun QuietButton(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth(0.7f),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent, contentColor = fog,
            disabledContainerColor = Color.Transparent, disabledContentColor = smoke
        ),
    ) {
        Text(label.uppercase(), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 2,
            style = overline.copy(fontSize = 11.sp))
    }
}

@Composable
internal fun RoundButton(
    glyph: Glyph, description: String, onClick: () -> Unit,
    enabled: Boolean = true, accent: Boolean = false, size: Dp = 44.dp
) {
    FilledTonalIconButton(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.size(size),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (accent) paper else panel,
            contentColor = if (accent) ink else paper,
            disabledContainerColor = lerp(ink, panel, 0.5f),
            disabledContentColor = smoke
        )
    ) { GlyphIcon(glyph, if (!enabled) smoke else if (accent) ink else paper, description = description) }
}

@Composable
internal fun SectionLabel(label: String, attention: Boolean = false) {
    ListHeader(Modifier.fillMaxWidth(0.8f), contentColor = fog, contentPadding = PaddingValues(top = 12.dp, bottom = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(4.dp).background(if (attention) blush else smoke, CircleShape))
            Text(label.uppercase(), style = overline, color = fog)
        }
    }
}

/**
 * Glyph-style ring of dots. Elapsed dots are lit white, the leading dot is red, the rest are unlit.
 * Used around the bezel on Now & Next and around the active task's medallion.
 */
@Composable
internal fun DotRing(progress: Float, modifier: Modifier = Modifier, count: Int = 60, dot: Dp = 2.2.dp, inset: Dp = 4.dp) {
    Canvas(modifier) { drawDotRing(progress, count, dot.toPx() / 2, inset.toPx()) }
}

internal fun DrawScope.drawDotRing(progress: Float, count: Int, radius: Float, inset: Float) {
    val center = Offset(size.width / 2, size.height / 2)
    val ring = size.minDimension / 2 - inset - radius
    val lit = floor(progress.coerceIn(0f, 1f) * count).toInt()
    for (i in 0 until count) {
        val angle = -PI / 2 + 2 * PI * i / count
        val color = when {
            i < lit -> paper
            i == lit && progress < 1f -> blush
            else -> unlit
        }
        drawCircle(color, if (i == lit) radius * 1.35f else radius,
            Offset(center.x + ring * cos(angle).toFloat(), center.y + ring * sin(angle).toFloat()))
    }
}

/** A row of dots used as a compact meter (Nothing widgets use these instead of bars). */
@Composable
internal fun DotMeter(filled: Int, total: Int, modifier: Modifier = Modifier, dot: Dp = 5.dp) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(dot * 0.7f), verticalAlignment = Alignment.CenterVertically) {
        repeat(total) { i -> Box(Modifier.size(dot).background(if (i < filled) paper else unlit, CircleShape)) }
    }
}

/** Three dots that pulse in turn while something is loading. */
@Composable
internal fun BusyDots(modifier: Modifier = Modifier, color: Color = fog) {
    val transition = rememberInfiniteTransition(label = "busy")
    val phase by transition.animateFloat(0f, 3f, infiniteRepeatable(tween(900), RepeatMode.Restart), label = "phase")
    Row(modifier.semantics { contentDescription = "Loading" }, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i ->
            val on = phase.toInt() == i
            Box(Modifier.size(5.dp).background(if (on) color else unlit, CircleShape))
        }
    }
}

@Composable
internal fun TaskMedallion(
    symbol: String,
    accent: Color,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    done: Boolean = false,
    size: Dp = 32.dp,
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 1.2.dp.toPx()
            if (progress != null) {
                drawCircle(ink)
                drawDotRing(progress, 20, 1.1.dp.toPx(), 0.6.dp.toPx())
            } else {
                drawCircle(ink)
                drawCircle(if (done) rail else lerp(ink, accent, 0.5f), radius = this.size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
            }
        }
        if (done) GlyphIcon(Glyph.Check, smoke, size = 14.dp)
        else Text(symbol, color = accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
    }
}

/** Monoline icon set, drawn rather than shipped, so the app has one consistent stroke weight. */
internal enum class Glyph { Plus, Left, Right, Refresh, Settings, Inbox, Today, Now, Check, Repeat, Clock, Trash, Pencil, Bell, Sync, Eye }

@Composable
internal fun GlyphIcon(glyph: Glyph, tint: Color, size: Dp = 20.dp, description: String? = null) {
    Box(Modifier.size(size).let { m ->
        if (description != null) m.then(Modifier.semanticsDescription(description)) else m
    }) {
        Canvas(Modifier.matchParentSize().padding(1.dp)) { drawGlyph(glyph, tint) }
    }
}

private fun Modifier.semanticsDescription(text: String) = semantics { contentDescription = text }

private fun DrawScope.drawGlyph(glyph: Glyph, tint: Color) {
    val w = size.width
    val s = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(w * x, w * y)
    fun line(a: Offset, b: Offset) = drawLine(tint, a, b, s.width, StrokeCap.Round)
    fun path(points: List<Offset>) = drawPath(Path().apply {
        moveTo(points[0].x, points[0].y); points.drop(1).forEach { lineTo(it.x, it.y) }
    }, tint, style = s)
    when (glyph) {
        Glyph.Plus -> { line(p(.5f, .18f), p(.5f, .82f)); line(p(.18f, .5f), p(.82f, .5f)) }
        Glyph.Left -> path(listOf(p(.62f, .2f), p(.32f, .5f), p(.62f, .8f)))
        Glyph.Right -> path(listOf(p(.38f, .2f), p(.68f, .5f), p(.38f, .8f)))
        Glyph.Check -> path(listOf(p(.2f, .52f), p(.42f, .74f), p(.82f, .3f)))
        Glyph.Refresh, Glyph.Sync -> {
            drawArc(tint, -60f, 290f, false, topLeft = p(.18f, .18f), size = Size(w * .64f, w * .64f), style = s)
            path(listOf(p(.62f, .1f), p(.76f, .23f), p(.6f, .34f)))
        }
        Glyph.Repeat -> {
            path(listOf(p(.2f, .58f), p(.2f, .36f), p(.78f, .36f))); path(listOf(p(.66f, .24f), p(.78f, .36f), p(.66f, .48f)))
            path(listOf(p(.8f, .42f), p(.8f, .64f), p(.22f, .64f))); path(listOf(p(.34f, .76f), p(.22f, .64f), p(.34f, .52f)))
        }
        Glyph.Settings -> {
            line(p(.18f, .3f), p(.82f, .3f)); line(p(.18f, .7f), p(.82f, .7f))
            drawCircle(ink, w * .09f, p(.36f, .3f)); drawCircle(tint, w * .09f, p(.36f, .3f), style = s)
            drawCircle(ink, w * .09f, p(.64f, .7f)); drawCircle(tint, w * .09f, p(.64f, .7f), style = s)
        }
        Glyph.Inbox -> {
            path(listOf(p(.16f, .52f), p(.16f, .8f), p(.84f, .8f), p(.84f, .52f)))
            path(listOf(p(.16f, .52f), p(.36f, .52f), p(.42f, .62f), p(.58f, .62f), p(.64f, .52f), p(.84f, .52f)))
            path(listOf(p(.26f, .52f), p(.32f, .22f), p(.68f, .22f), p(.74f, .52f)))
        }
        Glyph.Today -> {
            drawRoundRect(tint, topLeft = p(.16f, .22f), size = Size(w * .68f, w * .6f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * .1f), style = s)
            line(p(.16f, .4f), p(.84f, .4f)); line(p(.34f, .14f), p(.34f, .28f)); line(p(.66f, .14f), p(.66f, .28f))
            drawCircle(tint, w * .05f, p(.5f, .6f))
        }
        Glyph.Now, Glyph.Clock -> {
            drawCircle(tint, w * .34f, p(.5f, .5f), style = s)
            path(listOf(p(.5f, .3f), p(.5f, .5f), p(.64f, .6f)))
        }
        Glyph.Trash -> {
            line(p(.18f, .28f), p(.82f, .28f)); path(listOf(p(.4f, .28f), p(.42f, .16f), p(.58f, .16f), p(.6f, .28f)))
            path(listOf(p(.26f, .28f), p(.31f, .84f), p(.69f, .84f), p(.74f, .28f)))
        }
        Glyph.Pencil -> {
            path(listOf(p(.22f, .78f), p(.26f, .6f), p(.64f, .22f), p(.78f, .36f), p(.4f, .74f), p(.22f, .78f)))
        }
        Glyph.Bell -> {
            path(listOf(p(.26f, .68f), p(.3f, .44f))); path(listOf(p(.74f, .68f), p(.7f, .44f)))
            drawArc(tint, 180f, 180f, false, topLeft = p(.3f, .22f), size = Size(w * .4f, w * .44f), style = s)
            line(p(.2f, .68f), p(.8f, .68f)); line(p(.44f, .82f), p(.56f, .82f))
        }
        Glyph.Eye -> {
            drawOval(tint, topLeft = p(.14f, .3f), size = Size(w * .72f, w * .4f), style = s)
            drawCircle(tint, w * .08f, p(.5f, .5f))
        }
    }
}


@Composable
internal fun Overline(text: String, color: Color = fog, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = overline, color = color, modifier = modifier, maxLines = 1)
}
