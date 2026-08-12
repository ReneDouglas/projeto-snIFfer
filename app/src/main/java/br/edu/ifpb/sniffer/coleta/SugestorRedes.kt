package br.edu.ifpb.sniffer.coleta

import android.content.Context
import android.net.MacAddress
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.SystemClock
import android.util.Log

/**
 * Sugere ao Android as redes abertas ouvidas, para ele circular entre elas sozinho
 * durante a caminhada.
 *
 * E o que torna a medicao multi-AP passiva: sem isso, testar cada rede exigiria um
 * dialogo do sistema por rede, com o aluno tocando enquanto anda. Com sugestoes o
 * sistema decide quando trocar, e o app apenas mede o que aparecer -- cada troca
 * rende um veredito novo de graca.
 *
 * Em troca, perde-se o controle de QUANDO cada rede sera testada, e a camada de
 * experiencia deixa de refletir uma escolha do aluno: passa a medir o que o
 * Android decidiu. Consequencia aceita (D17 no CONTEXTO.md).
 *
 * O sistema pede aprovacao numa notificacao na primeira vez. Se o aluno recusar, a
 * coleta continua funcionando -- so perde a troca automatica.
 */
class SugestorRedes(contexto: Context) {

    private val wifiManager =
        contexto.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    /**
     * UNIAO de todas as redes abertas ja ouvidas na sessao, e nao so as audiveis
     * agora.
     *
     * Registrar so o audivel do instante faria a lista encolher a cada passo: uma
     * rede sugerida no Bloco 2 seria desregistrada ao chegar no Bloco 6, e como o
     * SSID ja estaria "conhecido", nunca voltaria a ser sugerida na volta. A
     * feature se desmontaria sozinha ao longo da caminhada.
     */
    private val conhecidas = mutableMapOf<String, RedeAberta>()

    private var sugestoesAtuais: List<WifiNetworkSuggestion> = emptyList()
    private var ssidsRegistrados: Set<String> = emptySet()
    private var ultimaTentativaMs = 0L
    private var foco: RedeAberta? = null

    fun atualizar(abertas: List<RedeAberta>) {
        for (rede in abertas) {
            if (rede.ssid.isBlank()) continue
            if (!conhecidas.containsKey(rede.ssid)) conhecidas[rede.ssid] = rede
        }

        // Durante a janela guiada, a lista normal nao pode desfazer o foco no AP
        // atual. Ainda acumulamos as redes vistas para restaura-las no final.
        if (foco != null) return

        // Nada mudou e o que esta registrado ja cobre tudo que se conhece.
        if (ssidsRegistrados == conhecidas.keys) return

        // Se o aluno recusou a aprovacao, o add falha sempre. Sem esta janela o
        // ciclo remover+adicionar rodaria a cada amostra (4 s), martelando o
        // binder e reiniciando a associacao do sistema. Com ela, o app ainda
        // volta a tentar -- ele pode aprovar pelas Configuracoes no meio da aula.
        val agora = SystemClock.elapsedRealtime()
        if (agora - ultimaTentativaMs < INTERVALO_TENTATIVA_MS) return
        ultimaTentativaMs = agora

        registrar(conhecidas.values.toList(), fixarBssid = false)
    }

    /**
     * Orienta o Android para um AP especifico da fila. Ainda e uma sugestao: o
     * sistema pode recusar ou escolher nao associar, e esse caso vira
     * SEM_ASSOCIACAO depois de 20 segundos.
     */
    fun focar(rede: RedeAberta) {
        if (foco?.bssid.equals(rede.bssid, ignoreCase = true)) return
        foco = rede
        registrar(listOf(rede), fixarBssid = true)
    }

    /** Volta a sugerir a uniao das redes conhecidas depois da parada guiada. */
    fun liberarFoco() {
        if (foco == null) return
        foco = null
        registrar(conhecidas.values.toList(), fixarBssid = false)
    }

