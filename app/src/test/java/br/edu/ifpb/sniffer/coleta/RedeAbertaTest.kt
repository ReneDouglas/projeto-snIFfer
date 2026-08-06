package br.edu.ifpb.sniffer.coleta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A deteccao de rede aberta e o que decide quais APs entram no survey multi-AP.
 * Errar aqui significa tentar testar rede com senha (nunca funcionaria) ou
 * descartar rede aberta boa (o mapa mentiria dizendo que nao havia opcao).
 *
 * As strings sao as que o Android devolve de fato em `ScanResult.capabilities`.
 */
class RedeAbertaTest {

    @Test fun `rede sem seguranca e aberta`() {
        assertTrue(ehSegurancaAberta("[ESS]"))
    }

    @Test fun `WPA2-PSK e fechada`() {
        assertFalse(ehSegurancaAberta("[WPA2-PSK-CCMP][ESS]"))
    }

    @Test fun `WPA3-SAE e fechada`() {
        assertFalse(ehSegurancaAberta("[RSN-SAE-CCMP][ESS]"))
    }

    @Test fun `WPA2-Enterprise e fechada`() {
        assertFalse(ehSegurancaAberta("[WPA2-EAP-CCMP][ESS]"))
    }

    @Test fun `WEP e fechada`() {
        assertFalse(ehSegurancaAberta("[WEP][ESS]"))
    }

    @Test fun `WPA e WPA2 juntos e fechada`() {
        assertFalse(ehSegurancaAberta("[WPA-PSK-TKIP][WPA2-PSK-CCMP][ESS]"))
    }

    /**
     * OWE ("Enhanced Open") cifra o enlace mas nao pede credencial. O aluno
     * conecta sem senha, entao conta como aberta -- mesmo trazendo RSN no texto.
     */
    @Test fun `OWE e aberta apesar do RSN`() {
        assertTrue(ehSegurancaAberta("[RSN-OWE-CCMP][ESS]"))
    }

    /**
     * A string real do Android traz RSN. Escrever "[ESS][OWE_TRANSITION]" faria o
     * teste passar mesmo apagando a regra de OWE, porque nao ha marcador de
     * seguranca nenhum nela -- o teste nao testaria o que promete.
     */
    @Test fun `OWE_TRANSITION e aberta apesar do RSN`() {
        assertTrue(ehSegurancaAberta("[RSN-OWE_TRANSITION-CCMP][ESS]"))
    }

    @Test fun `identifica quais sao OWE`() {
        assertTrue(ehSegurancaOwe("[RSN-OWE-CCMP][ESS]"))
        assertTrue(ehSegurancaOwe("[RSN-OWE_TRANSITION-CCMP][ESS]"))
        assertFalse(ehSegurancaOwe("[ESS]"))
        assertFalse(ehSegurancaOwe("[WPA2-PSK-CCMP][ESS]"))
        assertFalse(ehSegurancaOwe(null))
    }

    @Test fun `capabilities nulo nao e tratado como aberta`() {
        assertFalse(ehSegurancaAberta(null))
    }

    @Test fun `minusculas tambem sao reconhecidas`() {
        assertFalse(ehSegurancaAberta("[wpa2-psk-ccmp][ess]"))
    }

    // --- serializacao para o CSV ---

    @Test fun `serializa a lista no formato do CSV`() {
        val texto = listOf(
            RedeAberta("IFPB-Alunos", "aa:bb:cc:dd:ee:01", -52),
            RedeAberta("Visitantes", "aa:bb:cc:dd:ee:02", -71)
        ).paraTexto()
        assertEquals("IFPB-Alunos~aa:bb:cc:dd:ee:01~-52;Visitantes~aa:bb:cc:dd:ee:02~-71", texto)
    }

    /** Um SSID com separador dentro nao pode quebrar a coluna nem o CSV inteiro. */
    @Test fun `separadores dentro do SSID sao neutralizados`() {
        val texto = listOf(RedeAberta("casa~da;vo,ana", "aa:bb", -60)).paraTexto()
        assertEquals("casa_da_vo_ana~aa:bb~-60", texto)
    }

    @Test fun `lista vazia vira texto vazio`() {
        assertEquals("", emptyList<RedeAberta>().paraTexto())
    }
}
