package com.example.launcher_hyprland.data

// Kotlin sans Compose : l'hébergement des widgets Android d'autres apps (étape 6b).

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import com.example.launcher_hyprland.model.NO_APP_WIDGET

/** Identifiant de NOTRE hôte auprès du système (libre ; il ne doit juste pas changer d'une version à l'autre). */
private const val HOST_ID = 1024

/**
 * Un seul [AppWidgetHost] pour toute l'app ([get]) : c'est lui qui reçoit les mises à jour des widgets
 * et les transmet aux vues créées par [createView]. Il n'écoute que pendant que l'accueil est visible
 * ([startListening] / [stopListening], appelés par MainActivity).
 */
class HostedWidgetSource private constructor(context: Context) {

    private val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    private val host = AppWidgetHost(context, HOST_ID)

    fun startListening() = host.startListening()
    fun stopListening() = host.stopListening()

    /** Les widgets proposés par les apps installées (non triés). */
    fun providers(): List<AppWidgetProviderInfo> = manager.installedProviders

    /** Réserve un nouvel id (à lier ensuite à un fournisseur, ou à rendre par [release]). */
    fun allocate(): Int = host.allocateAppWidgetId()

    /** Rend l'id au système (case fermée, autre widget choisi, choix annulé). */
    fun release(appWidgetId: Int) {
        if (appWidgetId != NO_APP_WIDGET) host.deleteAppWidgetId(appWidgetId)
    }

    /** Libère tous les ids de notre hôte que la disposition n'utilise plus (restes d'un plantage, d'un choix interrompu). */
    fun releaseUnused(used: Set<Int>) {
        for (id in host.appWidgetIds) if (id !in used) host.deleteAppWidgetId(id)
    }

    /** Vrai si l'utilisateur a déjà autorisé le launcher à lier des widgets (« toujours autoriser ») : lié sans boîte. */
    fun bindIfAllowed(appWidgetId: Int, info: AppWidgetProviderInfo): Boolean =
        manager.bindAppWidgetIdIfAllowed(appWidgetId, info.profile, info.provider, null)

    /** La boîte système « autoriser le launcher à créer des widgets ? », à ouvrir pour un résultat. */
    fun bindIntent(appWidgetId: Int, info: AppWidgetProviderInfo): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)

    /** Le fournisseur lié à l'id, ou null (id inconnu, app désinstallée). */
    fun info(appWidgetId: Int): AppWidgetProviderInfo? =
        if (appWidgetId == NO_APP_WIDGET) null else manager.getAppWidgetInfo(appWidgetId)

    /** Vrai s'il faut ouvrir l'écran de configuration du widget avant de l'afficher. */
    fun needsConfigure(info: AppWidgetProviderInfo): Boolean =
        info.configure != null &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL == 0

    /** L'écran de configuration, à ouvrir pour un résultat (refusé si l'activité n'est pas exportée). */
    fun configureIntent(appWidgetId: Int, info: AppWidgetProviderInfo): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .setComponent(info.configure)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)

    /** Secours pour une configuration non exportée : le système l'ouvre lui-même (résultat non suivi). */
    fun startConfigureFallback(activity: android.app.Activity, appWidgetId: Int) {
        host.startAppWidgetConfigureActivityForResult(activity, appWidgetId, 0, CONFIGURE_REQUEST, null)
    }

    /** La vue du widget ; [context] = celui de l'activité (thème). */
    fun createView(context: Context, appWidgetId: Int, info: AppWidgetProviderInfo): AppWidgetHostView =
        host.createView(context, appWidgetId, info)

    companion object {
        private const val CONFIGURE_REQUEST = 6_002

        @Volatile private var instance: HostedWidgetSource? = null

        fun get(context: Context): HostedWidgetSource =
            instance ?: synchronized(this) {
                instance ?: HostedWidgetSource(context.applicationContext).also { instance = it }
            }
    }
}
