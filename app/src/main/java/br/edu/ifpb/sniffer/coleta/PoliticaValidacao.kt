package br.edu.ifpb.sniffer.coleta

import br.edu.ifpb.sniffer.dados.local.RedeFaixa
import br.edu.ifpb.sniffer.dados.local.RepositorioRedes

/** Regras pequenas e puras que decidem quando interromper a caminhada. */
object PoliticaValidacao {
    const val RSSI_MINIMO_DBM = -70
    const val AMOSTRAS_CONSECUTIVAS = 2
    const val MAXIMO_REDES = 3
    const val JANELA_TOTAL_MS = 60_000L
    const val JANELA_POR_REDE_MS = 20_000L
    const val COOLDOWN_MS = 3 * 60_000L

    fun candidatas(
        abertas: List<RedeAberta>,
        registros: List<RedeFaixa>,
        vistasConsecutivas: Map<String, Int>,
        agora: Long,
        testadaDiretamente: (String) -> Boolean
    ): List<RedeAberta> {
        val porBssid = registros.groupBy { RepositorioRedes.chaveBssid(it.bssid) }

        return abertas
            .distinctBy { RepositorioRedes.chaveBssid(it.bssid) }
            .asSequence()
            .filter { it.rssi >= RSSI_MINIMO_DBM }
            .filter { rede ->
                val chave = RepositorioRedes.chaveBssid(rede.bssid)
                (vistasConsecutivas[chave] ?: 0) >= AMOSTRAS_CONSECUTIVAS
            }
            .filterNot { testadaDiretamente(it.bssid) }
            .filter { rede ->
                val chave = RepositorioRedes.chaveBssid(rede.bssid)
                val ultimaTentativa = porBssid[chave].orEmpty()
                    .mapNotNull { it.ultimaTentativaMillis }
                    .maxOrNull()
                ultimaTentativa == null || agora - ultimaTentativa >= COOLDOWN_MS
            }
            .sortedByDescending { it.rssi }
            .take(MAXIMO_REDES)
            .toList()
    }
}
