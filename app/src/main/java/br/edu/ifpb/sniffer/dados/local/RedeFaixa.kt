package br.edu.ifpb.sniffer.dados.local

import androidx.room.Entity
import androidx.room.Index
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.EstadoValidacao
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste

/**
 * Conhecimento persistente sobre um AP aberto numa faixa horaria e pavimento.
 *
 * A observacao fica separada de [PontoColeta]: parar para validar uma rede nao
 * cria votos repetidos na mesma celula do mapa. A validade operacional e por
 * (data, hora, BSSID), enquanto o andar permanece na chave para o dashboard
 * conseguir explicar onde o AP foi ouvido.
 */
@Entity(
    tableName = "redes_faixa",
    primaryKeys = ["idDispositivo", "dataLocal", "hora", "andar", "bssid"],
    indices = [
        Index(value = ["idDispositivo", "dataLocal", "hora", "bssid"]),
        Index(value = ["dataLocal", "hora", "andar"])
    ]
)
data class RedeFaixa(
    val idDispositivo: String,
    val dataLocal: String,
    val hora: Int,
    val andar: Andar,
    val bssid: String,
    val ssid: String,
    val ultimaSessaoId: Long,

    val primeiraObservacaoMillis: Long,
    val ultimaObservacaoMillis: Long,
    val melhorRssi: Int,
    val ultimoRssi: Int,
    val qtdObservacoes: Int,

    val primeiraLatitude: Double?,
    val primeiraLongitude: Double?,
    val ultimaLatitude: Double?,
    val ultimaLongitude: Double?,
    val ultimaPrecisaoM: Float?,

    val qtdOk: Int = 0,
    val qtdTimeout: Int = 0,
    val qtdPortalCativo: Int = 0,
    val qtdErroRede: Int = 0,
    val qtdSemWifi: Int = 0,
    val qtdLatencias: Int = 0,
    val somaLatenciasMs: Long = 0,
    val ultimaLatenciaMs: Long? = null,
    val ultimoResultado: ResultadoTeste? = null,
    val ultimoTesteMillis: Long? = null,

    val estadoValidacao: EstadoValidacao = EstadoValidacao.NAO_TESTADA,
    val ultimaTentativaMillis: Long? = null
)
