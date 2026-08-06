package br.edu.ifpb.sniffer.dados.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.Classificacao
import br.edu.ifpb.sniffer.dados.modelo.OrigemVeredito
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste
import br.edu.ifpb.sniffer.dados.modelo.Veredito

/**
 * Uma amostra do site survey.
 *
 * Campos anulaveis representam ausencia de dado e viram celula vazia no CSV --
 * nunca 0 ou "N/A", para o dashboard nao confundir ausencia com medicao.
 *
 * [idAluno] fica vazio durante a coleta: o nome so e pedido na hora de exportar,
 * e o exportador o escreve em todas as linhas.
 *
 * [dataLocal] + [hora] + [andar] formam a chave do balde temporal: dentro de um
 * mesmo balde, apenas a caminhada mais recente sobrevive (ver [PontoColetaDao]).
 * Sao materializados em vez de derivados de [timestampMillis] na consulta porque
 * o SQLite nao tem fuso horario -- calcular a hora local em SQL erraria.
 */
@Entity(
    tableName = "pontos",
    indices = [Index(value = ["dataLocal", "hora", "andar"])]
)
data class PontoColeta(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val idAluno: String,
    val idDispositivo: String,

    /** Identifica uma caminhada (um ciclo iniciar -> parar). */
    val sessaoId: Long,

    /** Epoch millis UTC. Formatado como ISO-8601 com offset apenas na exportacao. */
    val timestampMillis: Long,
    /** Data local no formato ISO, ex. "2026-08-05". */
    val dataLocal: String,
    /** Hora local do dia, 0 a 23. Define a faixa (8 = 08h-09h). */
    val hora: Int,

    val latitude: Double,
    val longitude: Double,
    /** Location.accuracy em metros. Essencial para filtrar ruido no dashboard. */
    val precisaoM: Float,

    val andar: Andar,

    val wifiConectado: Boolean,
    val ssid: String?,
    val bssid: String?,
    val rssi: Int?,
    val frequenciaMhz: Int?,
    val canal: Int?,
    val linkSpeedMbps: Int?,

    /** Melhor AP do mesmo SSID visivel no cache de scan. */
    val melhorBssidVisivel: String?,
    val melhorRssiVisivel: Int?,
    /** melhorRssiVisivel - rssi. Acima de ~10 dB indica sticky client. */
    val deltaSticky: Int?,
    val qtdApsVisiveis: Int,

    val latenciaMs: Long?,
    val resultadoTeste: ResultadoTeste,

    // --- Camada "alcancavel": o que era possivel aqui, nao so o que foi sentido ---

    /** Quantas redes SEM SENHA foram ouvidas neste ponto. */
    val redesAbertas: Int,
    /** `ssid~bssid~rssi` separados por `;`, da mais forte para a mais fraca. */
    val redesAbertasDetalhe: String,

    /** A melhor rede aberta com internet confirmada. Null se nenhuma. */
    val melhorAbertaSsid: String?,
    val melhorAbertaBssid: String?,
    val melhorAbertaRssi: Int?,
    val melhorAbertaVeredito: Veredito,
    /** BSSID = medido naquele AP; SSID = presumido pela rede. */
    val veredictoOrigem: OrigemVeredito,

    /** Matriz 3x3 completa, sobre a rede conectada. */
    val classificacao: Classificacao,
    /**
     * Matriz reduzida, sobre a melhor rede aberta com internet audivel.
     *
     * Anulavel para as linhas migradas de versoes anteriores a esta camada: elas
     * nao foram medidas aqui, e qualquer valor concreto seria uma afirmacao falsa.
     */
    val classificacaoAlcancavel: Classificacao?,

    val exportado: Boolean = false
)
