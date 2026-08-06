package br.edu.ifpb.sniffer.coleta

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.SystemClock
import android.util.Log

/** Leitura instantanea do AP conectado, do melhor vizinho e das redes abertas. */
data class LeituraWifi(
    val conectado: Boolean,
    val ssid: String? = null,
    val bssid: String? = null,
    val rssi: Int? = null,
    val frequenciaMhz: Int? = null,
    val canal: Int? = null,
    val linkSpeedMbps: Int? = null,
    val melhorBssidVisivel: String? = null,
    val melhorRssiVisivel: Int? = null,
    val qtdApsVisiveis: Int = 0,
    /** APs sem senha ouvidos aqui, do mais forte para o mais fraco. Um item por AP. */
    val redesAbertas: List<RedeAberta> = emptyList()
) {
    /**
     * Quanto o celular esta perdendo por nao trocar de AP. Acima de ~10 dB e
     * sticky client: existe cobertura boa aqui, o roaming e que falhou.
     */
    val deltaSticky: Int?
        get() = if (rssi != null && melhorRssiVisivel != null) melhorRssiVisivel - rssi else null

    /**
     * Quantas REDES abertas distintas, nao quantos APs.
     *
     * Um corredor coberto por 9 APs do mesmo SSID e uma rede, nao nove. A coluna
     * do CSV promete "redes", entao e isto que ela recebe; a lista por AP continua
     * inteira em `redes_abertas_detalhe`.
     */
    val qtdRedesAbertas: Int
        get() = redesAbertas.distinctBy { it.ssid }.size
}

/**
 * Le o estado do Wi-Fi.
 *
 * ## De onde vem cada campo, e por que
 *
 * - **SSID/BSSID** vem do [WifiInfo] entregue pelo [RedeWifiObservador], que
 *   registra o callback com FLAG_INCLUDE_LOCATION_INFO. Sao os unicos campos que
 *   o Android 12+ REDIGE por serem informacao sensivel de localizacao.
 * - **RSSI, frequencia e link speed** vem de `connectionInfo`, que nunca e
 *   redigido e e atualizado a cada polling do framework. O `WifiInfo` de dentro do
 *   `transportInfo` so muda quando o sistema emite `onCapabilitiesChanged`, o que
 *   e reduzido com a tela apagada -- justamente o modo de coleta. Tirar o RSSI de
 *   la arriscaria congelar o sinal no valor da associacao inicial e pintar de
 *   verde uma zona morta.
 *
 * ## Idade da varredura
 *
 * [WifiManager.getScanResults] devolve um CACHE. Em modo conectado o framework faz
 * backoff das varreduras (20s, 40s, 80s, 160s) exatamente quando a rede esta boa,
 * e mais ainda com a tela apagada. A 1,3 m/s, um cache de 160 s descreve o
 * ambiente de 200 m atras -- e a camada "alcancavel" inteira sai errada, com vies
 * correlacionado a posicao, que e a unica variavel do survey.
 *
 * Duas defesas: descartar resultados mais velhos que [IDADE_MAXIMA_MS] e pedir
 * varredura nova a cada [INTERVALO_VARREDURA_MS], dentro do limite de 4 por 2 min.
 */
class WifiFonte(contexto: Context) {

    private val wifiManager =
        contexto.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private var ultimaVarreduraSolicitadaMs = 0L

    @Suppress("DEPRECATION")
    fun ler(infoDaRede: WifiInfo?): LeituraWifi {
        solicitarVarredura()

        val legado = informacaoLegada()
        // Identidade do caminho nao redigido; sinal do caminho sempre fresco.
        val identidade = infoDaRede ?: legado
        val sinal = legado ?: infoDaRede

        val scans = varrer()

        val abertas = scans
            .filter { it.ehAberta() }
            .mapNotNull { resultado ->
                val ssid = resultado.SSID?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val bssid = resultado.BSSID ?: return@mapNotNull null
                RedeAberta(ssid, bssid, resultado.level, resultado.ehOwe())
            }
            .sortedByDescending { it.rssi }

        val bssid = identidade?.bssid
        if (!ehConectado(bssid)) {
            return LeituraWifi(
                conectado = false,
                qtdApsVisiveis = scans.size,
                redesAbertas = abertas
            )
        }

        val ssid = identidade?.ssid?.trim('"')
            ?.takeIf { it.isNotBlank() && it != SSID_DESCONHECIDO }
        val frequencia = sinal?.frequency ?: 0
        // Compara so contra APs do mesmo SSID: trocar para outra rede nao e roaming.
        val melhor = scans
            .filter { it.SSID == ssid && it.BSSID != bssid }
            .maxByOrNull { it.level }

        return LeituraWifi(
            conectado = true,
            ssid = ssid,
            bssid = bssid,
            rssi = sinal?.rssi,
            frequenciaMhz = frequencia.takeIf { it > 0 },
            canal = canalDe(frequencia),
            linkSpeedMbps = sinal?.linkSpeed?.takeIf { it > 0 },
            melhorBssidVisivel = melhor?.BSSID,
            melhorRssiVisivel = melhor?.level,
            qtdApsVisiveis = scans.size,
            redesAbertas = abertas
        )
    }

