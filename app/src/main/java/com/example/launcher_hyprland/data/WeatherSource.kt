package com.example.launcher_hyprland.data

// Kotlin sans Compose : la météo actuelle à la position approximative du téléphone.
// Service : Open-Meteo (gratuit, sans compte ni clé). On n'envoie que la position arrondie à ~1 km.

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Le temps qu'il fait, regroupé en grandes familles (une icône et un mot chacune). */
enum class WeatherKind(val label: String) {
    CLEAR("dégagé"),
    PARTLY("éclaircies"),
    CLOUDY("nuageux"),
    FOG("brouillard"),
    DRIZZLE("bruine"),
    RAIN("pluie"),
    SNOW("neige"),
    STORM("orage"),
}

/** Code météo WMO (celui d'Open-Meteo) → famille. */
fun weatherKindOf(code: Int): WeatherKind = when (code) {
    0 -> WeatherKind.CLEAR
    1, 2 -> WeatherKind.PARTLY
    3 -> WeatherKind.CLOUDY
    45, 48 -> WeatherKind.FOG
    in 51..57 -> WeatherKind.DRIZZLE
    in 61..67, in 80..82 -> WeatherKind.RAIN
    in 71..77, 85, 86 -> WeatherKind.SNOW
    in 95..99 -> WeatherKind.STORM
    else -> WeatherKind.CLOUDY
}

@Serializable
data class Weather(
    val temperature: Int,   // °C, arrondi
    val code: Int,          // code WMO
    val isDay: Boolean,
    val fetchedAt: Long,    // System.currentTimeMillis() de la lecture
) {
    val kind: WeatherKind get() = weatherKindOf(code)
}

/** Ce que le widget affiche : la dernière météo connue (ou null) et, s'il y a lieu, ce qui manque. */
data class WeatherReport(
    val weather: Weather?,
    val needsPermission: Boolean = false,
    val problem: String? = null,
)

private const val PREFS_NAME = "weather"
private const val KEY_LAST = "last"     // la dernière météo, en JSON : affichée tout de suite au retour
private const val KEY_LAT = "lat"       // la dernière position connue (secours si aucune n'est disponible)
private const val KEY_LON = "lon"
private val REFRESH = 30.minutes
private val RETRY = 5.minutes
private val LOCATION_TIMEOUT = 15.seconds
private val LOCATION_MAX_AGE = 180.minutes

private val json = Json { ignoreUnknownKeys = true }

@Serializable
private data class OpenMeteoResponse(val current: OpenMeteoCurrent)

@Serializable
private data class OpenMeteoCurrent(
    @SerialName("temperature_2m") val temperature: Double,
    @SerialName("weather_code") val code: Int,
    @SerialName("is_day") val isDay: Int,
)

class WeatherSource(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Ouvre l'appli Météo du Pixel, s'il y en a une (sinon rien). */
    fun openWeatherApp() {
        val intent = context.packageManager.getLaunchIntentForPackage(WEATHER_APP) ?: return
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
        }
    }

    /**
     * La dernière météo connue tout de suite, puis une nouvelle lecture toutes les 30 min
     * (seulement tant que quelqu'un collecte : accueil visible). Erreur réseau : on garde l'ancienne
     * valeur, avec un message, et on réessaie dans 5 min.
     */
    fun updates(): Flow<WeatherReport> = flow {
        var last = cached()
        if (!hasPermission()) {
            emit(WeatherReport(last, needsPermission = true))
            return@flow
        }
        emit(WeatherReport(last))
        while (true) {
            val age = (System.currentTimeMillis() - (last?.fetchedAt ?: 0L)).milliseconds
            if (age < REFRESH) delay(REFRESH - age)
            val fresh = try {
                fetch()
            } catch (_: IOException) {
                null
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: SecurityException) {
                null
            }
            if (fresh != null) {
                last = fresh
                prefs.edit { putString(KEY_LAST, json.encodeToString(fresh)) }
                emit(WeatherReport(fresh))
            } else {
                emit(WeatherReport(last, problem = "météo indisponible"))
                delay(RETRY)
            }
        }
    }

    private fun cached(): Weather? = prefs.getString(KEY_LAST, null)?.let {
        try {
            json.decodeFromString<Weather>(it)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private suspend fun fetch(): Weather? {
        val location = location()
        val lat: Double
        val lon: Double
        if (location != null) {
            lat = location.latitude
            lon = location.longitude
            prefs.edit { putFloat(KEY_LAT, lat.toFloat()); putFloat(KEY_LON, lon.toFloat()) }
        } else if (prefs.contains(KEY_LAT)) {
            lat = prefs.getFloat(KEY_LAT, 0f).toDouble()
            lon = prefs.getFloat(KEY_LON, 0f).toDouble()
        } else {
            return null // jamais eu de position
        }
        val url = URL(
            String.format(
                Locale.ROOT,
                "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
                    "&current=temperature_2m,weather_code,is_day&timezone=auto",
                lat,
                lon,
            ),
        )
        val text = withContext(Dispatchers.IO) {
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
        val current = json.decodeFromString<OpenMeteoResponse>(text).current
        return Weather(
            temperature = Math.round(current.temperature).toInt(),
            code = current.code,
            isDay = current.isDay == 1,
            fetchedAt = System.currentTimeMillis(),
        )
    }

    /** Une position approximative : la dernière connue si elle est récente, sinon une nouvelle (15 s max). */
    @SuppressLint("MissingPermission") // vérifiée par hasPermission() avant tout appel
    private suspend fun location(): Location? {
        if (!hasPermission()) return null
        val manager = context.getSystemService(LocationManager::class.java)
        val providers = manager.getProviders(true)
        val last = providers.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
        if (last != null && (System.currentTimeMillis() - last.time).milliseconds < LOCATION_MAX_AGE) return last
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { it in providers } ?: return last
        val fresh = withTimeoutOrNull(LOCATION_TIMEOUT) {
            suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                manager.getCurrentLocation(provider, signal, context.mainExecutor) { cont.resume(it) }
            }
        }
        return fresh ?: last
    }

    companion object {
        /** L'appli Météo du Pixel : ouverte au toucher sur la météo. */
        const val WEATHER_APP = "com.google.android.apps.weather"
    }
}
