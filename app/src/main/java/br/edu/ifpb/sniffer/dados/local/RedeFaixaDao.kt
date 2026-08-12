package br.edu.ifpb.sniffer.dados.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.EstadoValidacao
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste

@Dao
interface RedeFaixaDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun inserirSeAusente(rede: RedeFaixa): Long

    @Query(
        "UPDATE redes_faixa SET ssid = :ssid, ultimaSessaoId = :sessaoId, " +
            "ultimaObservacaoMillis = :agora, melhorRssi = MAX(melhorRssi, :rssi), " +
            "ultimoRssi = :rssi, qtdObservacoes = qtdObservacoes + 1, " +
            "ultimaLatitude = :latitude, ultimaLongitude = :longitude, " +
            "ultimaPrecisaoM = :precisaoM " +
            "WHERE idDispositivo = :idDispositivo AND dataLocal = :dataLocal " +
            "AND hora = :hora AND andar = :andar AND bssid = :bssid"
    )
    suspend fun atualizarObservacao(
        idDispositivo: String,
        dataLocal: String,
        hora: Int,
        andar: Andar,
        bssid: String,
        ssid: String,
        sessaoId: Long,
        agora: Long,
        rssi: Int,
        latitude: Double?,
        longitude: Double?,
        precisaoM: Float?
    )

    @Transaction
    suspend fun registrarObservacoes(redes: List<RedeFaixa>) {
        redes.forEach { rede ->
            if (inserirSeAusente(rede) == -1L) {
                atualizarObservacao(
                    idDispositivo = rede.idDispositivo,
                    dataLocal = rede.dataLocal,
                    hora = rede.hora,
                    andar = rede.andar,
                    bssid = rede.bssid,
                    ssid = rede.ssid,
                    sessaoId = rede.ultimaSessaoId,
                    agora = rede.ultimaObservacaoMillis,
                    rssi = rede.ultimoRssi,
                    latitude = rede.ultimaLatitude,
                    longitude = rede.ultimaLongitude,
                    precisaoM = rede.ultimaPrecisaoM
                )
            }
        }
    }

    @Query(
        "UPDATE redes_faixa SET " +
            "qtdOk = qtdOk + CASE WHEN :resultado = 'OK' THEN 1 ELSE 0 END, " +
            "qtdTimeout = qtdTimeout + CASE WHEN :resultado = 'TIMEOUT' THEN 1 ELSE 0 END, " +
            "qtdPortalCativo = qtdPortalCativo + CASE WHEN :resultado = 'PORTAL_CATIVO' THEN 1 ELSE 0 END, " +
            "qtdErroRede = qtdErroRede + CASE WHEN :resultado = 'ERRO_REDE' THEN 1 ELSE 0 END, " +
            "qtdSemWifi = qtdSemWifi + CASE WHEN :resultado = 'SEM_WIFI' THEN 1 ELSE 0 END, " +
            "qtdLatencias = qtdLatencias + CASE WHEN :latenciaMs IS NULL THEN 0 ELSE 1 END, " +
            "somaLatenciasMs = somaLatenciasMs + COALESCE(:latenciaMs, 0), " +
            "ultimaLatenciaMs = :latenciaMs, ultimoResultado = :resultado, " +
            "ultimoTesteMillis = :agora, " +
            "estadoValidacao = CASE WHEN :resultado = 'OK' THEN 'TESTADA' " +
            "WHEN :resultado = 'SEM_WIFI' THEN estadoValidacao ELSE 'SEM_INTERNET' END " +
            "WHERE idDispositivo = :idDispositivo AND dataLocal = :dataLocal " +
            "AND hora = :hora AND andar = :andar AND bssid = :bssid"
    )
    suspend fun registrarTeste(
        idDispositivo: String,
        dataLocal: String,
        hora: Int,
        andar: Andar,
        bssid: String,
        resultado: ResultadoTeste,
        latenciaMs: Long?,
        agora: Long
    ): Int

    @Query(
        "UPDATE redes_faixa SET estadoValidacao = :estado, ultimaTentativaMillis = :agora " +
            "WHERE idDispositivo = :idDispositivo AND dataLocal = :dataLocal " +
            "AND hora = :hora AND andar = :andar AND bssid = :bssid"
    )
    suspend fun marcarTentativa(
        idDispositivo: String,
        dataLocal: String,
        hora: Int,
        andar: Andar,
        bssid: String,
        estado: EstadoValidacao,
        agora: Long
    ): Int

    @Query(
        "SELECT * FROM redes_faixa WHERE idDispositivo = :idDispositivo " +
            "AND dataLocal = :dataLocal AND hora = :hora ORDER BY melhorRssi DESC"
    )
    suspend fun redesDaFaixa(idDispositivo: String, dataLocal: String, hora: Int): List<RedeFaixa>

    @Query("SELECT * FROM redes_faixa ORDER BY primeiraObservacaoMillis ASC, bssid ASC")
    suspend fun todas(): List<RedeFaixa>

    @Query("DELETE FROM redes_faixa")
    suspend fun limpar()
}
