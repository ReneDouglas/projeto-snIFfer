package br.edu.ifpb.sniffer.coleta

import android.net.wifi.ScanResult

/** Uma rede aberta ouvida na varredura. Aberta = sem senha, testável sem credencial. */
data class RedeAberta(
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    /**
     * OWE ("Enhanced Open") tambem dispensa senha, mas o sistema so casa uma
     * sugestao com ela se a sugestao declarar `setIsEnhancedOpen(true)`. Sem essa
     * distincao a rede seria sugerida como aberta comum, nunca conectaria, nunca
     * seria testada, e o mapa a daria como sem internet sem ter medido nada.
     */
    val ehOwe: Boolean = false
)

/** Marcadores de seguranca que aparecem em [ScanResult.capabilities]. */
private val SEGURANCAS = listOf("WPA", "RSN", "PSK", "EAP", "SAE", "WEP")

/**
 * A rede e aberta (sem senha)?
 *
 * Funcao pura sobre o texto de capabilities, separada de [ScanResult] de proposito:
 * assim da para testar as combinacoes reais numa JVM, sem aparelho.
 *
 * OWE ("Enhanced Open") entra como ABERTA mesmo trazendo RSN no texto: ele cifra
 * o enlace mas nao pede credencial nenhuma, entao o aluno consegue conectar. Como
 * a verificacao de OWE vem antes, um "[RSN-OWE-CCMP][ESS]" e classificado certo.
 */
fun ehSegurancaAberta(capabilities: String?): Boolean {
    val texto = capabilities?.uppercase() ?: return false
    if (texto.contains("OWE")) return true
    return SEGURANCAS.none { texto.contains(it) }
}

/** A rede usa OWE (Enhanced Open)? Sem senha, mas com enlace cifrado. */
fun ehSegurancaOwe(capabilities: String?): Boolean =
    capabilities?.uppercase()?.contains("OWE") == true

fun ScanResult.ehAberta(): Boolean = ehSegurancaAberta(capabilities)

fun ScanResult.ehOwe(): Boolean = ehSegurancaOwe(capabilities)

/**
 * Serializa a lista para uma unica coluna do CSV: `ssid~bssid~rssi;ssid~bssid~rssi`.
 *
 * Os separadores sao removidos do SSID para nao quebrarem o formato. Um SSID com
 * `~` no nome perde o caractere -- preferivel a corromper a coluna inteira.
 */
fun List<RedeAberta>.paraTexto(): String = joinToString(";") { rede ->
    val ssid = rede.ssid.replace('~', '_').replace(';', '_').replace(',', '_')
    "$ssid~${rede.bssid}~${rede.rssi}"
}
