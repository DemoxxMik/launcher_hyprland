package com.example.launcher_hyprland.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import com.example.launcher_hyprland.data.NotesStore
import com.example.launcher_hyprland.data.TASK_TODO
import com.example.launcher_hyprland.data.dropEmptyLastTask
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * Éditeur de la note de la case [leafId], en plein écran (à la place de la disposition).
 * Pourquoi plein écran : un clavier qui s'ouvre écraserait toutes les cases dans la moitié haute.
 * Ici, seul cet éditeur reçoit `imePadding()` et se réduit.
 * Sauvegarde : 500 ms après la dernière frappe (debounce, comme la disposition) ET au retour.
 */
@Composable
fun NoteEditor(leafId: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val store = remember { NotesStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    // null tant que la note n'est pas relue : on n'affiche pas le champ (et surtout on ne sauvegarde pas "").
    var value by remember { mutableStateOf<TextFieldValue?>(null) }
    var closing by remember { mutableStateOf(false) } // retour appuyé : la sauvegarde différée ne doit plus écrire

    LaunchedEffect(leafId) {
        val saved = store.load(leafId)
        value = TextFieldValue(saved, selection = TextRange(saved.length)) // curseur à la fin
    }

    // Debounce : chaque frappe change `value` → la tâche précédente est annulée, seule la dernière écrit.
    val text = value?.text
    LaunchedEffect(text) {
        if (text == null) return@LaunchedEffect
        delay(500.milliseconds)
        if (!closing) store.save(leafId, text)
    }

    // Retour : on sauvegarde PUIS on ferme (sinon un texte tapé il y a < 500 ms serait perdu).
    // Déclaré après le BackHandler de HomeScreen → il est prioritaire.
    // Une tâche vide en dernière ligne (« + » touché, rien écrit) n'est pas gardée.
    BackHandler {
        closing = true
        scope.launch {
            text?.let { store.save(leafId, dropEmptyLastTask(it)) }
            onClose()
        }
    }

    val colors = LauncherTheme.colors
    val shape = RoundedCornerShape(LauncherStyle.cornerRadius)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .padding(LauncherStyle.gap)
            .tileShadow(shape, LauncherTheme.shadow)
            .clip(shape)
            .background(colors.tile, shape)
            .border(LauncherStyle.borderWidth, colors.accent, shape)
            .padding(LauncherStyle.tilePadding),
    ) {
        val current = value
        if (current != null) {
            BasicTextField(
                value = current,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth().weight(1f).focusRequester(focusRequester),
                textStyle = TextStyle(
                    color = colors.text,
                    fontSize = LauncherStyle.textBody,
                    fontFamily = LauncherStyle.font,
                ),
                cursorBrush = SolidColor(colors.accent),
            )
            // Le champ existe maintenant : on lui donne le focus, ce qui ouvre le clavier.
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
            Row(Modifier.fillMaxWidth()) {
                BarButton("+ tâche", onClick = { value = insertTask(current) })
            }
        }
    }
}

/** Insère « - [ ] » au curseur : sur la ligne courante si elle est vide, sinon sur une nouvelle ligne. */
private fun insertTask(value: TextFieldValue): TextFieldValue {
    val start = value.selection.min
    val end = value.selection.max
    val atLineStart = start == 0 || value.text[start - 1] == '\n'
    val insert = if (atLineStart) TASK_TODO else "\n" + TASK_TODO
    val text = value.text.substring(0, start) + insert + value.text.substring(end)
    return TextFieldValue(text, selection = TextRange(start + insert.length))
}
