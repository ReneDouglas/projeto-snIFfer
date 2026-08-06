package br.edu.ifpb.sniffer.coleta

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Mantem uma referencia viva a [Network] do Wi-Fi e ao [WifiInfo] dela.
 *
 * A [Network] direciona o teste ativo por essa interface enquanto o 4G segue
 * servindo o resto do sistema. O [WifiInfo] e a fonte de SSID/BSSID/RSSI.
 *
 * Usa registerNetworkCallback (apenas observa) em vez de requestNetwork -- este
 * ultimo exigiria CHANGE_NETWORK_STATE e tentaria *levantar* uma rede.
 *
 * O pedido NAO exige NET_CAPABILITY_INTERNET de proposito. Uma rede com portal
 * cativo ou sem saida ainda e uma rede Wi-Fi valida, e medir exatamente esse caso
 * e o objetivo do survey.
 *
 * ## Por que FLAG_INCLUDE_LOCATION_INFO
 *
 * A partir do Android 12, SSID e BSSID sao informacao sensivel de localizacao e o
 * sistema os REDIGE (BSSID vira "02:00:00:00:00:00") a menos que o callback seja
 * registrado com essa flag. Sem ela o app conclui "nao conectado" mesmo com o
 * Wi-Fi ativo -- foi o que produziu 77% de SEM_WIFI no teste de campo do IFPB.
 */
class RedeWifiObservador(contexto: Context) {

    private val cm = contexto.applicationContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _rede = MutableStateFlow<Network?>(null)
    val rede: StateFlow<Network?> = _rede.asStateFlow()

    /** Dados da rede associada. Null quando nao ha Wi-Fi. */
    private val _info = MutableStateFlow<WifiInfo?>(null)
    val info: StateFlow<WifiInfo?> = _info.asStateFlow()

    private var registrado = false

    private fun aoDisponivel(network: Network) {
        _rede.value = network
    }

    private fun aoMudarCapacidades(network: Network, capacidades: NetworkCapabilities) {
        _rede.value = network
        // So sobrescrever quando vier WifiInfo de verdade. Eventos de capacidades
        // sem transportInfo acontecem em transicoes e em algumas ROMs; zerar aqui
        // faria o app cair no fallback deprecado, ler BSSID redigido e gravar o
        // ponto como "sem cobertura" num lugar com Wi-Fi perfeito -- a assinatura
        // exata do bug que esta correcao veio eliminar.
        (capacidades.transportInfo as? WifiInfo)?.let { _info.value = it }
    }

    private fun aoPerder(network: Network) {
        if (_rede.value == network) {
            _rede.value = null
            _info.value = null
        }
    }

    // O construtor que aceita flags so existe na API 31, dai os dois ramos.
    private val callback: ConnectivityManager.NetworkCallback =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) comLocalizacao() else simples()

    @RequiresApi(Build.VERSION_CODES.S)
    private fun comLocalizacao() = object : ConnectivityManager.NetworkCallback(
        FLAG_INCLUDE_LOCATION_INFO
    ) {
        override fun onAvailable(network: Network) = aoDisponivel(network)
        override fun onCapabilitiesChanged(network: Network, capacidades: NetworkCapabilities) =
            aoMudarCapacidades(network, capacidades)

        override fun onLost(network: Network) = aoPerder(network)
    }

    private fun simples() = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = aoDisponivel(network)
        override fun onCapabilitiesChanged(network: Network, capacidades: NetworkCapabilities) =
            aoMudarCapacidades(network, capacidades)

        override fun onLost(network: Network) = aoPerder(network)
    }

    fun registrar() {
        if (registrado) return
        val pedido = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        cm.registerNetworkCallback(pedido, callback)
        registrado = true
    }

    fun cancelar() {
        if (!registrado) return
        runCatching { cm.unregisterNetworkCallback(callback) }
        registrado = false
        _rede.value = null
        _info.value = null
    }
}
