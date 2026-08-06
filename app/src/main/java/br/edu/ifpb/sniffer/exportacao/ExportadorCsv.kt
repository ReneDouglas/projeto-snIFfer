package br.edu.ifpb.sniffer.exportacao

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import br.edu.ifpb.sniffer.dados.local.PontoColeta
import br.edu.ifpb.sniffer.dados.local.PontoColetaDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Gera o CSV do contrato de dados (secao 6 do CONTEXTO.md) na pasta Downloads.
 *
 * Escolhas de formato, todas ditadas pelo consumidor (o dashboard React):
 * separador virgula, decimal ponto, UTF-8. Nao usamos o padrao brasileiro
 * (';' e ',') de proposito -- ele exigiria configuracao extra no parser da Web
 * e e fonte classica de bug quando o arquivo passa por um Excel no caminho.
 */
class ExportadorCsv(private val dao: PontoColetaDao) {

    data class Resultado(val uri: Uri, val nomeArquivo: String, val linhas: Int)

    suspend fun exportar(contexto: Context, idAluno: String): Resultado =
        withContext(Dispatchers.IO) {
            val pontos = dao.todos()
            require(pontos.isNotEmpty()) { "Nao ha pontos coletados para exportar." }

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
            } ?: error("Nao foi possivel abrir o arquivo para escrita.")

            dao.marcarTodosExportados()
            Resultado(uri, nome, pontos.size)
        }

    private fun higienizar(valor: String) =
        valor.ifBlank { "aluno" }.replace(Regex("[^A-Za-z0-9_-]"), "_")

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
        p.classificacaoAlcancavel?.name ?: ""
    ).joinToString(",")

        /** Ausencia de dado vira celula vazia -- nunca 0 nem "N/A". */
        private fun Any?.vazioSeNulo(): String = this?.toString() ?: ""

        private fun decimal(valor: Double, casas: Int) =
            String.format(Locale.US, "%.${casas}f", valor)

        /** SSID pode conter virgula ou aspas; escapamos no padrao RFC 4180. */
        private fun campo(valor: String?): String {
            if (valor.isNullOrEmpty()) return ""
            return if (valor.any { it == ',' || it == '"' || it == '\n' }) {
                "\"" + valor.replace("\"", "\"\"") + "\""
            } else {
                valor
            }
        }

        const val CABECALHO =
            "id_aluno,id_dispositivo,sessao_id,timestamp,latitude,longitude,precisao_m," +
                "andar,wifi_conectado,ssid,bssid,rssi,frequencia_mhz,canal," +
                "link_speed_mbps,melhor_bssid_visivel,melhor_rssi_visivel,delta_sticky," +
                "qtd_aps_visiveis,latencia_ms,resultado_teste," +
                "redes_abertas,redes_abertas_detalhe,melhor_aberta_ssid," +
                "melhor_aberta_bssid,melhor_aberta_rssi,melhor_aberta_veredito," +
                "veredito_origem,classificacao,classificacao_alcancavel"
    }
}