    /**
     * Pede varredura nova, no maximo a cada [INTERVALO_VARREDURA_MS].
     *
     * O Android 10+ limita apps em primeiro plano a 4 varreduras por 2 minutos.
     * 30 s cabe folgadamente nesse limite e mantem o cache quente.
     */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun solicitarVarredura() {
        val agora = SystemClock.elapsedRealtime()
        if (agora - ultimaVarreduraSolicitadaMs < INTERVALO_VARREDURA_MS) return
        ultimaVarreduraSolicitadaMs = agora
        runCatching { wifiManager.startScan() }
            .onFailure { Log.d(TAG, "startScan recusado: ${it.message}") }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun informacaoLegada(): WifiInfo? = try {
        wifiManager.connectionInfo
    } catch (e: SecurityException) {
        Log.w(TAG, "Sem permissao para ler connectionInfo", e)
        null
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun varrer(): List<ScanResult> {
        val bruto = try {
            wifiManager.scanResults ?: emptyList()
        } catch (e: SecurityException) {
            Log.w(TAG, "Sem permissao para ler scanResults", e)
            return emptyList()
        }

        if (bruto.isEmpty()) return emptyList()

        val agoraUs = SystemClock.elapsedRealtimeNanos() / 1_000
        val frescos = bruto.filter { estaFresco(it.timestamp, agoraUs) }

        if (frescos.isEmpty()) {
            // Cache inteiro velho. Devolver lista vazia faria o app AFIRMAR "zona
            // morta" -- `qtd_aps_visiveis = 0` tem esse significado no contrato, e
            // a camada alcancavel viraria CINZA num corredor cheio de Wi-Fi.
            // Reportar cobertura defasada e menos errado que inventar ausencia de
            // cobertura. Acontece sobretudo na primeira amostra da sessao, antes
            // de a varredura pedida ter voltado.
            Log.d(TAG, "Nenhum scan fresco; usando o cache antigo para nao inventar zona morta")
            return bruto
        }

        if (frescos.size < bruto.size) {
            Log.d(TAG, "${bruto.size - frescos.size} resultados de scan descartados por idade")
        }
        return frescos
    }

    companion object {
        private const val TAG = "WifiFonte"

        /** Valor que o Android devolve quando redige o BSSID por falta de permissao. */
        private const val BSSID_REDIGIDO = "02:00:00:00:00:00"
        private const val BSSID_NULO = "00:00:00:00:00:00"
        private const val SSID_DESCONHECIDO = "<unknown ssid>"

        /** Acima disso o resultado de varredura descreve outro lugar. */
        const val IDADE_MAXIMA_MS = 45_000L

        /**
         * O limite do Android 10+ e de 4 varreduras numa janela FIXA de 2 min, com
         * reset -- nao deslizante. Com 30 s os pedidos caem em 0/30/60/90 e o de
         * 120 s e recusado. 35 s cabe de fato.
         */
        const val INTERVALO_VARREDURA_MS = 35_000L

        /**
         * O resultado de varredura ainda descreve o lugar onde estamos?
         *
         * `ScanResult.timestamp` vem em MICROSSEGUNDOS desde o boot, na mesma base
         * de `elapsedRealtime`. Funcao pura para poder ser testada: e a defesa
         * contra o cache descrever o ambiente de centenas de metros atras.
         */
        fun estaFresco(timestampUs: Long, agoraUs: Long): Boolean =
            agoraUs - timestampUs <= IDADE_MAXIMA_MS * 1_000

        /**
         * Ha conexao Wi-Fi utilizavel?
         *
         * Funcao pura para poder ser testada: e exatamente a logica que produziu
         * 77% de SEM_WIFI em campo quando lia o BSSID redigido. Com transportInfo
         * o networkId costuma vir -1 mesmo conectado, entao o criterio e o BSSID.
         */
        fun ehConectado(bssid: String?): Boolean =
            bssid != null && bssid != BSSID_REDIGIDO && bssid != BSSID_NULO

        /** Converte frequencia em canal. Cobre 2.4 GHz, 5 GHz e 6 GHz (Wi-Fi 6E). */
        fun canalDe(frequenciaMhz: Int): Int? = when {
            frequenciaMhz == 2484 -> 14
            frequenciaMhz in 2412..2472 -> (frequenciaMhz - 2407) / 5
            frequenciaMhz in 5160..5885 -> (frequenciaMhz - 5000) / 5
            frequenciaMhz in 5955..7115 -> (frequenciaMhz - 5950) / 5
            else -> null
        }
    }
}
