package com.monitorveicular.hondash

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.monitorveicular.hondash.data.JsonStore
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.data.TelemetryRepository
import com.monitorveicular.hondash.domain.Parking
import com.monitorveicular.hondash.domain.ParkingSpot
import com.monitorveicular.hondash.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Guarda onde o carro foi estacionado: quando a ECU para de responder (ignição desligada),
 * salva a localização atual. Enquanto o carro está ligado, guarda a última posição conhecida
 * para usar caso o Android não entregue a localização com o app em segundo plano.
 */
class ParkingTracker(private val context: Context, private val repo: TelemetryRepository,
                     private val settings: SettingsStore, private val store: JsonStore<List<ParkingSpot>>) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var lastFix: Location? = null

    fun start() {
        scope.launch {
            var wasConnected = false
            repo.connection.collect { st ->
                val connected = st is ConnectionState.Connected
                if (wasConnected && !connected && settings.settings.value.parkingAuto) {
                    saveNow(auto = true)
                }
                wasConnected = connected
            }
        }
        scope.launch {
            while (isActive) {
                if (repo.connection.value is ConnectionState.Connected && hasPermission(context)) {
                    lastKnown()?.let { lastFix = it }
                }
                delay(30_000)
            }
        }
    }

    /** Salva a posição atual (ou a última conhecida). Retorna o local salvo ou null. */
    suspend fun saveNow(auto: Boolean = false): ParkingSpot? {
        if (!hasPermission(context)) { repo.log("Estacionamento: sem permissão de localização"); return null }
        val loc = current() ?: lastFix ?: lastKnown()
        if (loc == null) { repo.log("Estacionamento: localização indisponível"); return null }
        val spot = ParkingSpot(System.currentTimeMillis(), loc.latitude, loc.longitude,
            if (loc.hasAccuracy()) loc.accuracy else null, auto, address(loc))
        store.update { Parking.add(it, spot) }
        repo.log("Local do carro salvo: ${spot.latLon}")
        return spot
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(): Location? = runCatching {
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
    }.getOrNull()

    @SuppressLint("MissingPermission")
    private suspend fun current(): Location? = runCatching {
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val provider = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstOrNull { lm.isProviderEnabled(it) }
            ?: return null
        if (Build.VERSION.SDK_INT < 30) return lastKnown()
        withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine { cont ->
                val cancel = android.os.CancellationSignal()
                cont.invokeOnCancellation { cancel.cancel() }
                lm.getCurrentLocation(provider, cancel, ContextCompat.getMainExecutor(context)) { cont.resume(it) }
            }
        }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private suspend fun address(loc: Location): String? = withContext(Dispatchers.IO) {
        runCatching {
            if (!Geocoder.isPresent()) return@runCatching null
            Geocoder(context, Locale("pt", "BR")).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()?.let { a ->
                listOfNotNull(a.thoroughfare?.let { t -> t + (a.subThoroughfare?.let { ", $it" } ?: "") }, a.subLocality, a.locality)
                    .joinToString(" - ").ifBlank { a.getAddressLine(0) }
            }
        }.getOrNull()
    }

    companion object {
        fun hasPermission(context: Context) = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

        fun hasBackgroundPermission(context: Context) = Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
}
