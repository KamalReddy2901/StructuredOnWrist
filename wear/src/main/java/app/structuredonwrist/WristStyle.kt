package app.structuredonwrist

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text

internal val ink = Color(0xFF160F16)
internal val blush = Color(0xFFFFA99F)
internal val fog = Color(0xFFD3BBC7)
internal val paper = Color(0xFFFFF2F6)
internal val panel = Color(0xFF30212D)
internal val rail = Color(0xFF684556)
internal val wine = Color(0xFF351822)

private val wristColors = ColorScheme(
    primary = blush, onPrimary = wine,
    primaryContainer = Color(0xFF623743), onPrimaryContainer = paper,
    background = ink, onBackground = paper,
    surfaceContainer = panel, onSurface = paper, onSurfaceVariant = fog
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
        destructive -> wristColors.primaryContainer
        else -> panel
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = (if (compact) modifier else modifier.fillMaxWidth(0.77f)).heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = surface,
            contentColor = if (primary) wine else paper,
            disabledContainerColor = lerp(ink, surface, 0.42f),
            disabledContentColor = fog
        ),
        content = content
    )
}

@Composable
internal fun TaskMedallion(
    symbol: String,
    accent: Color,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    done: Boolean = false
) {
    Box(modifier.size(34.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 2.dp.toPx()
            val edge = stroke / 2
            drawCircle(ink)
            drawCircle(lerp(ink, accent, if (done) 0.16f else 0.26f), radius = size.minDimension / 2 - edge)
            drawCircle(lerp(rail, accent, if (done) 0.2f else 0.55f), style = Stroke(stroke))
            progress?.let {
                drawArc(accent, -90f, it.coerceIn(0f, 1f) * 360f, useCenter = false,
                    topLeft = Offset(edge, edge),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        Text(if (done) "✓" else symbol, color = if (done) fog else accent,
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun SectionLabel(label: String) {
    Text(label, modifier = Modifier.fillMaxWidth(0.74f), color = blush,
        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
}
