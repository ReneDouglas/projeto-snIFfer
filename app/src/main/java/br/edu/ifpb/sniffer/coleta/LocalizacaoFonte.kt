package br.edu.ifpb.sniffer.coleta

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Fluxo de posicoes do GPS, com alta precisao. */
class LocalizacaoFonte(contexto: Context) {

    private val cliente =
        LocationServices.getFusedLocationProviderClient(contexto.applicationContext)

    @SuppressLint("MissingPermission")
    fun atualizacoes(): Flow<Location> = callbackFlow {
        val pedido = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVALO_MS)
            .setMinUpdateIntervalMillis(INTERVALO_MINIMO_MS)
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(resultado: LocationResult) {
                resultado.lastLocation?.let { trySend(it) }
            }
        }

        cliente.requestLocationUpdates(pedido, callback, Looper.getMainLooper())
        awaitClose { cliente.removeLocationUpdates(callback) }
    }

    companion object {
        private const val INTERVALO_MS = 2000L
        private const val INTERVALO_MINIMO_MS = 1000L
    }
}
