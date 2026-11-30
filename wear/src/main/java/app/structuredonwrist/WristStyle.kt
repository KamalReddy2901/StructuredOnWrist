package app.structuredonwrist

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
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
import kotlin.math.sin

// Nothing OS 5.0 system shared with CraftOnWrist (see DESIGN.md). True black, one #1B1B1B
// surface, white text at 100/50/18%, and red only for "now", attention and destructive actions.
// On/selected states invert to a white fill with black content; primary actions are never red.
internal val ink = Color(0xFF000000)          // background
internal val panel = Color(0xFF1B1B1B)        // surface: cards, list items, buttons
internal val panelHigh = Color(0xFF2A2A2A)    // pressed / raised surface
internal val rail = Color(0x1FFFFFFF)         // hairline, 12% white
internal val unlit = Color(0x24FFFFFF)        // unlit dots, 14% white
internal val paper = Color(0xFFFFFFFF)        // primary text, lit dots, active fill
internal val fog = Color(0x80FFFFFF)          // secondary text and captions, 50% white
internal val smoke = Color(0x2EFFFFFF)        // disabled only, 18% white (never body text)
internal val blush = Color(0xFFD71921)        // the signal red, 0-2 uses per screen
internal val wine = Color(0xFF2A0B0C)         // destructive container

/** Nothing's standard easing: fast out, gentle settle, no overshoot. */
internal val nothingEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
internal fun <T> micro() = tween<T>(100, easing = nothingEasing)
internal fun <T> standard() = tween<T>(200, easing = nothingEasing)
internal fun <T> screen() = tween<T>(300, easing = nothingEasing)

/** Doto (ROND 100, weight 700): one hero numeral per screen, never body text. */
internal val dotMatrix = FontFamily(Font(R.font.doto_hero, FontWeight.Bold))
/** Geist Mono: numbers, times and units. */
internal val mono = FontFamily(Font(R.font.geist_mono_500, FontWeight.Medium))
/** Geist: titles, body and labels. */
internal val geist = FontFamily(
    Font(R.font.geist_400, FontWeight.Normal),
    Font(R.font.geist_500, FontWeight.Medium),
    Font(R.font.geist_600, FontWeight.SemiBold),
)

/** Kicker: small uppercase label, +0.10em tracking, shown at 50% white. */
internal val overline = TextStyle(fontFamily = geist, fontSize = 11.sp, letterSpacing = 1.1.sp, fontWeight = FontWeight.Medium)

/** Values: Geist Mono for times, durations and counts. */
internal val figures = TextStyle(fontFamily = mono, fontWeight = FontWeight.Medium)

/** Screen title: Geist 16sp/600, slightly tight. */
internal val titleStyle = TextStyle(fontFamily = geist, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.16).sp)

/** Hero numeral in dot matrix. */
internal fun dotHeadline(size: Int = 44) = TextStyle(fontFamily = dotMatrix, fontSize = size.sp, fontWeight = FontWeight.Bold,
    lineHeight = (size * 1.05f).sp)

private val wristColors = ColorScheme(
    primary = paper, primaryDim = fog, onPrimary = ink,
    primaryContainer = wine, onPrimaryContainer = blush,
    secondary = paper, onSecondary = ink,
    secondaryContainer = panel, onSecondaryContainer = paper,
    secondaryDim = fog,
    tertiary = paper, tertiaryDim = fog, onTertiary = ink,
    tertiaryContainer = panel, onTertiaryContainer = paper,
    background = ink, onBackground = paper,
    surfaceContainerLow = panel, surfaceContainer = panel, surfaceContainerHigh = panelHigh,
    onSurface = paper, onSurfaceVariant = fog,
    outline = rail, outlineVariant = rail,
    error = blush, onError = ink, errorContainer = wine, onErrorContainer = blush
)

private val wristTypography = Typography().let { base ->
    Typography(
        arcLarge = base.arcLarge.copy(fontFamily = geist),
        arcMedium = base.arcMedium.copy(fontFamily = geist),
        arcSmall = base.arcSmall.copy(fontFamily = geist),
        displayLarge = base.displayLarge.copy(fontFamily = geist),
        displayMedium = base.displayMedium.copy(fontFamily = geist),
        displaySmall = base.displaySmall.copy(fontFamily = geist),
        titleLarge = base.titleLarge.copy(fontFamily = geist),
        titleMedium = base.titleMedium.copy(fontFamily = geist),
        titleSmall = base.titleSmall.copy(fontFamily = geist),
        labelLarge = base.labelLarge.copy(fontFamily = geist),
        labelMedium = base.labelMedium.copy(fontFamily = geist),
        labelSmall = base.labelSmall.copy(fontFamily = geist),
        bodyLarge = base.bodyLarge.copy(fontFamily = geist),
        bodyMedium = base.bodyMedium.copy(fontFamily = geist),
        bodySmall = base.bodySmall.copy(fontFamily = geist),
        bodyExtraSmall = base.bodyExtraSmall.copy(fontFamily = geist),
        numeralExtraLarge = base.numeralExtraLarge.copy(fontFamily = geist),
        numeralLarge = base.numeralLarge.copy(fontFamily = geist),
        numeralMedium = base.numeralMedium.copy(fontFamily = geist),
        numeralSmall = base.numeralSmall.copy(fontFamily = geist),
        numeralExtraSmall = base.numeralExtraSmall.copy(fontFamily = geist),
    )
}

