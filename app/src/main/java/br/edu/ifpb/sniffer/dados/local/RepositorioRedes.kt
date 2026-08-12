package br.edu.ifpb.sniffer.dados.local

import android.location.Location
import br.edu.ifpb.sniffer.coleta.RedeAberta
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.EstadoValidacao
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste
import java.util.Locale

/**
 * Mantem o historico horario dos APs separado dos pontos que votam no mapa.
 * Assim, ficar parado durante uma validacao nao multiplica artificialmente uma
 * mesma coordenada na regra de maioria do dashboard.
 */
class RepositorioRedes(private val dao: RedeFaixaDao) {

    suspend fun observar(
        idDispositivo: String,
        dataLocal: String,
        hora: Int,
        andar: Andar,
        sessaoId: Long,
        agora: Long,
        local: Location?,
        redes: List<RedeAberta>
    ) {
        val unicas = redes.distinctBy { chaveBssid(it.bssid) }
        dao.registrarObservacoes(
            unicas.map { rede ->
                RedeFaixa(
                    idDispositivo = idDispositivo,
                    dataLocal = dataLocal,
                    hora = hora,
                    andar = andar,
                    bssid = chaveBssid(rede.bssid),
                    ssid = rede.ssid,
                    ultimaSessaoId = sessaoId,
                    primeiraObservacaoMillis = agora,
                    ultimaObservacaoMillis = agora,
                    melhorRssi = rede.rssi,
                    ultimoRssi = rede.rssi,
                    qtdObservacoes = 1,
                    primeiraLatitude = local?.latitude,
                    primeiraLongitude = local?.longitude,
                    ultimaLatitude = local?.latitude,
                    ultimaLongitude = local?.longitude,
                    ultimaPrecisaoM = local?.accuracy
                )
            }
        )
    }

    suspend fun registrarTeste(
        idDispositivo: String,
        dataLocal: String,
        hora: Int,
        andar: Andar,
        bssid: String,
        resultado: ResultadoTeste,
        latenciaMs: Long?,
        agora: Long
    ): Boolean {
        if (resultado == ResultadoTeste.SEM_WIFI) return false
        return dao.registrarTeste(
            idDispositivo = idDispositivo,
            dataLocal = dataLocal,
            hora = hora,
            andar = andar,
            bssid = chaveBssid(bssid),
            resultado = resultado,
            latenciaMs = latenciaMs,
            agora = agora
        ) > 0
    }

    suspend fun marcarTentativa(
        idDispositivo: String,
        dataLocal: String,
        hora: Int,
        andar: Andar,
        bssid: String,
        estado: EstadoValidacao,
        agora: Long
    ) {
        dao.marcarTentativa(
            idDispositivo = idDispositivo,
            dataLocal = dataLocal,
            hora = hora,
            andar = andar,
            bssid = chaveBssid(bssid),
            estado = estado,
            agora = agora
        )
    }

    suspend fun daFaixa(idDispositivo: String, dataLocal: String, hora: Int): List<RedeFaixa> =
        dao.redesDaFaixa(idDispositivo, dataLocal, hora)

    suspend fun todas(): List<RedeFaixa> = dao.todas()

    suspend fun limpar() = dao.limpar()

    companion object {
        fun chaveBssid(valor: String): String = valor.trim().uppercase(Locale.US)
    }
}
