package com.example.launcher_hyprland.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp

/**
 * Le flou derrière le lanceur d'apps (étape 7b), résolu d'après le réglage « flou » et ce que permet le
 * système. Fourni par [LauncherTheme], comme l'ombre.
 * [blurLevel] : 0 aucun, 1 doux, 2 fort.
 * [behindBlurred] : le flou de fenêtre est utilisable (il est coupé en économie de batterie) ; le panneau
 * du lanceur est alors plus transparent. Sinon : voile sombre.
 */
@Immutable
data class LauncherEffects(val blurLevel: Int = 0, val behindBlurred: Boolean = false)

val LocalLauncherEffects = staticCompositionLocalOf { LauncherEffects() }

/** Flou progressif de l'accueil (sans recomposition) : rayon = [maxRadius] × [progress] ; rien à 0. */
internal fun Modifier.progressiveBlur(maxRadius: Dp, progress: () -> Float): Modifier = graphicsLayer {
    val r = maxRadius.toPx() * progress().coerceIn(0f, 1f)
    renderEffect = if (r < 0.5f) null else BlurEffect(r, r, TileMode.Decal)
}

/**
 * Flou de fenêtre du système (FLAG_BLUR_BEHIND) : floute tout ce qui est derrière la fenêtre du launcher,
 * c'est-à-dire le fond d'écran. Statique : le système ne le recalcule que si le rayon change.
 * Ne touche à la fenêtre que si le rayon change.
 */
internal class WindowBlur(private val window: Window) {
    private var current = 0

    fun set(radius: Int) {
        val r = if (radius > 0 && window.windowManager.isCrossWindowBlurEnabled) radius else 0
        if (r == current) return
        current = r
        val attrs = window.attributes
        attrs.blurBehindRadius = r
        attrs.flags = if (r > 0) attrs.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        else attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        window.attributes = attrs
    }
}

internal fun Context.findActivity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
