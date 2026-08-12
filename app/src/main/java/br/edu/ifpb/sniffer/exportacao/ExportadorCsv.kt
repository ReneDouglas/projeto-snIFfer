package br.edu.ifpb.sniffer.exportacao

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import br.edu.ifpb.sniffer.dados.local.PontoColeta
import br.edu.ifpb.sniffer.dados.local.PontoColetaDao
import br.edu.ifpb.sniffer.dados.local.RedeFaixa
import br.edu.ifpb.sniffer.dados.local.RedeFaixaDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Gera o CSV do contrato de dados (secao 8 do CONTEXTO.md) na pasta Downloads.
 *
 * Escolhas de formato, todas ditadas pelo consumidor (o dashboard React):
 * separador virgula, decimal ponto, UTF-8. Nao usamos o padrao brasileiro
 * (';' e ',') de proposito -- ele exigiria configuracao extra no parser da Web
 * e e fonte classica de bug quando o arquivo passa por um Excel no caminho.
 */
class ExportadorCsv(
    private val dao: PontoColetaDao,
    private val redeDao: RedeFaixaDao
) {

    data class Resultado(
        val uri: Uri,
        val nomeArquivo: String,
        val pontos: Int,
        val redes: Int
    )

    suspend fun exportar(contexto: Context, idAluno: String): Resultado =
        withContext(Dispatchers.IO) {
            val pontos = dao.todos()
            require(pontos.isNotEmpty()) { "Nao ha pontos coletados para exportar." }
            val redes = redeDao.todas()

            val agora = Instant.now().atZone(ZoneId.systemDefault())
            val nome = "sniffer_${higienizar(idAluno)}_${agora.format(FMT_ARQUIVO)}.csv"
            // O nome so e pedido na hora de exportar, entao ele sobrescreve o que
            // estiver gravado nas linhas (que durante a coleta fica vazio).
            val pontosIdentificados = pontos.map { it.copy(idAluno = idAluno) }

            val valores = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, nome)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }

            val resolver = contexto.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores)
                ?: error("Nao foi possivel criar o arquivo em Downloads.")

            resolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { escritor ->
                escritor.appendLine(CABECALHO)
                pontosIdentificados.forEach { escritor.appendLine(linhaDe(it)) }
                redes.forEach { escritor.appendLine(linhaDe(it, idAluno)) }
            } ?: error("Nao foi possivel abrir o arquivo para escrita.")

            dao.marcarTodosExportados()
            Resultado(uri, nome, pontos.size, redes.size)
        }

    private fun higienizar(valor: String): String =
        valor.ifBlank { "aluno" }
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .take(64)
            .ifBlank { "aluno" }

    companion object {
        private val FMT_TS: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
        private val FMT_ARQUIVO: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)

    /**
     * Serializa um ponto. Fica no companion, sem depender do DAO, para o teste
     * poder travar o alinhamento com [CABECALHO] sem montar um banco.
     */
    internal fun linhaDe(p: PontoColeta): String = listOf(
        "PONTO",
        campo(p.idAluno),
        campo(p.idDispositivo),
        p.sessaoId.toString(),
        Instant.ofEpochMilli(p.timestampMillis).atZone(ZoneId.systemDefault()).format(FMT_TS),
        decimal(p.latitude, 7),
        decimal(p.longitude, 7),
        decimal(p.precisaoM.toDouble(), 1),
        p.andar.name,
        p.wifiConectado.toString(),
        campo(p.ssid),
        campo(p.bssid),
        p.rssi.vazioSeNulo(),
        p.frequenciaMhz.vazioSeNulo(),
        p.canal.vazioSeNulo(),
        p.linkSpeedMbps.vazioSeNulo(),
        campo(p.melhorBssidVisivel),
        p.melhorRssiVisivel.vazioSeNulo(),
        p.deltaSticky.vazioSeNulo(),
        p.qtdApsVisiveis.toString(),
        p.latenciaMs.vazioSeNulo(),
        p.resultadoTeste.name,
        p.redesAbertas.toString(),
        campo(p.redesAbertasDetalhe),
        campo(p.melhorAbertaSsid),
        campo(p.melhorAbertaBssid),
        p.melhorAbertaRssi.vazioSeNulo(),
        p.melhorAbertaVeredito.name,
        p.veredictoOrigem.name,
        p.classificacao.name,
        p.classificacaoAlcancavel?.name ?: "",
        // Colunas exclusivas das linhas REDE.
        "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "",
        "", "", "", "", "", "", ""
    ).joinToString(",")

        internal fun linhaDe(rede: RedeFaixa, idAluno: String): String = listOf(
            "REDE",
            campo(idAluno),
            campo(rede.idDispositivo),
            rede.ultimaSessaoId.toString(),
            instante(rede.ultimaObservacaoMillis),
            rede.ultimaLatitude?.let { decimal(it, 7) } ?: "",
            rede.ultimaLongitude?.let { decimal(it, 7) } ?: "",
            rede.ultimaPrecisaoM?.let { decimal(it.toDouble(), 1) } ?: "",
            rede.andar.name,
            "false",
            campo(rede.ssid),
            campo(rede.bssid),
            rede.ultimoRssi.toString(),
            "", "", "", "", "", "", "",
            rede.ultimaLatenciaMs.vazioSeNulo(),
            rede.ultimoResultado?.name ?: "",
            "", "", "", "", "", "", "", "", "",
            rede.dataLocal,
            rede.hora.toString(),
            instante(rede.primeiraObservacaoMillis),
            instante(rede.ultimaObservacaoMillis),
            rede.melhorRssi.toString(),
            rede.ultimoRssi.toString(),
            rede.qtdObservacoes.toString(),
            rede.primeiraLatitude?.let { decimal(it, 7) } ?: "",
            rede.primeiraLongitude?.let { decimal(it, 7) } ?: "",
            rede.ultimaLatitude?.let { decimal(it, 7) } ?: "",
            rede.ultimaLongitude?.let { decimal(it, 7) } ?: "",
            rede.ultimaPrecisaoM?.let { decimal(it.toDouble(), 1) } ?: "",
            rede.qtdOk.toString(),
            rede.qtdTimeout.toString(),
            rede.qtdPortalCativo.toString(),
            rede.qtdErroRede.toString(),
            rede.qtdSemWifi.toString(),
            rede.qtdLatencias.toString(),
            rede.somaLatenciasMs.toString(),
            rede.ultimaLatenciaMs.vazioSeNulo(),
            rede.ultimoResultado?.name ?: "",
            rede.ultimoTesteMillis?.let(::instante) ?: "",
            rede.estadoValidacao.name,
            rede.ultimaTentativaMillis?.let(::instante) ?: ""
        ).joinToString(",")

        /** Ausencia de dado vira celula vazia -- nunca 0 nem "N/A". */
        private fun Any?.vazioSeNulo(): String = this?.toString() ?: ""

        private fun decimal(valor: Double, casas: Int) =
            String.format(Locale.US, "%.${casas}f", valor)

        private fun instante(valor: Long): String =
            Instant.ofEpochMilli(valor).atZone(ZoneId.systemDefault()).format(FMT_TS)

        /** SSID pode conter virgula ou aspas; escapamos no padrao RFC 4180. */
        private fun campo(valor: String?): String {
            if (valor.isNullOrEmpty()) return ""
            // Evita formula injection caso o CSV seja aberto numa planilha. SSID
            // e nome do aluno sao entradas externas e podem comecar com =, +,
            // - ou @.
            val seguro = if (valor.first() in listOf('=', '+', '-', '@')) "'$valor" else valor
            return if (seguro.any { it == ',' || it == '"' || it == '\n' }) {
                "\"" + seguro.replace("\"", "\"\"") + "\""
            } else {
                seguro
            }
        }

        const val CABECALHO =
            "tipo_registro,id_aluno,id_dispositivo,sessao_id,timestamp,latitude,longitude,precisao_m," +
                "andar,wifi_conectado,ssid,bssid,rssi,frequencia_mhz,canal," +
                "link_speed_mbps,melhor_bssid_visivel,melhor_rssi_visivel,delta_sticky," +
                "qtd_aps_visiveis,latencia_ms,resultado_teste," +
                "redes_abertas,redes_abertas_detalhe,melhor_aberta_ssid," +
                "melhor_aberta_bssid,melhor_aberta_rssi,melhor_aberta_veredito," +
                "veredito_origem,classificacao,classificacao_alcancavel," +
                "data_local,hora_local,primeira_observacao,ultima_observacao," +
                "melhor_rssi_rede,ultimo_rssi_rede,qtd_observacoes_rede," +
                "primeira_latitude,primeira_longitude,ultima_latitude,ultima_longitude," +
                "ultima_precisao_m,qtd_ok,qtd_timeout,qtd_portal_cativo,qtd_erro_rede," +
                "qtd_sem_wifi,qtd_latencias,soma_latencias_ms,ultima_latencia_rede_ms," +
                "ultimo_resultado_rede,ultimo_teste,estado_validacao,ultima_tentativa"
    }
}
