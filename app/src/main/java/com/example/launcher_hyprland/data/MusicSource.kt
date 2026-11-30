package com.example.launcher_hyprland.data

// Kotlin sans Compose : le morceau en cours (Spotify), lu dans les sessions média du système.

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Les lecteurs suivis, par ordre de préférence. Pour en ajouter un : son nom de paquet ici. */
val MUSIC_PACKAGES = listOf("com.spotify.music")

/** Ce que le widget affiche. */
sealed interface MusicState {
    /** L'accès aux notifications n'est pas accordé : impossible de lire les sessions média. */
    data object NoAccess : MusicState

    /** Rien en lecture (aucune session Spotify, ou session sans morceau). */
    data object Idle : MusicState

    data class Track(
        val title: String,
        val artist: String,
        val art: Bitmap?,       // pochette, si le lecteur la fournit
        val playing: Boolean,
        val controls: MediaController.TransportControls,
    ) : MusicState
}

/**
 * Service vide : il n'existe que pour que le système nous autorise à lire les sessions média
 * (MediaSessionManager l'exige). Il ne lit aucune notification.
 */
class MusicListener : NotificationListenerService()

class MusicSource(private val context: Context) {

    private val listener = ComponentName(context, MusicListener::class.java)

    fun hasAccess(): Boolean =
        context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listener)

    /** L'écran système « accès aux notifications ». */
    fun openAccessSettings() = start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    /** Ouvre le premier lecteur installé de [MUSIC_PACKAGES]. */
    fun openPlayer() {
        val pm = context.packageManager
        MUSIC_PACKAGES.firstNotNullOfOrNull { pm.getLaunchIntentForPackage(it) }?.let(::start)
    }

    private fun start(intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
        }
    }

    /**
     * Le morceau, à l'abonnement puis à chaque changement (session, titre, lecture/pause).
     * Comme BatterySource : on se désabonne dès que plus personne ne collecte (accueil caché).
     * L'accès est revérifié à chaque abonnement (donc au retour des Paramètres).
     */
    fun updates(): Flow<MusicState> = callbackFlow {
        if (!hasAccess()) {
            trySend(MusicState.NoAccess)
            awaitClose { }
            return@callbackFlow
        }
        val sessions = context.getSystemService(MediaSessionManager::class.java)
        val handler = Handler(Looper.getMainLooper())
        var current: MediaController? = null

        fun emit() {
            trySend(stateOf(current))
        }

        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = emit()
            override fun onPlaybackStateChanged(state: PlaybackState?) = emit()
            override fun onSessionDestroyed() {
                current?.unregisterCallback(this)
                current = null
                emit()
            }
        }

        fun attach(controllers: List<MediaController>?) {
            val next = controllers.orEmpty()
                .filter { it.packageName in MUSIC_PACKAGES }
                .minByOrNull { MUSIC_PACKAGES.indexOf(it.packageName) }
            if (next?.sessionToken != current?.sessionToken) {
                current?.unregisterCallback(callback)
                current = next
                next?.registerCallback(callback, handler)
            }
            emit()
        }

        val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { attach(it) }
        try {
            sessions.addOnActiveSessionsChangedListener(sessionsListener, listener, handler)
            attach(sessions.getActiveSessions(listener))
        } catch (_: SecurityException) {
            trySend(MusicState.NoAccess) // accès retiré entre-temps
        }

        awaitClose {
            sessions.removeOnActiveSessionsChangedListener(sessionsListener)
            current?.unregisterCallback(callback)
        }
    }.distinctUntilChanged()

    private fun stateOf(controller: MediaController?): MusicState {
        val meta = controller?.metadata ?: return MusicState.Idle
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: return MusicState.Idle
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val state = controller.playbackState?.state
        val playing = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        return MusicState.Track(title, artist, art, playing, controller.transportControls)
    }
}
