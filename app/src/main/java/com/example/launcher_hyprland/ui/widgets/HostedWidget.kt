package com.example.launcher_hyprland.ui.widgets

import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.SizeF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.example.launcher_hyprland.data.HostedWidgetSource
import com.example.launcher_hyprland.model.NO_APP_WIDGET
import com.example.launcher_hyprland.ui.BarButton
import com.example.launcher_hyprland.ui.LauncherStyle
import com.example.launcher_hyprland.ui.LauncherTheme
import com.example.launcher_hyprland.ui.tileShadow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Widget « widget android » (étape 6b) : affiche le widget [appWidgetId] d'une autre app.
 * Le widget capte lui-même ses touchers, mais seulement si la case est active et hors édition
 * ([interactive]) ; sinon le toucher va à la case (sélection), comme pour les autres widgets.
 * L'appui long reste « mode édition » ([onLongClick]) même sur un widget actif.
 */
@Composable
fun HostedWidget(appWidgetId: Int, interactive: Boolean, onLongClick: () -> Unit) {
    if (LocalInspectionMode.current) {
        HostedMessage("aperçu : widget d'une autre app")
        return
    }
    val context = LocalContext.current
    val source = remember { HostedWidgetSource.get(context) }
    val info = remember(appWidgetId) { source.info(appWidgetId) }
    if (info == null) {
        HostedMessage("widget introuvable (app désinstallée ?) : mode édition › widget")
        return
    }
    val longClick by rememberUpdatedState(onLongClick)
    key(appWidgetId) {
        AndroidView(
            factory = { ctx -> HostedFrame(ctx, source.createView(ctx, appWidgetId, info)) },
            update = { frame ->
                frame.interactive = interactive
                frame.onLongPress = { longClick() }
            },
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape((LauncherStyle.cornerRadius - LauncherStyle.hostedCornerInset).coerceAtLeast(0.dp))),
        )
    }
}

@Composable
private fun HostedMessage(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(LauncherStyle.lineSpacing)) {
        TileLabel("widget android")
        MonoText(text, color = LauncherTheme.colors.muted, size = LauncherStyle.textSmall)
    }
}

/**
 * Enveloppe de la vue du widget :
 * - hors [interactive] : ne prend aucun toucher (dispatch renvoie faux) → Compose le donne à la case ;
 * - [interactive] : transmet au widget, mais surveille l'appui long ; s'il arrive, le widget reçoit
 *   « annulé » et [onLongPress] est appelé (même principe que les launchers classiques) ;
 * - transmet sa taille (en dp) au widget à chaque changement (redimensionnement de case), avec un court délai
 *   pour ne pas réveiller l'app du widget à chaque image d'un glissé de poignée.
 */
@SuppressLint("ViewConstructor")
private class HostedFrame(context: Context, private val hostView: AppWidgetHostView) : FrameLayout(context) {
    var interactive = false
    var onLongPress: () -> Unit = {}

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var longPressed = false
    private val longPressCheck = Runnable {
        longPressed = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        // le widget ne doit pas recevoir la fin du geste comme un toucher
        val cancel = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
        onLongPress()
    }
    private var pendingSize: SizeF? = null
    private val sendSize = Runnable {
        pendingSize?.let { hostView.updateAppWidgetSize(Bundle(), listOf(it)) }
    }

