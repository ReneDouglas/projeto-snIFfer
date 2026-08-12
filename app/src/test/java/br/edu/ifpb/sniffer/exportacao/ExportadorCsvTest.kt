package br.edu.ifpb.sniffer.exportacao

import br.edu.ifpb.sniffer.dados.local.PontoColeta
import br.edu.ifpb.sniffer.dados.local.RedeFaixa
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.Classificacao
import br.edu.ifpb.sniffer.dados.modelo.EstadoValidacao
import br.edu.ifpb.sniffer.dados.modelo.OrigemVeredito
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste
import br.edu.ifpb.sniffer.dados.modelo.Veredito
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Trava o alinhamento entre o cabecalho e a linha de dados.
 *
 * E a falha de maior alcance do projeto: um campo inserido no meio da lista sem o
 * cabecalho correspondente desloca TODAS as colunas seguintes. Nada estoura, o
 * arquivo abre, e o dashboard le latencia na coluna de canal. A turma inteira
 * coleta um dia de dados corrompidos e ninguem percebe ate a analise.
 */
class ExportadorCsvTest {



    private fun ponto(
        ssid: String? = "IFPB-Alunos",
        detalhe: String = "IFPB-Alunos~aa:bb:cc:dd:ee:01~-52"
    ) = PontoColeta(
        id = 1,
        idAluno = "Ana",
        idDispositivo = "disp-1",
        sessaoId = 1785900000001,
        timestampMillis = 1785900555000,
        dataLocal = "2026-08-05",
        hora = 8,
        latitude = -6.89006,
        longitude = -38.54452,
        precisaoM = 5f,
        andar = Andar.TERREO,
        wifiConectado = true,
        ssid = ssid,
        bssid = "aa:bb:cc:dd:ee:11",
        rssi = -52,
        frequenciaMhz = 2437,
        canal = 6,
        linkSpeedMbps = 72,
        melhorBssidVisivel = "aa:bb:cc:dd:ee:22",
        melhorRssiVisivel = -61,
        deltaSticky = -9,
        qtdApsVisiveis = 5,
        latenciaMs = 48,
        resultadoTeste = ResultadoTeste.OK,
        redesAbertas = 2,
        redesAbertasDetalhe = detalhe,
        melhorAbertaSsid = "Visitantes",
        melhorAbertaBssid = "aa:bb:cc:dd:ee:33",
        melhorAbertaRssi = -66,
        melhorAbertaVeredito = Veredito.OK,
        veredictoOrigem = OrigemVeredito.BSSID,
        classificacao = Classificacao.VERDE,
        classificacaoAlcancavel = Classificacao.AMARELO
    )

    @Test fun `a linha tem exatamente uma celula por coluna do cabecalho`() {
        val colunas = ExportadorCsv.CABECALHO.split(",")
        val celulas = ExportadorCsv.linhaDe(ponto()).split(",")
        assertEquals(
            "cabecalho e linha divergiram: um campo foi adicionado sem a coluna correspondente",
            colunas.size,
            celulas.size
        )
    }

    @Test fun `o cabecalho tem 55 colunas`() {
        assertEquals(55, ExportadorCsv.CABECALHO.split(",").size)
    }

    @Test fun `nao ha coluna repetida no cabecalho`() {
        val colunas = ExportadorCsv.CABECALHO.split(",")
        assertEquals(colunas.size, colunas.toSet().size)
    }

    /** Estas sao as colunas que o dashboard procura por nome; sumir com uma quebra a leitura. */
    @Test fun `o cabecalho traz as colunas que o dashboard consome`() {
        val colunas = ExportadorCsv.CABECALHO.split(",").toSet()
        val consumidas = listOf(
            "id_aluno", "id_dispositivo", "sessao_id", "timestamp", "latitude", "longitude",
            "precisao_m", "andar", "wifi_conectado", "ssid", "bssid", "rssi", "canal",
            "melhor_rssi_visivel", "delta_sticky", "qtd_aps_visiveis", "latencia_ms",
            "resultado_teste", "redes_abertas", "melhor_aberta_ssid", "melhor_aberta_rssi",
            "melhor_aberta_veredito", "veredito_origem", "classificacao",
            "classificacao_alcancavel"
        )
        consumidas.forEach { assertTrue("faltou a coluna $it", it in colunas) }
    }

