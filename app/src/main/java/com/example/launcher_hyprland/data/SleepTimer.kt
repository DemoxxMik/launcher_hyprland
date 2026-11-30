package com.example.launcher_hyprland.data

// Kotlin sans Compose : le minuteur de sommeil. Il ne compte pas lui-même : il note l'heure de fin
// et confie le réveil à AlarmManager.

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

private const val PREFS_NAME = "sleep_timer"
private const val KEY_END = "end_at" // heure de fin, en millisecondes (System.currentTimeMillis)

/**
 * SharedPreferences plutôt que DataStore : une seule valeur, que [SleepLockReceiver] doit pouvoir
 * effacer tout de suite, sans coroutine.
 */
class SleepTimer(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(AlarmManager::class.java)

    /** Le composant « administrateur », à donner à l'écran d'autorisation du système. */
    val adminComponent = ComponentName(context, SleepAdminReceiver::class.java)

    fun isAdminActive(): Boolean =
        context.getSystemService(DevicePolicyManager::class.java).isAdminActive(adminComponent)

    /** Note l'heure de fin et programme l'alarme. Remplace un minuteur déjà en cours. */
    fun start(minutes: Int) {
        val end = System.currentTimeMillis() + minutes.minutes.inWholeMilliseconds
        // Exacte, et déclenchée même si le téléphone est en veille profonde (Doze)
        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, lockIntent())
        prefs.edit { putLong(KEY_END, end) }
    }

    /** Annule l'alarme et efface l'heure de fin. */
    fun cancel() {
        alarms.cancel(lockIntent())
        clear()
    }

    /** Efface seulement l'heure de fin (quand l'alarme a déjà sonné). */
    fun clear() {
        prefs.edit { remove(KEY_END) }
    }

    /**
     * Temps restant, émis chaque seconde ; null s'il n'y a pas de minuteur ou si l'heure est passée.
     * Un changement d'heure de fin (start, cancel, alarme) est pris en compte tout de suite :
     * transformLatest abandonne alors le décompte précédent.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun remaining(): Flow<Duration?> = endTimes()
        .transformLatest { end ->
            while (true) {
                val left = end - System.currentTimeMillis()
                if (left <= 0) break
                emit(left.milliseconds)
                // Dort jusqu'à la prochaine seconde ronde du décompte (pas 1000 ms pile : ça dériverait)
                delay(((left - 1) % 1000 + 1).milliseconds)
            }
            emit(null)
        }
        .distinctUntilChanged()

    /** L'heure de fin enregistrée (0 = aucune), à l'abonnement puis à chaque changement. */
    private fun endTimes(): Flow<Long> = callbackFlow {
        // Gardé dans une variable : SharedPreferences ne retient ses écouteurs que faiblement
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, _ ->
            trySend(p.getLong(KEY_END, 0L))
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(prefs.getLong(KEY_END, 0L))
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** Le même PendingIntent pour programmer et annuler : c'est lui qu'AlarmManager reconnaît. */
    private fun lockIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, SleepLockReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