    init {
        addView(hostView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!interactive) {
            removeCallbacks(longPressCheck)
            return false
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                longPressed = false
                downX = ev.x
                downY = ev.y
                postDelayed(longPressCheck, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE ->
                if (abs(ev.x - downX) > slop || abs(ev.y - downY) > slop) removeCallbacks(longPressCheck)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(longPressCheck)
        }
        if (longPressed) return true // le reste du geste est pour nous (déjà annulé côté widget)
        super.dispatchTouchEvent(ev)
        return true // on garde le geste même si le widget n'en veut pas : il faut voir le lâcher
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val density = resources.displayMetrics.density
        pendingSize = SizeF(w / density, h / density)
        removeCallbacks(sendSize)
        postDelayed(sendSize, if (oldw == 0) 0L else 250L)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(longPressCheck)
        removeCallbacks(sendSize)
        super.onDetachedFromWindow()
    }
}

/** Une ligne de la liste de choix. */
private class ProviderEntry(
    val info: AppWidgetProviderInfo,
    val label: String,
    val app: String,
    val preview: ImageBitmap?,
)

/**
 * La liste des widgets Android installés (app, nom, aperçu), par-dessus l'accueil.
 * Toucher = réserver un id, demander l'autorisation système si besoin (« autoriser le launcher à créer
 * des widgets »), puis ouvrir l'écran de configuration du widget s'il en a un. [onPicked] reçoit l'id prêt
 * à afficher ; en cas d'abandon, l'id est rendu et rien ne change.
 */
@Composable
fun HostedWidgetPicker(onPicked: (appWidgetId: Int) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val source = remember { HostedWidgetSource.get(context) }
    val previewPx = with(LocalDensity.current) { LauncherStyle.widgetPreviewHeight.toPx() }.roundToInt()
    var entries by remember { mutableStateOf<List<ProviderEntry>?>(null) }
    // Survit à une recréation de l'activité pendant l'écran système (sinon l'id serait perdu)
    var pendingId by rememberSaveable { mutableIntStateOf(NO_APP_WIDGET) }
    var message by remember { mutableStateOf<String?>(null) }

    fun abandon(text: String?) {
        source.release(pendingId)
        pendingId = NO_APP_WIDGET
        message = text
    }

    fun done() {
        val id = pendingId
        pendingId = NO_APP_WIDGET
        onPicked(id)
    }

    val configureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) done() else abandon("configuration annulée")
    }

    fun configureOrFinish() {
        val info = source.info(pendingId) ?: return abandon("widget indisponible")
        if (!source.needsConfigure(info)) return done()
        try {
            configureLauncher.launch(source.configureIntent(pendingId, info))
        } catch (_: SecurityException) {
            // Écran de configuration non exporté : le système l'ouvre pour nous, mais on ne saura pas
            // s'il a été validé. On place le widget tout de suite (le plus simple).
            val activity = context.findActivity()
            if (activity != null) source.startConfigureFallback(activity, pendingId)
            done()
        } catch (_: ActivityNotFoundException) {
            done()
        }
    }

    val bindLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) configureOrFinish() else abandon("autorisation refusée")
    }

    fun choose(info: AppWidgetProviderInfo) {
        message = null
        pendingId = source.allocate()
        if (source.bindIfAllowed(pendingId, info)) configureOrFinish()
        else bindLauncher.launch(source.bindIntent(pendingId, info))
    }

    LaunchedEffect(Unit) {
        entries = withContext(Dispatchers.IO) { loadEntries(context, source, previewPx) }
    }
    BackHandler {
        abandon(null)
        onCancel()
    }

    val colors = LauncherTheme.colors
    val shape = RoundedCornerShape(LauncherStyle.cornerRadius)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .tileShadow(shape, LauncherTheme.shadow)
            .clip(shape)
            .background(colors.tile, shape)
            .border(LauncherStyle.borderWidth, colors.accent, shape)
            .padding(LauncherStyle.tilePadding),
        verticalArrangement = Arrangement.spacedBy(LauncherStyle.lineSpacing),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MonoText("widgets android", color = colors.accent, maxLines = 1, modifier = Modifier.weight(1f))
            BarButton("annuler", onClick = {
                abandon(null)
                onCancel()
            })
        }
        message?.let { MonoText(it, color = colors.accent2, size = LauncherStyle.textSmall) }
        val list = entries
        when {
            list == null -> MonoText("chargement…", color = colors.muted, size = LauncherStyle.textSmall)
            list.isEmpty() -> MonoText("aucun widget installé", color = colors.muted, size = LauncherStyle.textSmall)
            else -> LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(list, key = { it.info.provider.flattenToString() + "/" + it.info.profile.hashCode() }) { entry ->
                    ProviderRow(entry, onClick = { choose(entry.info) })
                }
            }
        }
    }
}

@Composable
private fun ProviderRow(entry: ProviderEntry, onClick: () -> Unit) {
    val colors = LauncherTheme.colors
    val rowShape = RoundedCornerShape(LauncherStyle.cornerRadius * 0.7f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(LauncherStyle.widgetPreviewMaxWidth).height(LauncherStyle.widgetPreviewHeight),
            contentAlignment = Alignment.Center,
        ) {
            entry.preview?.let {
                Image(
                    it,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.widthIn(max = LauncherStyle.widgetPreviewMaxWidth),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            MonoText(entry.label, maxLines = 2)
            MonoText(entry.app, color = colors.muted, size = LauncherStyle.textSmall, maxLines = 1)
        }
    }
}

/** Bloquant (lit libellés et images) : hors du thread principal. Trié par app puis par nom. */
private fun loadEntries(context: Context, source: HostedWidgetSource, previewPx: Int): List<ProviderEntry> {
    val pm = context.packageManager
    return source.providers().map { info ->
        val app = try {
            pm.getApplicationLabel(
                pm.getApplicationInfo(info.provider.packageName, PackageManager.ApplicationInfoFlags.of(0)),
            ).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            info.provider.packageName
        }
        val preview = try {
            val drawable = info.loadPreviewImage(context, 0) ?: info.loadIcon(context, 0)
            drawable?.let {
                val w = it.intrinsicWidth.takeIf { v -> v > 0 } ?: previewPx
                val h = it.intrinsicHeight.takeIf { v -> v > 0 } ?: previewPx
                val scale = previewPx.toFloat() / h
                val width = (w * scale).roundToInt().coerceIn(1, previewPx * 2)
                it.toBitmap(width, previewPx).asImageBitmap()
            }
        } catch (_: RuntimeException) {
            null
        }
        ProviderEntry(info, info.loadLabel(pm), app, preview)
    }.sortedWith(compareBy({ it.app.lowercase() }, { it.label.lowercase() }))
}

private fun Context.findActivity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