@Composable
internal fun WristTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = wristColors, typography = wristTypography, content = content)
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
        shape = CircleShape,
        content = content
    )
}

/** Label for primary (white) actions: sentence case, Geist semibold. */
@Composable
internal fun ActionLabel(text: String, color: Color = Color.Unspecified) {
    Text(text, fontFamily = geist, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = color, maxLines = 1)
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
        secondaryLabel = { Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = fog) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium) }
    )
}

/** On/off row. On is an inversion: white track, black knob. */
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
        colors = ButtonDefaults.buttonColors(containerColor = panel, contentColor = paper, secondaryContentColor = fog),
        secondaryLabel = detail?.let { { Text(it, fontSize = 12.sp, color = fog, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        label = {
            Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            DotSwitch(checked)
        }
    )
}

@Composable
internal fun DotSwitch(checked: Boolean) {
    val x by animateDpAsState(if (checked) 14.dp else 2.dp, standard(), label = "knob")
    val track by animateColorAsState(if (checked) paper else ink, standard(), label = "track")
    val knob by animateColorAsState(if (checked) ink else fog, standard(), label = "knobColor")
    Box(Modifier.padding(start = 6.dp).size(30.dp, 18.dp).background(track, CircleShape)
        .border(1.2.dp, if (checked) paper else fog, CircleShape)) {
        Box(Modifier.offset(x = x, y = 3.dp).size(12.dp).background(knob, CircleShape))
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
        Text(label, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 2, fontSize = 14.sp)
    }
}

@Composable
internal fun RoundButton(
    glyph: Glyph, description: String, onClick: () -> Unit,
    enabled: Boolean = true, accent: Boolean = false, size: Dp = 48.dp, selected: Boolean = false,
) {
    // A selected destination is shown by inversion rather than by disabling it.
    val inverted = accent || selected
    FilledTonalIconButton(
        onClick = { if (!selected) onClick() }, enabled = enabled || selected,
        modifier = Modifier.size(size),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (inverted) paper else panel,
            contentColor = if (inverted) ink else paper,
            disabledContainerColor = lerp(ink, panel, 0.5f),
            disabledContentColor = smoke
        )
    ) { GlyphIcon(glyph, if (inverted) ink else if (!enabled) smoke else paper, description = description) }
}

@Composable
internal fun SectionLabel(label: String, attention: Boolean = false) {
    ListHeader(Modifier.fillMaxWidth(0.8f), contentColor = fog, contentPadding = PaddingValues(top = 12.dp, bottom = 2.dp)) {
        Text(label.uppercase(), style = overline, color = if (attention) blush else fog)
    }
}

/**
 * Glyph-style ring of 48 dots with a gap at the top for the clock. [lit] is the fraction of dots
 * shown at 100% white; the rest sit at 14%. For countdowns pass the remaining fraction so dots
 * extinguish one by one, like the Glyph Timer.
 */
@Composable
internal fun DotRing(lit: Float, modifier: Modifier = Modifier, count: Int = 48, dot: Dp = 2.4.dp, inset: Dp = 4.dp,
                     gap: Int = 7, flash: Float = 0f) {
    Canvas(modifier) { drawDotRing(lit, count, dot.toPx() / 2, inset.toPx(), gap, flash) }
}

internal fun DrawScope.drawDotRing(lit: Float, count: Int, radius: Float, inset: Float, gap: Int = 0, flash: Float = 0f) {
    val center = Offset(size.width / 2, size.height / 2)
    val ring = size.minDimension / 2 - inset - radius
    // Positions skipped around 12 o'clock leave room for the time text.
    val skip = gap / 2
    val visible = (0 until count).filter { i -> gap == 0 || (i > skip && i < count - skip) }
    val on = (lit.coerceIn(0f, 1f) * visible.size).let { kotlin.math.ceil(it - 0.0001f).toInt() }
    visible.forEachIndexed { index, i ->
        val angle = -PI / 2 + 2 * PI * i / count
        val base = if (index < on) paper else unlit
        drawCircle(lerp(base, paper, flash), radius,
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

/** A single breathing dot while something is waiting or syncing (1.6 s cycle). */
@Composable
internal fun BusyDots(modifier: Modifier = Modifier, color: Color = paper) {
    val transition = rememberInfiniteTransition(label = "breath")
    val alpha by transition.animateFloat(0.18f, 1f,
        infiniteRepeatable(tween(800, easing = nothingEasing), RepeatMode.Reverse), label = "alpha")
    Box(modifier.semantics { contentDescription = "Syncing" }.size(6.dp).background(color.copy(alpha = alpha), CircleShape))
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
                drawDotRing(1f - progress, 20, 1.1.dp.toPx(), 0.6.dp.toPx())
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
