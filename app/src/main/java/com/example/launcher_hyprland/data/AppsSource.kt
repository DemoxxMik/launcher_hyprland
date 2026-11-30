package com.example.launcher_hyprland.data

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.roundToInt

/** Une app lançable, avec ses deux rendus d'icône : le réglage « icônes » choisit lequel afficher. */
data class AppEntry(
    val label: String,
    val component: ComponentName,
    /** Silhouette (un masque : on la teinte à l'affichage), ou null si aucune n'est exploitable. */
    val silhouette: ImageBitmap?,
    /** Icône d'origine en couleurs, ou null si elle n'a pas pu être lue. */
    val original: ImageBitmap?,
    /** Vrai : [silhouette] vient de la couche monochrome de l'icône (seule source gardée par le réglage « mono »). */
    val monochrome: Boolean = false,
)

/** Résultat de la recherche d'une silhouette (voir [AppEntry]). */
private data class Silhouette(val bitmap: ImageBitmap, val monochrome: Boolean)

private const val GLYPH_PX = 96

/**
 * À RÉGLER ICI. Part maximale de pixels opaques d'une silhouette, mesurée sur la zone visible (après recadrage).
 * Au-delà, ce n'est qu'un aplat : la teinter donnerait un carré (ou un disque) plein.
 * Repères : carré plein = 1.00 ; carré très arrondi ≈ 0.90 ; disque plein bord à bord = 0.79 ;
 * disque plein de 66 dp (zone de sécurité) = 0.66 ; dessin au trait ou logo = en général sous 0.55.
 * Encore des aplats à l'écran : baisser (0.60). De vrais logos massifs disparaissent : monter (0.75).
 */
private const val SOLID_RATIO = 0.70f

/** En dessous de cette part, la couche est (presque) vide : la silhouette serait invisible. */
private const val EMPTY_RATIO = 0.02f

/** Une couche d'icône adaptative mesure 108 dp, dont seuls les 72 dp du centre sont visibles. */
private const val LAYER_DP = 108f
private const val VISIBLE_DP = 72f

/** Liste et lance les apps du téléphone (celles qui ont une icône dans le tiroir d'apps). */
class AppsSource(private val context: Context) {

    /** Bloquant (lit les icônes) : à appeler hors du thread principal. Trié par nom. */
    fun load(): List<AppEntry> =
        context.packageManager.queryIntentActivities(launcherQuery(), PackageManager.ResolveInfoFlags.of(0))
            .map(::entryOf)
            .sortedBy { it.label.lowercase() }

    /**
     * Seulement les apps [components], dans cet ordre (les désinstallées sont sautées). Bien moins coûteux
     * que [load] : on ne lit que leurs icônes. Bloquant aussi.
     */
    fun load(components: List<ComponentName>): List<AppEntry> = components.mapNotNull { component ->
        context.packageManager
            .queryIntentActivities(
                launcherQuery().setPackage(component.packageName),
                PackageManager.ResolveInfoFlags.of(0),
            )
            .firstOrNull { it.activityInfo.name == component.className }
            ?.let(::entryOf)
    }

    /** Les apps lançables d'un seul paquet (vide s'il est désinstallé). Bloquant. */
    fun loadPackage(packageName: String): List<AppEntry> =
        context.packageManager
            .queryIntentActivities(launcherQuery().setPackage(packageName), PackageManager.ResolveInfoFlags.of(0))
            .map(::entryOf)

    private fun launcherQuery() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    private fun entryOf(info: ResolveInfo): AppEntry {
        val pm = context.packageManager
        val activity = info.activityInfo
        val icon: Drawable? = info.loadIcon(pm)
        val silhouette = icon?.let(::silhouetteOf)
        return AppEntry(
            label = info.loadLabel(pm).toString(),
            component = ComponentName(activity.packageName, activity.name),
            silhouette = silhouette?.bitmap,
            original = icon?.let(::originalOf),
            monochrome = silhouette?.monochrome == true,
        )
    }

    /** L'icône telle que le système la dessine (couleurs, et masque de forme pour une icône adaptative). */
    private fun originalOf(icon: Drawable): ImageBitmap? =
        try {
            icon.toBitmap(GLYPH_PX, GLYPH_PX).asImageBitmap()
        } catch (_: RuntimeException) {
            null
        }

    /**
     * Silhouette de l'icône, teintée ensuite à l'affichage (seul le canal alpha compte). Par ordre de préférence :
     * couche monochrome (Android 13+), couche avant de l'icône adaptative (les deux recadrées sur leur zone
     * visible), ou l'icône entière si elle n'est pas adaptative ; on prend la première qui n'est ni un aplat
     * ni vide. Retourne null si aucune ne convient.
     */
    private fun silhouetteOf(icon: Drawable): Silhouette? {
        val adaptive = icon as? AdaptiveIconDrawable
        val mono = adaptive?.monochrome
        // Une icône adaptative entière a un fond plein : elle ne peut pas donner de silhouette.
        val candidates = if (adaptive != null) listOfNotNull(mono, adaptive.foreground) else listOf(icon)
        for (drawable in candidates) {
            try {
                val bitmap = if (adaptive != null) visibleZoneOf(drawable) else drawable.toBitmap(GLYPH_PX, GLYPH_PX)
                if (opaqueRatio(bitmap) in EMPTY_RATIO..SOLID_RATIO) {
                    return Silhouette(bitmap.asImageBitmap(), monochrome = drawable === mono)
                }
            } catch (_: RuntimeException) {
                // essayer la couche suivante
            }
        }
        return null
    }

    /**
     * Dessine une couche d'icône adaptative en débordant de l'image, pour n'en garder que le centre
     * (72 dp sur 108) : sa silhouette a ainsi la même échelle qu'une icône ordinaire.
     */
    private fun visibleZoneOf(layer: Drawable): Bitmap {
        val bitmap = createBitmap(GLYPH_PX, GLYPH_PX)
        val overflow = (GLYPH_PX * (LAYER_DP - VISIBLE_DP) / 2 / VISIBLE_DP).roundToInt()
        val oldBounds = layer.copyBounds()
        layer.setBounds(-overflow, -overflow, GLYPH_PX + overflow, GLYPH_PX + overflow)
        try {
            layer.draw(Canvas(bitmap))
        } finally {
            // la couche appartient à l'icône : on lui rend ses dimensions pour le rendu en couleurs
            layer.bounds = oldBounds
        }
        return bitmap
    }

    /** Part (0..1) des pixels non transparents. */
    private fun opaqueRatio(bitmap: Bitmap): Float {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val opaque = pixels.count { (it ushr 24) > 32 }
        return opaque.toFloat() / pixels.size
    }

    fun launch(app: AppEntry) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // app désinstallée entre-temps : rien à lancer
        } catch (_: SecurityException) {
            // activité non exportée : idem
        }
    }
}
