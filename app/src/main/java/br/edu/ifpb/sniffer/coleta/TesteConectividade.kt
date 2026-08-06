package br.edu.ifpb.sniffer.coleta

import android.net.Network
import android.os.SystemClock
import android.util.Log
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

data class Medicao(val resultado: ResultadoTeste, val latenciaMs: Long?)

/**
 * Teste ativo da camada de rede.
 *
 * Usa HTTP 204 em vez de ping ICMP por dois motivos praticos: muitas redes
 * escolares bloqueiam ICMP de saida (o que pintaria tudo de vermelho com a
 * internet funcionando), e um ping nao detecta portal cativo -- que responde
 * rapido, mas nao entrega internet.
 *
 * A requisicao sai obrigatoriamente pela [Network] do Wi-Fi via
 * [Network.openConnection]. Isso forca o trafego pelo Wi-Fi sem prender o
 * processo inteiro com bindProcessToNetwork, que faria o app perder
 * conectividade justamente ao mapear uma zona morta.
 */
class TesteConectividade {

    suspend fun medir(redeWifi: Network?): Medicao = withContext(Dispatchers.IO) {
        if (redeWifi == null) return@withContext Medicao(ResultadoTeste.SEM_WIFI, null)

        var conexao: HttpURLConnection? = null
        val inicio = SystemClock.elapsedRealtime()
        try {
            conexao = (redeWifi.openConnection(URL(URL_TESTE)) as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                requestMethod = "GET"
                useCaches = false
                // Nao seguir redirect: e justamente o 302 que denuncia portal cativo.
                instanceFollowRedirects = false
                setRequestProperty("Connection", "close")
            }
            val codigo = conexao.responseCode
            val latencia = SystemClock.elapsedRealtime() - inicio

            if (codigo == 204) {
                Medicao(ResultadoTeste.OK, latencia)
            } else {
                // Qualquer outra coisa (200 com corpo, 302, 511) significa que algo
                // interceptou a requisicao: portal cativo.
                Log.d(TAG, "Resposta inesperada $codigo -- portal cativo")
                Medicao(ResultadoTeste.PORTAL_CATIVO, latencia)
            }
        } catch (e: SocketTimeoutException) {
            Medicao(ResultadoTeste.TIMEOUT, null)
        } catch (e: IOException) {
            Log.d(TAG, "Falha de rede no teste ativo: ${e.message}")
            Medicao(ResultadoTeste.ERRO_REDE, null)
        } finally {
            conexao?.disconnect()
        }
    }

    companion object {
        private const val TAG = "TesteConectividade"
        const val URL_TESTE = "http://connectivitycheck.gstatic.com/generate_204"
        const val TIMEOUT_MS = 2000
    }
}
