package br.edu.ifpb.sniffer.coleta

import br.edu.ifpb.sniffer.dados.local.RedeFaixa
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.EstadoValidacao
import br.edu.ifpb.sniffer.dados.modelo.OrigemVeredito
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste
import br.edu.ifpb.sniffer.dados.modelo.Veredito
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * O cache e o que torna a medicao multi-AP barata: testa-se uma vez por AP e
 * reusa-se o veredito onde quer que ele seja audivel.
 */
class VeredictoRedesTest {

    private val cache = VeredictoRedes()

    private fun rede(ssid: String, bssid: String, rssi: Int) = RedeAberta(ssid, bssid, rssi)

    private fun persistida(
        bssid: String,
        ssid: String = "IFPB",
        resultado: ResultadoTeste? = null,
        ultimoTeste: Long? = null,
        qtdOk: Int = 0,
        qtdTimeout: Int = 0
    ) = RedeFaixa(
        idDispositivo = "disp-1",
        dataLocal = "2026-08-10",
        hora = 11,
        andar = Andar.TERREO,
        bssid = bssid,
        ssid = ssid,
        ultimaSessaoId = 1,
        primeiraObservacaoMillis = 1,
        ultimaObservacaoMillis = 2,
        melhorRssi = -50,
        ultimoRssi = -55,
        qtdObservacoes = 2,
        primeiraLatitude = null,
        primeiraLongitude = null,
        ultimaLatitude = null,
        ultimaLongitude = null,
        ultimaPrecisaoM = null,
        qtdOk = qtdOk,
        qtdTimeout = qtdTimeout,
        ultimoResultado = resultado,
        ultimoTesteMillis = ultimoTeste,
        estadoValidacao = EstadoValidacao.TESTADA
    )

    @Test fun `rede nunca testada volta NAO_TESTADA`() {
        val achado = cache.consultar("aa:01", "IFPB")
        assertEquals(Veredito.NAO_TESTADA, achado.veredito)
        assertEquals(OrigemVeredito.NENHUM, achado.origem)
    }

