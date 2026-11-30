package com.example.launcher_hyprland.data

import android.content.ComponentName
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Les apps favorites, dans l'ordre d'ajout. Rangées dans le DataStore commun (« launcher_prefs »),
 * sous leur propre clé : une app par ligne (« paquet/activité »).
 */
class FavoritesSource(context: Context) {

    private val dataStore = context.launcherDataStore
    private val key = stringPreferencesKey("favorites")

    /** La liste à l'abonnement, puis à chaque changement. */
    val favorites: Flow<List<ComponentName>> =
        dataStore.data.map { prefs -> decode(prefs[key]) }.distinctUntilChanged()

    /** Ajoute en fin de liste (rien si elle y est déjà). */
    suspend fun add(app: ComponentName) = update { if (app in it) it else it + app }

    suspend fun remove(app: ComponentName) = update { it - app }

    private suspend fun update(change: (List<ComponentName>) -> List<ComponentName>) {
        dataStore.edit { prefs -> prefs[key] = encode(change(decode(prefs[key]))) }
    }

    private fun decode(text: String?): List<ComponentName> =
        text.orEmpty().lines().mapNotNull { ComponentName.unflattenFromString(it.trim()) }

    private fun encode(apps: List<ComponentName>): String = apps.joinToString("\n") { it.flattenToString() }
}
