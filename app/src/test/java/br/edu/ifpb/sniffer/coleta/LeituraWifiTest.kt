package br.edu.ifpb.sniffer.coleta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeituraWifiTest {

    @Test fun `delta sticky mede o quanto se perde por nao trocar de AP`() {
        val leitura = LeituraWifi(conectado = true, rssi = -78, melhorRssiVisivel = -52)
        assertEquals(26, leitura.deltaSticky)
    }

    @Test fun `delta sticky negativo significa que o AP atual e o melhor`() {
        val leitura = LeituraWifi(conectado = true, rssi = -50, melhorRssiVisivel = -63)
        assertEquals(-13, leitura.deltaSticky)
    }

    @Test fun `sem vizinho nao ha delta`() {
        val leitura = LeituraWifi(conectado = true, rssi = -60, melhorRssiVisivel = null)
        assertNull(leitura.deltaSticky)
    }

    @Test fun `sem conexao nao ha delta`() {
        assertNull(LeituraWifi(conectado = false).deltaSticky)
    }

    @Test fun `sem redes abertas a lista vem vazia`() {
        assertEquals(emptyList<RedeAberta>(), LeituraWifi(conectado = false).redesAbertas)
    }
}
