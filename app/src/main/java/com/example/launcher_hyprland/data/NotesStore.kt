package com.example.launcher_hyprland.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// Un DataStore à part, dans son PROPRE fichier ("notes"), différent de "launcher_prefs" (LayoutStore).
// Deux DataStore sur le même fichier = crash. Défini ici, au niveau du fichier : créé une seule fois.
private val Context.notesDataStore: DataStore<Preferences> by preferencesDataStore(name = "notes")

/**
 * Le texte des notes, rangé PAR ID DE CASE : {"note_5": "acheter du pain", "note_9": "…"}.
 * Le texte n'est pas dans l'arbre : chaque lettre tapée ne doit pas recréer et sauvegarder toute la disposition.
 * Comme l'échange de cases garde l'id de la feuille, la note suit la case.
 */
class NotesStore(context: Context) {

    private val dataStore = context.notesDataStore

    private fun key(leafId: Int) = stringPreferencesKey("note_$leafId")

    /** Émet le texte de la note à l'abonnement, puis à chaque changement ("" si elle n'existe pas). */
    fun observe(leafId: Int): Flow<String> =
        dataStore.data.map { prefs -> prefs[key(leafId)] ?: "" }.distinctUntilChanged()

    /** Lecture unique (pour remplir l'éditeur à l'ouverture). */
    suspend fun load(leafId: Int): String = observe(leafId).first()

    /** Écrit le texte de la note (remplace l'ancien). */
    suspend fun save(leafId: Int, text: String) {
        dataStore.edit { prefs -> prefs[key(leafId)] = text }
    }
}

// --- Tâches : de simples lignes de texte « - [ ] … » / « - [x] … ». Aucun format à part, aucune migration. ---

const val TASK_TODO = "- [ ] "
const val TASK_DONE = "- [x] "

/** Une ligne tâche : son texte (sans le préfixe) et son état. */
data class NoteTask(val text: String, val done: Boolean)

/** La tâche de cette ligne, ou null si c'est une ligne ordinaire. */
fun parseTask(line: String): NoteTask? = when {
    line.startsWith(TASK_TODO) -> NoteTask(line.removePrefix(TASK_TODO), done = false)
    line.startsWith(TASK_DONE) -> NoteTask(line.removePrefix(TASK_DONE), done = true)
    else -> null
}

/** Coche ou décoche la ligne [lineIndex] (rien si ce n'est pas une tâche). */
fun toggleTask(text: String, lineIndex: Int): String {
    val lines = text.split('\n').toMutableList()
    val line = lines.getOrNull(lineIndex) ?: return text
    lines[lineIndex] = when {
        line.startsWith(TASK_TODO) -> TASK_DONE + line.removePrefix(TASK_TODO)
        line.startsWith(TASK_DONE) -> TASK_TODO + line.removePrefix(TASK_DONE)
        else -> return text
    }
    return lines.joinToString("\n")
}

/** Ajoute une tâche vide sur une nouvelle ligne, en fin de note. */
fun appendTask(text: String): String = when {
    text.isEmpty() || text.endsWith('\n') -> text + TASK_TODO
    else -> text + "\n" + TASK_TODO
}

/** Retire une tâche vide laissée en dernière ligne (« + » touché puis rien écrit). */
fun dropEmptyLastTask(text: String): String {
    val last = text.substringAfterLast('\n')
    if (last.trimEnd() != TASK_TODO.trimEnd()) return text
    return text.dropLast(last.length).removeSuffix("\n")
}
