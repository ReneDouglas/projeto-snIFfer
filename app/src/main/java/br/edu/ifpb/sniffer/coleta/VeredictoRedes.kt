package br.edu.ifpb.sniffer.coleta

import br.edu.ifpb.sniffer.dados.modelo.OrigemVeredito
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste
import br.edu.ifpb.sniffer.dados.modelo.Veredito

data class Consulta(val veredito: Veredito, val origem: OrigemVeredito)

/**
 * Memoria da sessao sobre quais redes entregam internet.
 *
 * A ideia que torna a medicao multi-AP barata: **ter internet e propriedade da
 * rede, nao do lugar**. Se um AP entregou internet uma vez, entrega onde quer que
 * seja audivel -- o backhaul e o mesmo. Entao basta testar uma vez e reusar.
 *
 * E os testes saem de graca: o celular ja faz roaming sozinho entre APs, e cada
 * troca rende um veredito novo por BSSID sem nenhuma associacao forcada.
 *
 * O veredito por BSSID tem precedencia sobre o por SSID. A presuncao por SSID
 * cobre APs nunca visitados, mas pode mentir se um AP especifico estiver com o
 * uplink caido e os irmaos nao -- por isso [Consulta.origem] vai para o CSV, e a
 * analise sabe distinguir medicao de presuncao.
 */
class VeredictoRedes {

    private val porBssid = mutableMapOf<String, Veredito>()
    private val porSsid = mutableMapOf<String, Veredito>()

    fun limpar() {
        porBssid.clear()
        porSsid.clear()
    }

    /** Registra o desfecho de um teste feito com o celular associado a este AP. */
    fun registrar(bssid: String?, ssid: String?, resultado: ResultadoTeste) {
        val veredito = when (resultado) {
            ResultadoTeste.OK -> Veredito.OK
            // TIMEOUT, PORTAL_CATIVO e ERRO_REDE: do ponto de vista do aluno,
            // nenhum deles entrega internet.
            ResultadoTeste.TIMEOUT,
            ResultadoTeste.PORTAL_CATIVO,
            ResultadoTeste.ERRO_REDE -> Veredito.SEM_INTERNET
            // Sem associacao nao ha o que registrar.
            ResultadoTeste.SEM_WIFI -> return
        }

        bssid?.let { porBssid[it] = veredito }
        // Uma rede conta como boa se QUALQUER AP dela entregou internet: um AP
        // ruim nao condena o SSID inteiro.
        ssid?.let { chave ->
            if (veredito == Veredito.OK || porSsid[chave] != Veredito.OK) {
                porSsid[chave] = veredito
            }
        }
    }

    fun consultar(bssid: String?, ssid: String?): Consulta {
        porBssid[bssid]?.let { return Consulta(it, OrigemVeredito.BSSID) }
        porSsid[ssid]?.let { return Consulta(it, OrigemVeredito.SSID) }
        return Consulta(Veredito.NAO_TESTADA, OrigemVeredito.NENHUM)
    }

    /**
     * A melhor rede aberta com internet confirmada entre as audiveis.
     * Vence a mais forte, como decidido. Alimenta a classificacao alcancavel.
     */
    fun melhorComInternet(abertas: List<RedeAberta>): RedeAberta? =
        abertas.filter { consultar(it.bssid, it.ssid).veredito == Veredito.OK }
            .maxByOrNull { it.rssi }

    /**
     * A rede aberta que melhor representa este ponto, com o veredito dela.
     * Alimenta as colunas `melhor_aberta_*` do CSV.
     *
     * Diferente de [melhorComInternet] de proposito: se NENHUMA aberta tem
     * internet confirmada, devolve a mais forte assim mesmo, com o veredito real
     * (SEM_INTERNET ou NAO_TESTADA). Reportar so as OK tornaria a coluna
     * degenerada -- ela nunca poderia valer SEM_INTERNET, e a linha diria
     * "nada testado" num ponto vermelho justamente por ter sido testado.
     */
    fun melhorAvaliada(abertas: List<RedeAberta>): Pair<RedeAberta, Consulta>? {
        val escolhida = melhorComInternet(abertas) ?: abertas.maxByOrNull { it.rssi } ?: return null
        return escolhida to consultar(escolhida.bssid, escolhida.ssid)
    }
}