    private fun registrar(redes: List<RedeAberta>, fixarBssid: Boolean) {
        val lista = redes.mapNotNull { sugestaoDe(it, fixarBssid) }
        if (lista.isEmpty()) return

        // O sistema recusa duplicatas, entao remove-se o conjunto anterior antes
        // de registrar o novo.
        remover()

        val status = runCatching { wifiManager.addNetworkSuggestions(lista) }
            .onFailure { Log.w(TAG, "Sem permissao para sugerir redes", it) }
            .getOrNull()

        if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS) {
            sugestoesAtuais = lista
            // A chave vem do nosso proprio mapa, e NAO de WifiNetworkSuggestion.
            // getSsid() so existe na API 30 e lancaria NoSuchMethodError no
            // Android 10 -- dentro do laco de coleta, o que zeraria a sessao
            // inteira sem nada visivel na tela.
            ssidsRegistrados = redes.map { it.ssid }.toSet()
            Log.d(TAG, "${lista.size} redes abertas sugeridas")
        } else {
            Log.w(TAG, "Sugestao de redes recusada (status=$status)")
        }
    }

    private fun sugestaoDe(rede: RedeAberta, fixarBssid: Boolean): WifiNetworkSuggestion? {
        val construtor = WifiNetworkSuggestion.Builder()
            .setSsid(rede.ssid)
            .setIsAppInteractionRequired(false)

        if (fixarBssid) {
            val configurado = runCatching {
                construtor.setBssid(MacAddress.fromString(rede.bssid))
            }.onFailure { Log.w(TAG, "BSSID invalido para sugestao guiada", it) }
            if (configurado.isFailure) return null
        }

        // setIsEnhancedOpen existe desde a API 29, junto com o proprio Builder.
        if (rede.ehOwe) construtor.setIsEnhancedOpen(true)

        return runCatching { construtor.build() }
            .onFailure { Log.w(TAG, "SSID invalido para sugestao: ${rede.ssid}", it) }
            .getOrNull()
    }

    /**
     * Retira as sugestoes registradas.
     *
     * So esquece a lista se o sistema confirmar a remocao. Zerar as referencias
     * numa falha deixaria sugestoes ativas que o app nunca mais conseguiria
     * remover -- elas sobrevivem a reboot e so sairiam desinstalando o app.
     */
    fun remover() {
        if (sugestoesAtuais.isEmpty()) return
        val status = runCatching { wifiManager.removeNetworkSuggestions(sugestoesAtuais) }
            .onFailure { Log.w(TAG, "Falha ao remover sugestoes", it) }
            .getOrNull()

        if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS) {
            sugestoesAtuais = emptyList()
            ssidsRegistrados = emptySet()
        } else {
            Log.w(TAG, "Remocao de sugestoes recusada (status=$status); mantendo referencia")
        }
    }

    /** Zera tambem a memoria da sessao. Usar entre caminhadas. */
    fun limpar() {
        remover()
        conhecidas.clear()
        foco = null
        ultimaTentativaMs = 0L
    }

    companion object {
        private const val TAG = "SugestorRedes"

        /** Janela minima entre tentativas de registrar sugestoes. */
        const val INTERVALO_TENTATIVA_MS = 20_000L

        /**
         * Remove TODAS as sugestoes deste app, inclusive as que sobraram de um
         * processo morto.
         *
         * `onDestroy()` nao e chamado quando o sistema mata o processo (OOM,
         * force-stop, swipe da lista de recentes), entao a "rede de seguranca" do
         * servico nao cobre esse caso. Sem esta limpeza no arranque, as sugestoes
         * sobrevivem a reboot.
         *
         * Lista vazia significa "remova todas as minhas sugestoes" a partir da
         * API 30. Em API 29 nao ha equivalente, e o residuo so sai desinstalando.
         */
        fun limparResiduos(contexto: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                Log.d(TAG, "API 29 nao suporta limpeza em massa de sugestoes")
                return
            }
            val gerente = contexto.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            runCatching { gerente.removeNetworkSuggestions(emptyList()) }
                .onSuccess { Log.d(TAG, "Sugestoes residuais removidas (status=$it)") }
                .onFailure { Log.w(TAG, "Falha ao limpar sugestoes residuais", it) }
        }
    }
}
