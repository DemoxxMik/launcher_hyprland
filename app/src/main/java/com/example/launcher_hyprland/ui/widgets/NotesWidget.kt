package com.example.launcher_hyprland.ui.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.launcher_hyprland.data.NotesStore
import com.example.launcher_hyprland.data.appendTask
import com.example.launcher_hyprland.data.parseTask
import com.example.launcher_hyprland.data.toggleTask
import com.example.launcher_hyprland.ui.LauncherStyle
import com.example.launcher_hyprland.ui.LauncherTheme
import kotlinx.coroutines.launch

private const val NOTE_LINES = 6

/**
 * Les premières lignes de la note de la case [leafId]. Le toucher passe par la Tile
 * (2e toucher sur la case active = ouvre l'éditeur, voir HomeScreen), sauf deux zones, actives
 * seulement si [interactive] : les cases à cocher des tâches (lignes `- [ ] ` / `- [x] `) et le bouton « + »
 * (ajoute une tâche en fin de note et ouvre l'éditeur dessus).
 */
@Composable
fun NotesWidget(leafId: Int, interactive: Boolean, onLongClick: () -> Unit) {
    if (LocalInspectionMode.current) {
        NotesContent("- [ ] acheter café\n- [x] appeler maman\nidée : vélo", interactive, onLongClick, {}, {})
        return
    }
    val context = LocalContext.current
    val store = remember { NotesStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val actions = LocalHomeActions.current
    // La clé leafId : si ce composable est réutilisé pour une autre case, on recrée le Flow.
    val flow = remember(leafId) { store.observe(leafId) }
    val text by flow.collectAsStateWithLifecycle(initialValue = "")

    NotesContent(
        text = text,
        interactive = interactive,
        onLongClick = onLongClick,
        onToggle = { line -> scope.launch { store.save(leafId, toggleTask(text, line)) } },
        onAddTask = {
            scope.launch {
                store.save(leafId, appendTask(store.load(leafId)))
                actions.openNote(leafId) // l'éditeur relit la note et met le curseur à la fin
            }
        },
    )
}

@Composable
private fun NotesContent(
    text: String,
    interactive: Boolean,
    onLongClick: () -> Unit,
    onToggle: (lineIndex: Int) -> Unit,
    onAddTask: () -> Unit,
) {
    val colors = LauncherTheme.colors
    val lines = text.split('\n')
    val hasTasks = lines.any { parseTask(it) != null }
    Column(verticalArrangement = Arrangement.spacedBy(LauncherStyle.lineSpacing)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TileLabel("notes")
            Spacer(Modifier.weight(1f))
            if (interactive) Pill("+", on = false, enabled = true, onLongClick = onLongClick, onClick = onAddTask)
        }
        when {
            text.isBlank() -> MonoText("touche 2× pour écrire", color = colors.muted)
            // Note sans tâche : affichée exactement comme avant
            !hasTasks -> MonoText(text, maxLines = NOTE_LINES)
            else -> lines.take(NOTE_LINES).forEachIndexed { index, line ->
                val task = parseTask(line)
                if (task == null) {
                    MonoText(line, maxLines = 2)
                } else {
                    TaskLine(task.text, task.done, interactive, onLongClick, onClick = { onToggle(index) })
                }
            }
        }
    }
}

/** « [ ] texte » : seule la case à cocher réagit au toucher. Tâche faite : atténuée et barrée. */
@Composable
private fun TaskLine(text: String, done: Boolean, interactive: Boolean, onLongClick: () -> Unit, onClick: () -> Unit) {
    val colors = LauncherTheme.colors
    Row {
        Box(Modifier.widgetClickable(interactive, onLongClick, onClick).padding(end = 2.dp)) {
            MonoText(if (done) "[x]" else "[ ]", color = if (done) colors.muted else colors.accent, maxLines = 1)
        }
        Spacer(Modifier.width(LauncherStyle.taskBoxGap))
        MonoText(
            text,
            color = if (done) colors.muted else colors.text,
            maxLines = 2,
            decoration = if (done) TextDecoration.LineThrough else null,
        )
    }
}
