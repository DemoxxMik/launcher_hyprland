package com.example.launcher_hyprland.data

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.util.Log
import android.view.KeyEvent

/** Appelé par l'alarme de [SleepTimer] : met le média en pause, verrouille, efface le minuteur. */
class SleepLockReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Log.d("Launcher", "sleep timer fired")
        val timer = SleepTimer(context)

        // Comme le bouton « pause » d'un casque : appui puis relâchement. PAUSE (et pas PLAY_PAUSE) :
        // ne relance jamais une lecture déjà arrêtée.
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))

        // L'admin a pu être retiré depuis le départ du minuteur : lockNow() planterait
        if (timer.isAdminActive()) {
            context.getSystemService(DevicePolicyManager::class.java).lockNow()
        }
        timer.clear()
    }
}
