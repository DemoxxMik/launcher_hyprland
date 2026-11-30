package com.example.launcher_hyprland.data

// Kotlin sans Compose : la liste des apps, gardée en mémoire pour toute l'app.

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Toutes les apps lançables, chargées UNE fois en arrière-plan (au démarrage du launcher, voir MainActivity),
 * puis tenues à jour app par app : installer, désinstaller ou mettre à jour une app ne recharge qu'elle.
 * Le lanceur et les favoris s'ouvrent donc sans attendre. Perdue seulement si Android arrête le launcher
 * (redémarrage du téléphone, réinstallation depuis Android Studio…) : elle est alors rechargée.
 *
 * Coût : les icônes restent en mémoire (deux images de 96 px par app, quelques Mo pour une centaine d'apps).
 */
class AppsRepository private constructor(context: Context) {

    private val source = AppsSource(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Chargement complet et mises à jour passent un par un (une mise à jour ne doit pas croiser le chargement)
    private val mutex = Mutex()

    private val _apps = MutableStateFlow<List<AppEntry>?>(null)

    /** Toutes les apps, triées par nom ; null pendant le premier chargement (quelques secondes). */
    val apps: StateFlow<List<AppEntry>?> = _apps.asStateFlow()

    // Le système prévient le launcher de chaque changement d'app (sur le fil principal, via ce Handler)
    private val callback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = refresh(packageName, user)
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refresh(packageName, user)
        override fun onPackageChanged(packageName: String, user: UserHandle) = refresh(packageName, user)
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            packageNames.forEach { refresh(it, user) }
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            packageNames.forEach { refresh(it, user) }
    }

    init {
        context.getSystemService(LauncherApps::class.java)
            .registerCallback(callback, Handler(Looper.getMainLooper()))
        scope.launch {
            mutex.withLock {
                val start = System.currentTimeMillis()
                _apps.value = source.load()
                Log.d("Launcher", "apps chargées en ${System.currentTimeMillis() - start} ms")
            }
        }
    }

    /** Recharge seulement les activités de [packageName] (vide si l'app a été désinstallée). */
    private fun refresh(packageName: String, user: UserHandle) {
        if (user != Process.myUserHandle()) return // AppsSource ne liste que le profil principal
        scope.launch {
            mutex.withLock {
                val current = _apps.value ?: return@withLock // le chargement complet la verra de toute façon
                val fresh = source.loadPackage(packageName)
                _apps.value = (current.filter { it.component.packageName != packageName } + fresh)
                    .sortedBy { it.label.lowercase() }
            }
        }
    }

    companion object {
        @Volatile private var instance: AppsRepository? = null

        /** La première demande lance le chargement en arrière-plan ; ensuite, toujours la même instance. */
        fun get(context: Context): AppsRepository =
            instance ?: synchronized(this) {
                instance ?: AppsRepository(context.applicationContext).also { instance = it }
            }
    }
}
