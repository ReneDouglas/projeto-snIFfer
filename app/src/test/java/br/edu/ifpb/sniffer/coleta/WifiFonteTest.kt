package br.edu.ifpb.sniffer.coleta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `ehConectado` e exatamente a logica que produziu 77% de SEM_WIFI no teste de
 * campo do IFPB: o Android 12+ redige o BSSID e o app concluia "sem Wi-Fi" num
 * lugar com sinal perfeito. Ficou sem teste por depender de `WifiInfo`; extraida
 * como funcao pura, agora fica travada.
 */
class WifiFonteTest {

    @Test fun `BSSID valido significa conectado`() {
        assertTrue(WifiFonte.ehConectado("00:1a:2b:3c:4d:5e"))
    }

    /** O valor que o Android devolve quando redige o BSSID por politica. */
    @Test fun `BSSID redigido nao conta como conectado`() {
        assertFalse(WifiFonte.ehConectado("02:00:00:00:00:00"))
    }

    @Test fun `BSSID nulo nao conta como conectado`() {
        assertFalse(WifiFonte.ehConectado("00:00:00:00:00:00"))
    }

    @Test fun `ausencia de BSSID nao conta como conectado`() {
        assertFalse(WifiFonte.ehConectado(null))
    }

    // --- conversao de frequencia em canal ---

    @Test fun `canais de 2 ponto 4 GHz`() {
        assertEquals(1, WifiFonte.canalDe(2412))
        assertEquals(6, WifiFonte.canalDe(2437))
        assertEquals(13, WifiFonte.canalDe(2472))
    }

    /** O canal 14 e o unico fora da progressao regular de 5 MHz. */
    @Test fun `canal 14 e caso especial`() {
        assertEquals(14, WifiFonte.canalDe(2484))
    }

    @Test fun `canais de 5 GHz`() {
        assertEquals(36, WifiFonte.canalDe(5180))
        assertEquals(149, WifiFonte.canalDe(5745))
    }

    @Test fun `canais de 6 GHz`() {
        assertEquals(1, WifiFonte.canalDe(5955))
        assertEquals(93, WifiFonte.canalDe(6415))
    }

    @Test fun `frequencia fora das faixas conhecidas nao inventa canal`() {
        assertNull(WifiFonte.canalDe(0))
        assertNull(WifiFonte.canalDe(3000))
        assertNull(WifiFonte.canalDe(9999))
    }

    // --- contagem de redes vs contagem de APs ---

    /**
     * A coluna do CSV promete "redes". Um corredor coberto por varios APs do
     * mesmo SSID e uma rede, nao varias -- senao o aluno reporta 9 redes abertas
     * num campus que tem 1.
     */
    @Test fun `conta redes distintas e nao APs`() {
        val leitura = LeituraWifi(
            conectado = true,
            redesAbertas = listOf(
                RedeAberta("IFPB-Alunos", "aa:01", -50),
                RedeAberta("IFPB-Alunos", "aa:02", -61),
                RedeAberta("IFPB-Alunos", "aa:03", -70),
                RedeAberta("Visitantes", "bb:01", -75)
            )
        )
        assertEquals(4, leitura.redesAbertas.size)
        assertEquals(2, leitura.qtdRedesAbertas)
    }

    @Test fun `sem redes abertas a contagem e zero`() {
        assertEquals(0, LeituraWifi(conectado = false).qtdRedesAbertas)
    }

    // --- idade da varredura ---
    //
    // ScanResult.timestamp vem em MICROSSEGUNDOS desde o boot. Errar a unidade
    // aqui faria o app descartar tudo (inventando zona morta) ou nada (usando o
    // ambiente de 200 m atras como se fosse o daqui).

    @Test fun `varredura recente e considerada fresca`() {
        val agoraUs = 100_000_000L
        assertTrue(WifiFonte.estaFresco(agoraUs - 5_000_000L, agoraUs))
    }

    @Test fun `varredura no limite ainda e fresca`() {
        val agoraUs = 100_000_000L
        val limiteUs = WifiFonte.IDADE_MAXIMA_MS * 1_000
        assertTrue(WifiFonte.estaFresco(agoraUs - limiteUs, agoraUs))
    }

    @Test fun `varredura alem do limite nao e fresca`() {
        val agoraUs = 100_000_000L
        val limiteUs = WifiFonte.IDADE_MAXIMA_MS * 1_000
        assertFalse(WifiFonte.estaFresco(agoraUs - limiteUs - 1, agoraUs))
    }

    /** A 1,3 m/s, 160 s de cache descrevem o ambiente de ~200 m atras. */
    @Test fun `cache de 160 segundos e rejeitado`() {
        val agoraUs = 500_000_000L
        assertFalse(WifiFonte.estaFresco(agoraUs - 160_000_000L, agoraUs))
    }

    @Test fun `o pedido de varredura cabe no limite de 4 por 2 minutos`() {
        val pedidosEmDoisMinutos = 120_000L / WifiFonte.INTERVALO_VARREDURA_MS
        assertTrue("intervalo curto demais", pedidosEmDoisMinutos <= 4)
    }
}
