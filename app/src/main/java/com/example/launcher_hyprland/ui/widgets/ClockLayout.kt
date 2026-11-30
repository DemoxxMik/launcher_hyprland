package com.example.launcher_hyprland.ui.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.example.launcher_hyprland.ui.LauncherStyle
import com.example.launcher_hyprland.ui.LauncherTheme

/** La place accordée aux lignes sous l'heure : leur hauteur de référence, et si la case est étroite. */
class ClockExtraSpace(val lineHeight: Dp, val narrow: Boolean)

/**
 * Mise en page commune des horloges. La date et [extra] (la météo) prennent d'abord une hauteur
 * proportionnée à la case ; l'heure prend TOUT CE QUI RESTE et s'ajuste en largeur ET en hauteur,
 * donc elle ne pousse jamais le bas hors de la case.
 * - case basse et large : heure à gauche, date et météo à droite ;
 * - sinon : en colonne ; quand la hauteur manque, l'étiquette disparaît d'abord, puis la date.
 */
@Composable
fun ClockLayout(
    time: String,
    date: String,
    modifier: Modifier = Modifier,
    extra: (@Composable (ClockExtraSpace) -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxHeight < LauncherStyle.clockWideMaxHeight && maxWidth >= LauncherStyle.clockWideMinWidth
        if (wide) {
            val line = (maxHeight * 0.3f).coerceIn(LauncherStyle.clockLineMin, LauncherStyle.clockLineMax)
            val halfIsNarrow = maxWidth / 2 < LauncherStyle.clockNarrowWidth
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                TimeText(time, Modifier.weight(1f).fillMaxHeight())
                Spacer(Modifier.width(LauncherStyle.gap))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    DateText(date, line)
                    extra?.invoke(ClockExtraSpace(line, narrow = halfIsNarrow))
                }
            }
        } else {
            // Hauteur d'une ligne secondaire : suit la hauteur de la case, mais aussi sa largeur
            val line = min(maxHeight * 0.14f, maxWidth * 0.11f)
                .coerceIn(LauncherStyle.clockLineMin, LauncherStyle.clockLineMax)
            val showLabel = maxHeight >= LauncherStyle.clockLabelMinHeight
            // sans météo, la date reste plus longtemps
            val dateMinHeight =
                if (extra == null) LauncherStyle.clockDateMinHeight else LauncherStyle.clockDateWithExtraMinHeight
            val showDate = maxHeight >= dateMinHeight
            val narrow = maxWidth < LauncherStyle.clockNarrowWidth
            Column(Modifier.fillMaxSize()) {
                if (showLabel) TileLabel("horloge")
                TimeText(time, Modifier.weight(1f).fillMaxWidth())
                if (showDate) DateText(date, line)
                extra?.invoke(ClockExtraSpace(line, narrow))
            }
        }
    }
}

/** L'heure : la plus grande taille qui tient dans la place reçue. */
@Composable
private fun TimeText(time: String, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        MonoText(
            time,
            weight = LauncherStyle.weightHuge,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
            autoSize = LauncherStyle.textTiny to LauncherStyle.textHugeMax,
        )
    }
}

@Composable
private fun DateText(date: String, lineHeight: Dp) {
    val max = with(LocalDensity.current) { (lineHeight * LauncherStyle.clockTextRatio).toSp() }
    MonoText(
        date,
        color = LauncherTheme.colors.muted,
        maxLines = 1,
        modifier = Modifier.fillMaxWidth(),
        autoSize = LauncherStyle.textTiny to if (max.value > LauncherStyle.textTiny.value) max else LauncherStyle.textTiny,
    )
}
