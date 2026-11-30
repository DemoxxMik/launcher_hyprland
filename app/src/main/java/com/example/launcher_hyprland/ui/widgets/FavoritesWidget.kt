package com.example.launcher_hyprland.ui.widgets

import android.content.ComponentName
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.produceState
import androidx.compose.ui.unit.Dp
import com.example.launcher_hyprland.data.IconMode
import com.example.launcher_hyprland.ui.AppIcon
import com.example.launcher_hyprland.data.AppsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.launcher_hyprland.ui.searchApps
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.launcher_hyprland.data.AppEntry
import com.example.launcher_hyprland.data.AppsSource
import com.example.launcher_hyprland.data.FavoritesSource
import com.example.launcher_hyprland.ui.LauncherStyle
import com.example.launcher_hyprland.ui.LauncherTheme
import com.example.launcher_hyprland.ui.tileShadow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Widget « favoris » : un aperçu des apps favorites (icônes et noms selon la place et le réglage
 * « icônes »). Pas de zone cliquable : le 2e toucher sur la case active arrive à HomeScreen,
 * qui ouvre [FavoritesPanel] par-dessus l'accueil.
 */
@Composable
fun FavoritesWidget() {
    // null tant que la liste n'est pas lue : on n'affiche pas « aucun favori » par erreur
    val apps: List<AppEntry>? = if (LocalInspectionMode.current) {
        listOf("Spotify", "Claude", "Photos", "Maps", "Signal").map {
            AppEntry(it, ComponentName("apercu", it), silhouette = null, original = null)
        }
    } else {
        val context = LocalContext.current
        val flow = remember { FavoritesSource(context.applicationContext).favorites }
        val favorites by flow.collectAsStateWithLifecycle(initialValue = null)
        rememberFavoriteApps(favorites)
    }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TileLabel("favoris")
        when {
            apps == null -> Unit
            apps.isEmpty() ->
                MonoText("touche 2× pour ajouter", color = LauncherTheme.colors.muted, size = LauncherStyle.textSmall)
            else -> FavoritesPreview(apps, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/**
 * Les apps de [favorites], dans leur ordre (les désinstallées sont sautées) ; null tant qu'inconnues.
 * Vient de la mémoire partagée ([AppsRepository]) dès qu'elle est prête. Avant (juste après un redémarrage),
 * on ne lit QUE les favoris, ce qui prend une fraction de seconde au lieu de plusieurs.
 */
@Composable
private fun rememberFavoriteApps(favorites: List<ComponentName>?): List<AppEntry>? {
    val context = LocalContext.current
    val repository = remember { AppsRepository.get(context) }
    val source = remember { AppsSource(context.applicationContext) }
    val all by repository.apps.collectAsStateWithLifecycle()
    val ready = all != null
    // Lecture rapide, seulement tant que la mémoire n'est pas prête
    val quick by produceState<List<AppEntry>?>(null, favorites, ready) {
        if (!ready && favorites != null) value = withContext(Dispatchers.IO) { source.load(favorites) }
    }
    val fromAll = remember(all, favorites) {
        val list = all ?: return@remember null
        val byComponent = list.associateBy { it.component }
        favorites?.mapNotNull { byComponent[it] }
    }
    return if (ready) fromAll else quick
}

/**
 * Une grille qui s'adapte à la place : icône + nom si toutes les apps tiennent ainsi, sinon icônes seules.
 * Réglage « sans icônes » : les noms seuls. S'il en reste, la dernière case affiche « +N ».
 */
@Composable
private fun FavoritesPreview(apps: List<AppEntry>, modifier: Modifier) {
    val textOnly = LauncherTheme.settings.icons == IconMode.NONE
    BoxWithConstraints(modifier) {
        fun columns(cell: Dp) = (maxWidth / cell).toInt().coerceAtLeast(1)
        fun rows(cell: Dp) = (maxHeight / cell).toInt().coerceAtLeast(1)
        val labelled = !textOnly &&
            maxHeight >= LauncherStyle.favoriteCellHeight &&
            columns(LauncherStyle.favoriteCellWidth) * rows(LauncherStyle.favoriteCellHeight) >= apps.size
        val cellWidth = when {
            textOnly -> LauncherStyle.favoriteTextColumn
            labelled -> LauncherStyle.favoriteCellWidth
            else -> LauncherStyle.favoriteIconCell
        }
        val cellHeight = when {
            textOnly -> LauncherStyle.favoriteTextLine
            labelled -> LauncherStyle.favoriteCellHeight
            else -> LauncherStyle.favoriteIconCell
        }
        val perRow = columns(cellWidth)
        val capacity = perRow * rows(cellHeight)
        val shown = if (apps.size <= capacity) apps else apps.take(capacity - 1)
        val hidden = apps.size - shown.size
        // null = la case « +N »
        val cells: List<AppEntry?> = if (hidden > 0) shown + listOf<AppEntry?>(null) else shown

        Column {
            for (row in cells.chunked(perRow)) {
                Row(Modifier.fillMaxWidth().height(cellHeight)) {
                    for (app in row) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight(),
                            contentAlignment = if (textOnly) Alignment.CenterStart else Alignment.Center,
                        ) {
                            when {
                                app == null -> MonoText("+$hidden", color = LauncherTheme.colors.accent, maxLines = 1)
                                textOnly -> MonoText(app.label, size = LauncherStyle.textSmall, maxLines = 1)
                                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    AppIcon(app, LauncherStyle.favoriteIconSize)
                                    if (labelled) {
                                        MonoText(app.label, size = LauncherStyle.textTiny, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                    // dernière ligne incomplète : garder les mêmes colonnes
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * La fenêtre des favoris, par-dessus l'accueil. Toucher une app = la lancer et fermer.
 * « modifier » : × retire une app ; la liste « ajouter » propose les autres apps (toucher = ajouter en fin).
 * Fermer : retour, ou toucher en dehors du panneau.
 */
@Composable
fun FavoritesPanel(onClose: () -> Unit) {
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    val apps = remember { AppsSource(context.applicationContext) }
    val store = remember { FavoritesSource(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val favorites by remember { store.favorites }.collectAsStateWithLifecycle(initialValue = null)
    // Toutes les apps (mode « modifier ») : en mémoire, null seulement juste après un redémarrage du launcher
    val installed by (if (preview) remember { MutableStateFlow<List<AppEntry>?>(emptyList()) }
    else remember { AppsRepository.get(context).apps }).collectAsStateWithLifecycle()

    BackHandler(onBack = onClose)

    // Les favoris dans leur ordre ; une app désinstallée n'est pas affichée (elle reste rangée, sans gêne)
    // La recherche filtre les favoris et, en mode « modifier », les apps à ajouter
    val favoriteApps = if (preview) emptyList() else rememberFavoriteApps(favorites)
    val allFavorites = favoriteApps.orEmpty()
    val shownFavorites = searchApps(allFavorites, query)
    val favoriteSet = favorites.orEmpty().toSet()
    val others = searchApps(installed.orEmpty().filter { it.component !in favoriteSet }, query)
    fun launch(app: AppEntry) {
        apps.launch(app)
        onClose()
    }

    val colors = LauncherTheme.colors
    val shape = RoundedCornerShape(LauncherStyle.cornerRadius)
    // Fond : toucher en dehors du panneau = fermer
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .imePadding() // le panneau se réduit au-dessus du clavier
            .padding(horizontal = LauncherStyle.gap * 2, vertical = LauncherStyle.gap * 2),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .tileShadow(shape, LauncherTheme.shadow)
                .clip(shape)
                .background(colors.tile, shape)
                .border(LauncherStyle.borderWidth, colors.accent, shape)
                // absorbe les touchers dans le panneau (sinon ils fermeraient)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(LauncherStyle.tilePadding),
            verticalArrangement = Arrangement.spacedBy(LauncherStyle.lineSpacing),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MonoText("favoris", color = colors.accent, maxLines = 1)
                Spacer(Modifier.weight(1f))
                Pill(if (editing) "ok" else "modifier", on = editing, enabled = true, onLongClick = {}, onClick = { editing = !editing })
            }
            SearchField(
                query = query,
                onQueryChange = { query = it },
                // touche « OK » du clavier : lance le premier résultat (hors mode « modifier »)
                onGo = { if (!editing && query.isNotBlank()) shownFavorites.firstOrNull()?.let(::launch) },
            )
            // fill = false : la liste garde sa taille, mais ne dépasse jamais la place restante
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                if (favoriteApps == null) {
                    item { MonoText("chargement…", color = colors.muted, size = LauncherStyle.textSmall) }
                } else if (shownFavorites.isEmpty()) {
                    item {
                        MonoText(
                            when {
                                allFavorites.isNotEmpty() -> "aucun favori ne correspond"
                                editing -> "aucun favori : touche une app ci-dessous"
                                else -> "aucun favori : touche « modifier »"
                            },
                            color = colors.muted,
                            size = LauncherStyle.textSmall,
                        )
                    }
                }
                items(shownFavorites, key = { "fav:" + it.component.flattenToString() }) { app ->
                    FavoriteRow(
                        app = app,
                        trailing = if (editing) "×" else null,
                        onClick = {
                            if (editing) scope.launch { store.remove(app.component) } else launch(app)
                        },
                    )
                }
                if (editing) {
                    item {
                        Box(Modifier.padding(top = LauncherStyle.lineSpacing)) {
                            MonoText("ajouter :", color = colors.muted, size = LauncherStyle.textSmall)
                        }
                    }
                    if (installed == null) item { MonoText("chargement…", color = colors.muted, size = LauncherStyle.textSmall) }
                    items(others, key = { "add:" + it.component.flattenToString() }) { app ->
                        FavoriteRow(app = app, trailing = "+", muted = true, onClick = { add(scope, store, app.component) })
                    }
                }
            }
        }
    }
}

/** Champ de recherche, au même style que celui du lanceur. Le clavier ne s'ouvre que si on le touche. */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, onGo: () -> Unit) {
    val colors = LauncherTheme.colors
    val shape = RoundedCornerShape(LauncherStyle.cornerRadius * 0.7f)
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        textStyle = TextStyle(color = colors.text, fontSize = LauncherStyle.textBody, fontFamily = LauncherStyle.font),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        // toute la pastille est le champ : on la touche n'importe où pour écrire
        decorationBox = { field ->
            Row(
                Modifier
                    .clip(shape)
                    .background(colors.field, shape)
                    .padding(horizontal = 9.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) MonoText("rechercher…", color = colors.muted, maxLines = 1)
                    field()
                }
                if (query.isNotEmpty()) {
                    MonoText(
                        "×",
                        color = colors.accent,
                        maxLines = 1,
                        modifier = Modifier.clickable { onQueryChange("") }.padding(horizontal = 6.dp),
                    )
                }
            }
        },
    )
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 220, heightDp = 100, showBackground = true, backgroundColor = 0xFF1E1E2E)
@Composable
private fun FavoritesWidgetPreview() {
    LauncherTheme { Box(Modifier.fillMaxSize().padding(8.dp)) { FavoritesWidget() } }
}

private fun add(scope: kotlinx.coroutines.CoroutineScope, store: FavoritesSource, app: ComponentName) {
    scope.launch { store.add(app) }
}

@Composable
private fun FavoriteRow(app: AppEntry, trailing: String?, muted: Boolean = false, onClick: () -> Unit) {
    val colors = LauncherTheme.colors
    val rowShape = RoundedCornerShape(LauncherStyle.cornerRadius * 0.7f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (LauncherTheme.settings.icons != IconMode.NONE) {
            AppIcon(app, LauncherStyle.appIconSize)
            Spacer(Modifier.width(10.dp))
        }
        MonoText(app.label, color = if (muted) colors.muted else colors.text, maxLines = 1, modifier = Modifier.weight(1f))
        if (trailing != null) MonoText(trailing, color = colors.accent, maxLines = 1)
    }
}
