package app.structuredonwrist

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.SwitchButtonDefaults
import androidx.wear.compose.material3.Text

// OLED palette: true black, neutral greys and a single signal accent.
// Task colours from Structured only appear as small marks (rings, dots, labels).
internal val ink = Color(0xFF000000)          // canvas
internal val panel = Color(0xFF151515)        // raised surface
internal val panelHigh = Color(0xFF202020)    // pressed / active surface
internal val rail = Color(0xFF2B2B2B)         // hairlines and timeline rail
internal val paper = Color(0xFFEDEDED)        // primary text
internal val fog = Color(0xFF8E8E8E)          // secondary text
internal val smoke = Color(0xFF585858)        // tertiary text, quiet marks
internal val blush = Color(0xFFFF4D2E)        // the one accent: now, primary, countdowns
internal val wine = Color(0xFF2A0D08)         // accent container (destructive)

internal val dotMatrix = FontFamily(Font(R.font.doto_bold, FontWeight.Bold))

/** Small uppercase, letter-spaced label used for overlines and section headers. */
internal val overline = TextStyle(fontSize = 11.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Medium)

/** Tabular figures so times and countdowns do not jitter. */
internal val figures = TextStyle(fontFeatureSettings = "tnum")

private val wristColors = ColorScheme(
    primary = blush, primaryDim = lerp(blush, ink, 0.25f), onPrimary = ink,
    primaryContainer = wine, onPrimaryContainer = blush,
    secondary = paper, onSecondary = ink,
    secondaryContainer = panel, onSecondaryContainer = paper,
    secondaryDim = fog,
    tertiary = fog, tertiaryDim = smoke, onTertiary = ink,
    tertiaryContainer = panel, onTertiaryContainer = paper,
    background = ink, onBackground = paper,
    surfaceContainerLow = panel, surfaceContainer = panel, surfaceContainerHigh = panelHigh,
    onSurface = paper, onSurfaceVariant = fog,
    outline = rail, outlineVariant = rail,
    error = blush, onError = ink, errorContainer = wine, onErrorContainer = blush
)

@Composable
internal fun WristTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = wristColors, content = content)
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
        primary -> blush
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
            disabledContainerColor = lerp(ink, surface, 0.5f),
            disabledContentColor = smoke
        ),
        content = content
    )
}

/** A settings-style row: a label with its current value underneath. */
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
        icon = glyph?.let { { GlyphIcon(it, fog) } },
        secondaryLabel = { Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis, style = figures) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    )
}

@Composable
internal fun WristSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit, detail: String? = null) {
    SwitchButton(
        checked = checked,
        onCheckedChange = onChange,
        modifier = Modifier.fillMaxWidth(0.86f),
        colors = SwitchButtonDefaults.switchButtonColors(
            checkedContainerColor = panelHigh, checkedContentColor = paper, checkedSecondaryContentColor = fog,
            checkedThumbColor = ink, checkedThumbIconColor = blush, checkedTrackColor = blush, checkedTrackBorderColor = blush,
            uncheckedContainerColor = panel, uncheckedContentColor = paper, uncheckedSecondaryContentColor = fog,
            uncheckedThumbColor = fog, uncheckedTrackColor = ink, uncheckedTrackBorderColor = smoke
        ),
        secondaryLabel = detail?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    )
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
    ) { Text(label, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 2) }
}

@Composable
internal fun RoundButton(
    glyph: Glyph, description: String, onClick: () -> Unit,
    enabled: Boolean = true, accent: Boolean = false, size: Dp = 44.dp
) {
    FilledTonalIconButton(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.size(size),
        onLongClickLabel = null,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (accent) blush else panel,
            contentColor = if (accent) ink else paper,
            disabledContainerColor = lerp(ink, panel, 0.5f),
            disabledContentColor = smoke
        )
    ) { GlyphIcon(glyph, if (!enabled) smoke else if (accent) ink else paper, description = description) }
}

@Composable
internal fun SectionLabel(label: String) {
    ListHeader(Modifier.fillMaxWidth(0.8f), contentColor = fog, contentPadding = PaddingValues(top = 10.dp, bottom = 2.dp)) {
        Text(label.uppercase(), style = overline, color = fog)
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
            val stroke = 1.5.dp.toPx()
            val edge = stroke / 2
            drawCircle(ink)
            drawCircle(if (done) smoke else lerp(ink, accent, 0.45f), radius = this.size.minDimension / 2 - edge, style = Stroke(stroke))
            progress?.let {
                drawArc(accent, -90f, it.coerceIn(0f, 1f) * 360f, useCenter = false,
                    topLeft = Offset(edge, edge),
                    size = Size(this.size.width - stroke, this.size.height - stroke),
                    style = Stroke(stroke * 1.6f, cap = StrokeCap.Round))
            }
        }
        if (done) GlyphIcon(Glyph.Check, fog, size = 14.dp)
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