    @Test fun `teste OK marca o AP com internet`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.OK)
        val achado = cache.consultar("aa:01", "IFPB")
        assertEquals(Veredito.OK, achado.veredito)
        assertEquals(OrigemVeredito.BSSID, achado.origem)
    }

    @Test fun `timeout marca sem internet`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.TIMEOUT)
        assertEquals(Veredito.SEM_INTERNET, cache.consultar("aa:01", "IFPB").veredito)
    }

    @Test fun `portal cativo marca sem internet`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.PORTAL_CATIVO)
        assertEquals(Veredito.SEM_INTERNET, cache.consultar("aa:01", "IFPB").veredito)
    }

    @Test fun `SEM_WIFI nao registra nada`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.SEM_WIFI)
        assertEquals(Veredito.NAO_TESTADA, cache.consultar("aa:01", "IFPB").veredito)
    }

    /** O ponto da D15: AP nunca visitado herda o veredito da rede, marcado como presuncao. */
    @Test fun `AP inedito herda o veredito do SSID como presuncao`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.OK)
        val achado = cache.consultar("aa:99", "IFPB")
        assertEquals(Veredito.OK, achado.veredito)
        assertEquals(OrigemVeredito.SSID, achado.origem)
    }

    @Test fun `medicao no BSSID tem precedencia sobre a presuncao do SSID`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.OK)
        cache.registrar("aa:02", "IFPB", ResultadoTeste.TIMEOUT)
        val achado = cache.consultar("aa:02", "IFPB")
        assertEquals(Veredito.SEM_INTERNET, achado.veredito)
        assertEquals(OrigemVeredito.BSSID, achado.origem)
    }

    /** Um AP com uplink caido nao condena os irmaos do mesmo SSID. */
    @Test fun `um AP ruim nao derruba o veredito do SSID inteiro`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.OK)
        cache.registrar("aa:02", "IFPB", ResultadoTeste.TIMEOUT)
        assertEquals(Veredito.OK, cache.consultar("aa:99", "IFPB").veredito)
    }

    @Test fun `limpar apaga a memoria entre sessoes`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.OK)
        cache.limpar()
        assertEquals(Veredito.NAO_TESTADA, cache.consultar("aa:01", "IFPB").veredito)
    }

    @Test fun `restaurar usa o teste mais recente do BSSID entre pavimentos`() {
        cache.restaurar(
            listOf(
                persistida("aa:01", resultado = ResultadoTeste.OK, ultimoTeste = 10, qtdOk = 1),
                persistida(
                    "aa:01",
                    resultado = ResultadoTeste.TIMEOUT,
                    ultimoTeste = 20,
                    qtdTimeout = 1
                ).copy(andar = Andar.ANDAR_1)
            )
        )
        assertEquals(Veredito.SEM_INTERNET, cache.consultar("AA:01", "IFPB").veredito)
        assertEquals(OrigemVeredito.BSSID, cache.consultar("AA:01", "IFPB").origem)
    }

    @Test fun `restaurar preserva sucesso anterior como presuncao do SSID`() {
        cache.restaurar(
            listOf(
                persistida(
                    "aa:01",
                    resultado = ResultadoTeste.TIMEOUT,
                    ultimoTeste = 20,
                    qtdOk = 1,
                    qtdTimeout = 1
                )
            )
        )
        assertEquals(Veredito.OK, cache.consultar("aa:99", "IFPB").veredito)
        assertEquals(OrigemVeredito.SSID, cache.consultar("aa:99", "IFPB").origem)
    }

    // --- escolha da melhor rede alcancavel ---

    @Test fun `melhor com internet vence pela forca do sinal`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.OK)
        cache.registrar("bb:01", "Visitantes", ResultadoTeste.OK)
        val melhor = cache.melhorComInternet(
            listOf(rede("IFPB", "aa:01", -70), rede("Visitantes", "bb:01", -48))
        )
        assertEquals("bb:01", melhor?.bssid)
    }

    @Test fun `rede mais forte sem internet perde para a mais fraca com internet`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.OK)
        cache.registrar("bb:01", "Visitantes", ResultadoTeste.TIMEOUT)
        val melhor = cache.melhorComInternet(
            listOf(rede("IFPB", "aa:01", -78), rede("Visitantes", "bb:01", -40))
        )
        assertEquals("aa:01", melhor?.bssid)
    }

    @Test fun `sem nenhuma confirmada devolve null`() {
        val melhor = cache.melhorComInternet(listOf(rede("IFPB", "aa:01", -50)))
        assertNull(melhor)
    }

    @Test fun `consultar sem chave nenhuma nao quebra`() {
        val achado = cache.consultar(null, null)
        assertEquals(Veredito.NAO_TESTADA, achado.veredito)
        assertEquals(OrigemVeredito.NENHUM, achado.origem)
    }

    // --- o que vai para o CSV ---

    /**
     * Este e o caso que a versao anterior nao conseguia representar: havia rede
     * aberta, ela FOI testada e nao tinha internet. Reportar so as OK deixava a
     * coluna dizendo "nada testado" justamente num ponto vermelho por medicao.
     */
    @Test fun `com rede aberta sem internet o CSV reporta SEM_INTERNET`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.TIMEOUT)
        val (escolhida, achado) = cache.melhorAvaliada(listOf(rede("IFPB", "aa:01", -50)))!!
        assertEquals("aa:01", escolhida.bssid)
        assertEquals(Veredito.SEM_INTERNET, achado.veredito)
        assertEquals(OrigemVeredito.BSSID, achado.origem)
    }

    @Test fun `havendo rede com internet ela e a reportada mesmo sendo mais fraca`() {
        cache.registrar("aa:01", "IFPB", ResultadoTeste.OK)
        cache.registrar("bb:01", "Visitantes", ResultadoTeste.TIMEOUT)
        val (escolhida, achado) = cache.melhorAvaliada(
            listOf(rede("IFPB", "aa:01", -80), rede("Visitantes", "bb:01", -40))
        )!!
        assertEquals("aa:01", escolhida.bssid)
        assertEquals(Veredito.OK, achado.veredito)
    }

    @Test fun `rede aberta ainda nao testada e reportada como NAO_TESTADA`() {
        val (escolhida, achado) = cache.melhorAvaliada(listOf(rede("IFPB", "aa:01", -50)))!!
        assertEquals("aa:01", escolhida.bssid)
        assertEquals(Veredito.NAO_TESTADA, achado.veredito)
        assertEquals(OrigemVeredito.NENHUM, achado.origem)
    }

    @Test fun `sem redes abertas nao ha o que reportar`() {
        assertNull(cache.melhorAvaliada(emptyList()))
    }
}
