package com.example.launcher_hyprland.ui.widgets

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.launcher_hyprland.data.ClockSource
import com.example.launcher_hyprland.data.Weather
import com.example.launcher_hyprland.data.WeatherKind
import com.example.launcher_hyprland.data.WeatherReport
import com.example.launcher_hyprland.data.WeatherSource
import com.example.launcher_hyprland.ui.LauncherStyle
import com.example.launcher_hyprland.ui.LauncherTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH)
private val dateFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)

/**
 * Widget « horloge météo » : l'heure, la date, et la météo actuelle (icône, température, mot).
 * Météo relue toutes les 30 min, seulement quand l'accueil est visible. Il faut la position approximative :
 * sans elle, un bouton « autoriser la position ». Toucher la météo (case active) ouvre l'appli Météo.
 */
@Composable
fun WeatherClockWidget(interactive: Boolean, onLongClick: () -> Unit) {
    if (LocalInspectionMode.current) {
        WeatherClockContent(
            LocalDateTime.of(2026, 11, 24, 14, 32),
            WeatherReport(Weather(12, 2, isDay = true, fetchedAt = 0L)),
            interactive = false,
            onLongClick = onLongClick,
            onAllow = {},
            onOpenApp = {},
        )
        return
    }
    val context = LocalContext.current
    val source = remember { WeatherSource(context.applicationContext) }
    val now by remember { ClockSource.minuteTicks() }.collectAsStateWithLifecycle(initialValue = LocalDateTime.now())

    // La boîte de permission ne cache pas l'accueil (pas d'arrêt/reprise du Flow) : on relance le Flow
    // nous-mêmes quand l'autorisation change.
    var granted by remember { mutableStateOf(source.hasPermission()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = source.hasPermission() }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = source.hasPermission()
    }
    val report by remember(granted) { source.updates() }.collectAsStateWithLifecycle(initialValue = null)

    WeatherClockContent(
        now,
        report,
        interactive = interactive,
        onLongClick = onLongClick,
        onAllow = { permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
        onOpenApp = source::openWeatherApp,
    )
}

@Composable
private fun WeatherClockContent(
    now: LocalDateTime,
    report: WeatherReport?,
    interactive: Boolean,
    onLongClick: () -> Unit,
    onAllow: () -> Unit,
    onOpenApp: () -> Unit,
) {
    ClockLayout(time = now.format(timeFormat), date = now.format(dateFormat)) { space ->
        WeatherLine(report, space, interactive, onLongClick, onAllow, onOpenApp)
    }
}

/** La ligne météo, à la hauteur donnée par [ClockLayout] ; case étroite : température sans le mot. */
@Composable
private fun WeatherLine(
    report: WeatherReport?,
    space: ClockExtraSpace,
    interactive: Boolean,
    onLongClick: () -> Unit,
    onAllow: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val colors = LauncherTheme.colors
    val weather = report?.weather
    val max = with(LocalDensity.current) { (space.lineHeight * LauncherStyle.clockTextRatio).toSp() }
    val textMax = if (max.value > LauncherStyle.textTiny.value) max else LauncherStyle.textTiny
    when {
        report == null -> Unit
        report.needsPermission && weather == null -> Pill(
            if (space.narrow) "météo ?" else "autoriser la position",
            on = true,
            enabled = interactive,
            onLongClick = onLongClick,
            onClick = onAllow,
        )
        weather == null ->
            MonoText(report.problem ?: "météo…", color = colors.muted, size = LauncherStyle.textSmall, maxLines = 1)
        else -> Row(
            Modifier.fillMaxWidth().widgetClickable(interactive, onLongClick, onOpenApp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeatherIcon(weather.kind, weather.isDay, Modifier.size(space.lineHeight))
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f)) {
                MonoText(
                    if (space.narrow) "${weather.temperature}°" else "${weather.temperature}° ${weather.kind.label}",
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth(),
                    autoSize = LauncherStyle.textTiny to textMax,
                )
            }
        }
    }
}

/**
 * Icône météo dessinée au trait, aux couleurs du thème (soleil/lune en accent, nuage en texte,
 * pluie/neige/éclair en accent2). Pas d'image : elle suit la palette et toutes les tailles.
 */
