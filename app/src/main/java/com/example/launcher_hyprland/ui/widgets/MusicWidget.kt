package com.example.launcher_hyprland.ui.widgets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.launcher_hyprland.data.MusicSource
import com.example.launcher_hyprland.data.MusicState
import com.example.launcher_hyprland.ui.LauncherStyle
import com.example.launcher_hyprland.ui.LauncherTheme

/**
 * Widget « musique » : le morceau Spotify en cours (titre, artiste, pochette si fournie) et
 * précédent / lecture-pause / suivant. Lit les sessions média du système : il faut l'accès aux
 * notifications (bouton « autoriser »). Rien en lecture : toucher = ouvrir Spotify.
 * Tout s'adapte à la hauteur de la case ; la pochette disparaît si la case est trop petite,
 * et un titre trop long défile. Les zones ne réagissent que si la case est active ([interactive]).
 */
@Composable
fun MusicWidget(interactive: Boolean, onLongClick: () -> Unit) {
    if (LocalInspectionMode.current) {
        MusicContent(MusicState.Idle, interactive = false, onLongClick = onLongClick, onAllow = {}, onOpen = {})
        return
    }
    val context = LocalContext.current
    val source = remember { MusicSource(context.applicationContext) }
    val state by remember { source.updates() }.collectAsStateWithLifecycle(initialValue = null)
    val current = state ?: return // quelques ms, le temps de lire les sessions
    MusicContent(
        current,
        interactive = interactive,
        onLongClick = onLongClick,
        onAllow = source::openAccessSettings,
        onOpen = source::openPlayer,
    )
}

@Composable
private fun MusicContent(
    state: MusicState,
    interactive: Boolean,
    onLongClick: () -> Unit,
    onAllow: () -> Unit,
    onOpen: () -> Unit,
) {
    val colors = LauncherTheme.colors
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Facteur d'échelle d'après la hauteur de la case : 1 pour une case « normale », borné des deux côtés
        val scale = (maxHeight / LauncherStyle.musicRefHeight)
            .coerceIn(LauncherStyle.musicScaleMin, LauncherStyle.musicScaleMax)
        val titleSize = LauncherStyle.textBody * scale
        val artistSize = LauncherStyle.textSmall * scale
        val showArtSpace = maxWidth >= LauncherStyle.musicArtMinWidth && maxHeight >= LauncherStyle.musicArtMinHeight
        val artSize = min(maxHeight * LauncherStyle.musicArtRatio, maxWidth * LauncherStyle.musicArtRatio)

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(LauncherStyle.lineSpacing),
        ) {
            TileLabel("musique")
            when (state) {
                MusicState.NoAccess -> {
                    MonoText(
                        "pour lire Spotify, autorise l'accès aux notifications",
                        color = colors.muted,
                        size = artistSize,
                    )
                    Pill("autoriser", on = true, enabled = interactive, onLongClick = onLongClick, onClick = onAllow)
                }

                MusicState.Idle -> Box(
                    Modifier.fillMaxWidth().weight(1f).widgetClickable(interactive, onLongClick, onOpen),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    MonoText("rien en lecture", color = colors.muted, size = titleSize, maxLines = 1)
                }

                is MusicState.Track -> {
                    Row(
                        Modifier.fillMaxWidth().weight(1f).widgetClickable(interactive, onLongClick, onOpen),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val art = remember(state.art) { state.art?.asImageBitmap() }
                        if (art != null && showArtSpace) {
                            Image(
                                art,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(artSize)
                                    .clip(RoundedCornerShape(LauncherStyle.cornerRadius * 0.5f)),
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            ScrollingText(state.title, size = titleSize, color = colors.text)
                            if (state.artist.isNotEmpty()) ScrollingText(state.artist, size = artistSize, color = colors.muted)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MusicButton("|◀", titleSize, scale, false, interactive, onLongClick) { state.controls.skipToPrevious() }
                        MusicButton(if (state.playing) "||" else "▶", titleSize, scale, true, interactive, onLongClick) {
                            if (state.playing) state.controls.pause() else state.controls.play()
                        }
                        MusicButton("▶|", titleSize, scale, false, interactive, onLongClick) { state.controls.skipToNext() }
                    }
                }
            }
        }
    }
}

/** Une ligne qui défile en boucle si elle est plus large que la case (sinon immobile). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScrollingText(text: String, size: TextUnit, color: androidx.compose.ui.graphics.Color) {
    MonoText(
        text,
        color = color,
        size = size,
        maxLines = 1,
        modifier = Modifier
            .fillMaxWidth()
            .basicMarquee(iterations = Int.MAX_VALUE, animationMode = MarqueeAnimationMode.Immediately),
    )
}

/** Bouton de lecture : les trois se partagent la largeur, leur texte et leur hauteur suivent l'échelle. */
@Composable
private fun RowScope.MusicButton(
    label: String,
    size: TextUnit,
    scale: Float,
    highlighted: Boolean,
    interactive: Boolean,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = LauncherTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .weight(1f)
            .clip(shape)
            .background(if (highlighted) colors.accent else colors.field, shape)
            .widgetClickable(interactive, onLongClick, onClick)
            .padding(vertical = LauncherStyle.musicButtonPaddingV * scale),
        contentAlignment = Alignment.Center,
    ) {
        MonoText(label, color = if (highlighted) colors.onAccent else colors.text, size = size, maxLines = 1)
    }
}
