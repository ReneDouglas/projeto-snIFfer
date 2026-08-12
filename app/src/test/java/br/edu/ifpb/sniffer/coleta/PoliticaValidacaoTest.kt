package br.edu.ifpb.sniffer.coleta

import br.edu.ifpb.sniffer.dados.local.RedeFaixa
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.EstadoValidacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PoliticaValidacaoTest {
    private fun registro(
        bssid: String,
        ultimaTentativa: Long? = null
    ) = RedeFaixa(
        idDispositivo = "disp-1",
        dataLocal = "2026-08-10",
        hora = 11,
        andar = Andar.TERREO,
        bssid = bssid,
        ssid = "IFPB",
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
        estadoValidacao = EstadoValidacao.NAO_TESTADA,
        ultimaTentativaMillis = ultimaTentativa
    )

    @Test fun `exige sinal forte e duas amostras consecutivas`() {
        val forte = RedeAberta("IFPB", "aa:01", -70)
        val fraca = RedeAberta("Livre", "bb:01", -71)
        val candidatas = PoliticaValidacao.candidatas(
            abertas = listOf(forte, fraca),
            registros = listOf(registro("aa:01"), registro("bb:01")),
            vistasConsecutivas = mapOf("AA:01" to 2, "BB:01" to 2),
            agora = 1_000_000,
            testadaDiretamente = { false }
        )
        assertEquals(listOf(forte), candidatas)
    }

    @Test fun `respeita cooldown e volta a oferecer depois de tres minutos`() {
        val rede = RedeAberta("IFPB", "aa:01", -50)
        val agora = 1_000_000L
        val durante = PoliticaValidacao.candidatas(
            listOf(rede),
            listOf(registro("aa:01", agora - PoliticaValidacao.COOLDOWN_MS + 1)),
            mapOf("AA:01" to 2),
            agora,
            { false }
        )
        val depois = PoliticaValidacao.candidatas(
            listOf(rede),
            listOf(registro("aa:01", agora - PoliticaValidacao.COOLDOWN_MS)),
            mapOf("AA:01" to 2),
            agora,
            { false }
        )
        assertTrue(durante.isEmpty())
        assertEquals(listOf(rede), depois)
    }

    @Test fun `nao oferece AP ja testado diretamente e limita a tres`() {
        val redes = (1..5).map { indice -> RedeAberta("Rede$indice", "aa:0$indice", -40 - indice) }
        val candidatas = PoliticaValidacao.candidatas(
            abertas = redes,
            registros = redes.map { registro(it.bssid) },
            vistasConsecutivas = redes.associate { it.bssid.uppercase() to 2 },
            agora = 1_000_000,
            testadaDiretamente = { it.equals("aa:01", ignoreCase = true) }
        )
        assertEquals(3, candidatas.size)
        assertTrue(candidatas.none { it.bssid == "aa:01" })
    }
}