@Composable
fun WeatherIcon(kind: WeatherKind, isDay: Boolean, modifier: Modifier = Modifier) {
    val colors = LauncherTheme.colors
    val sky = colors.accent
    val cloud = colors.text
    val drops = colors.accent2
    val hole = colors.tile.copy(alpha = 1f) // masque ce qui passe derrière le nuage
    Canvas(modifier) {
        val s = size.minDimension
        val stroke = Stroke(width = s * 0.07f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        fun line(color: Color, a: Offset, b: Offset) = drawLine(color, a, b, stroke.width, StrokeCap.Round)

        when (kind) {
            WeatherKind.CLEAR -> if (isDay) sun(sky, p(0.5f, 0.5f), s * 0.2f, stroke) else moon(sky, p(0.5f, 0.5f), s * 0.28f, stroke)
            WeatherKind.PARTLY -> {
                if (isDay) sun(sky, p(0.36f, 0.36f), s * 0.14f, stroke) else moon(sky, p(0.38f, 0.36f), s * 0.2f, stroke)
                cloud(cloud, hole, s, dy = 0.08f, stroke)
            }
            WeatherKind.CLOUDY -> cloud(cloud, hole, s, dy = 0f, stroke)
            WeatherKind.FOG -> {
                cloud(cloud, hole, s, dy = -0.12f, stroke)
                line(drops, p(0.2f, 0.78f), p(0.8f, 0.78f))
                line(drops, p(0.3f, 0.92f), p(0.7f, 0.92f))
            }
            WeatherKind.DRIZZLE -> {
                cloud(cloud, hole, s, dy = -0.12f, stroke)
                for (x in listOf(0.36f, 0.52f, 0.68f)) line(drops, p(x, 0.8f), p(x - 0.02f, 0.86f))
            }
            WeatherKind.RAIN -> {
                cloud(cloud, hole, s, dy = -0.12f, stroke)
                for (x in listOf(0.36f, 0.52f, 0.68f)) line(drops, p(x, 0.76f), p(x - 0.06f, 0.94f))
            }
            WeatherKind.SNOW -> {
                cloud(cloud, hole, s, dy = -0.12f, stroke)
                for ((x, y) in listOf(0.34f to 0.8f, 0.52f to 0.9f, 0.7f to 0.8f)) drawCircle(drops, s * 0.04f, p(x, y))
            }
            WeatherKind.STORM -> {
                cloud(cloud, hole, s, dy = -0.12f, stroke)
                val bolt = Path().apply {
                    moveTo(0.56f * s, 0.66f * s)
                    lineTo(0.44f * s, 0.82f * s)
                    lineTo(0.56f * s, 0.82f * s)
                    lineTo(0.46f * s, 0.98f * s)
                }
                drawPath(bolt, drops, style = stroke)
            }
        }
    }
}

private fun DrawScope.sun(color: Color, center: Offset, r: Float, stroke: Stroke) {
    drawCircle(color, r, center, style = stroke)
    for (i in 0 until 8) {
        val angle = i * PI.toFloat() / 4f
        val dir = Offset(cos(angle), sin(angle))
        drawLine(color, center + dir * (r * 1.5f), center + dir * (r * 2.0f), stroke.width, StrokeCap.Round)
    }
}

/** Croissant : un disque moins un disque décalé. */
private fun DrawScope.moon(color: Color, center: Offset, r: Float, stroke: Stroke) {
    val full = Path().apply { addOval(Rect(center, r)) }
    val bite = Path().apply { addOval(Rect(center + Offset(r * 0.55f, -r * 0.35f), r * 0.85f)) }
    drawPath(Path.combine(PathOperation.Difference, full, bite), color, style = stroke)
}

/** Nuage : trois bosses sur une base arrondie, rempli de [fill] (cache le soleil) puis contourné. [dy] le décale. */
private fun DrawScope.cloud(color: Color, fill: Color, s: Float, dy: Float, stroke: Stroke) {
    fun circle(x: Float, y: Float, r: Float) = Path().apply { addOval(Rect(Offset(x * s, (y + dy) * s), r * s)) }
    val base = Path().apply {
        addRoundRect(
            RoundRect(
                Rect(0.16f * s, (0.5f + dy) * s, 0.86f * s, (0.74f + dy) * s),
                CornerRadius(0.12f * s),
            ),
        )
    }
    var shape = Path.combine(PathOperation.Union, base, circle(0.36f, 0.52f, 0.15f))
    shape = Path.combine(PathOperation.Union, shape, circle(0.56f, 0.44f, 0.2f))
    shape = Path.combine(PathOperation.Union, shape, circle(0.72f, 0.56f, 0.13f))
    drawPath(shape, fill)
    drawPath(shape, color, style = stroke)
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 220, heightDp = 180, showBackground = true, backgroundColor = 0xFF1E1E2E)
@Composable
private fun WeatherClockPreview() {
    LauncherTheme { Box(Modifier.fillMaxSize()) { WeatherClockWidget(interactive = false, onLongClick = {}) } }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 150, heightDp = 90, showBackground = true, backgroundColor = 0xFF1E1E2E)
@Composable
private fun WeatherClockSmallPreview() {
    LauncherTheme { Box(Modifier.fillMaxSize().padding(8.dp)) { WeatherClockWidget(interactive = false, onLongClick = {}) } }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 90, showBackground = true, backgroundColor = 0xFF1E1E2E)
@Composable
private fun WeatherClockWidePreview() {
    LauncherTheme { Box(Modifier.fillMaxSize().padding(8.dp)) { WeatherClockWidget(interactive = false, onLongClick = {}) } }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 320, heightDp = 50, showBackground = true, backgroundColor = 0xFF1E1E2E)
@Composable
private fun WeatherIconsPreview() {
    LauncherTheme {
        Row {
            for (kind in WeatherKind.entries) WeatherIcon(kind, isDay = true, modifier = Modifier.size(40.dp))
        }
    }
}