    /**
     * Cada campo da fixture tem valor DISTINTO de proposito. Com valores repetidos
     * entre colunas irmas (ssid/melhor_aberta_ssid, bssid/melhor_aberta_bssid,
     * rssi/melhor_aberta_rssi, as duas classificacoes), trocar duas delas de lugar
     * no `linhaDe` passaria por todos os testes.
     */
    @Test fun `cada valor cai na coluna que o nome promete`() {
        val porNome = ExportadorCsv.CABECALHO.split(",")
            .zip(ExportadorCsv.linhaDe(ponto()).split(","))
            .toMap()

        val esperado = mapOf(
            "id_aluno" to "Ana",
            "id_dispositivo" to "disp-1",
            "sessao_id" to "1785900000001",
            "latitude" to "-6.8900600",
            "longitude" to "-38.5445200",
            "precisao_m" to "5.0",
            "andar" to "TERREO",
            "wifi_conectado" to "true",
            "ssid" to "IFPB-Alunos",
            "bssid" to "aa:bb:cc:dd:ee:11",
            "rssi" to "-52",
            "frequencia_mhz" to "2437",
            "canal" to "6",
            "link_speed_mbps" to "72",
            "melhor_bssid_visivel" to "aa:bb:cc:dd:ee:22",
            "melhor_rssi_visivel" to "-61",
            "delta_sticky" to "-9",
            "qtd_aps_visiveis" to "5",
            "latencia_ms" to "48",
            "resultado_teste" to "OK",
            "redes_abertas" to "2",
            "redes_abertas_detalhe" to "IFPB-Alunos~aa:bb:cc:dd:ee:01~-52",
            "melhor_aberta_ssid" to "Visitantes",
            "melhor_aberta_bssid" to "aa:bb:cc:dd:ee:33",
            "melhor_aberta_rssi" to "-66",
            "melhor_aberta_veredito" to "OK",
            "veredito_origem" to "BSSID",
            "classificacao" to "VERDE",
            "classificacao_alcancavel" to "AMARELO"
        )

        esperado.forEach { (coluna, valor) ->
            assertEquals("coluna $coluna", valor, porNome[coluna])
        }
        assertEquals(ExportadorCsv.CABECALHO.split(",").size, porNome.size)
    }

    @Test fun `classificacao alcancavel nula vira celula vazia`() {
        val migrado = ponto().copy(classificacaoAlcancavel = null)
        val porNome = ExportadorCsv.CABECALHO.split(",")
            .zip(ExportadorCsv.linhaDe(migrado).split(","))
            .toMap()
        assertEquals("", porNome["classificacao_alcancavel"])
    }

    /** SSID com virgula nao pode estourar a contagem de colunas do arquivo. */
    @Test fun `SSID com virgula e escapado e nao desloca as colunas`() {
        val linha = ExportadorCsv.linhaDe(ponto(ssid = "Rede, do Bloco 5"))
        assertTrue(linha.contains("\"Rede, do Bloco 5\""))
        assertEquals(
            ExportadorCsv.CABECALHO.split(",").size,
            dividirCsv(linha).size
        )
    }

    @Test fun `campo nulo vira celula vazia e nao zero`() {
        val semDados = ponto().copy(rssi = null, latenciaMs = null, melhorAbertaRssi = null)
        val porNome = ExportadorCsv.CABECALHO.split(",")
            .zip(ExportadorCsv.linhaDe(semDados).split(","))
            .toMap()

        assertEquals("", porNome["rssi"])
        assertEquals("", porNome["latencia_ms"])
        assertEquals("", porNome["melhor_aberta_rssi"])
    }

    @Test fun `linha de rede fica alinhada e nao se apresenta como ponto`() {
        val rede = RedeFaixa(
            idDispositivo = "disp-1",
            dataLocal = "2026-08-10",
            hora = 11,
            andar = Andar.ANDAR_1,
            bssid = "AA:BB:CC:DD:EE:FF",
            ssid = "IFPB-INFO5",
            ultimaSessaoId = 123,
            primeiraObservacaoMillis = 1786359600000,
            ultimaObservacaoMillis = 1786359660000,
            melhorRssi = -49,
            ultimoRssi = -55,
            qtdObservacoes = 4,
            primeiraLatitude = -6.89,
            primeiraLongitude = -38.54,
            ultimaLatitude = -6.891,
            ultimaLongitude = -38.541,
            ultimaPrecisaoM = 8f,
            qtdOk = 1,
            qtdLatencias = 1,
            somaLatenciasMs = 40,
            ultimaLatenciaMs = 40,
            ultimoResultado = ResultadoTeste.OK,
            ultimoTesteMillis = 1786359660000,
            estadoValidacao = EstadoValidacao.TESTADA,
            ultimaTentativaMillis = 1786359640000
        )
        val porNome = ExportadorCsv.CABECALHO.split(",")
            .zip(ExportadorCsv.linhaDe(rede, "Ana").split(","))
            .toMap()

        assertEquals(55, porNome.size)
        assertEquals("REDE", porNome["tipo_registro"])
        assertEquals("", porNome["classificacao"])
        assertEquals("IFPB-INFO5", porNome["ssid"])
        assertEquals("1", porNome["qtd_ok"])
        assertEquals("TESTADA", porNome["estado_validacao"])
    }

    /** Divisor ciente de aspas, para conferir a contagem quando ha escape. */
    private fun dividirCsv(linha: String): List<String> {
        val campos = mutableListOf<String>()
        val atual = StringBuilder()
        var dentroDeAspas = false
        for (c in linha) {
            when {
                c == '"' -> dentroDeAspas = !dentroDeAspas
                c == ',' && !dentroDeAspas -> {
                    campos += atual.toString()
                    atual.clear()
                }
                else -> atual.append(c)
            }
        }
        campos += atual.toString()
        return campos
    }
}
