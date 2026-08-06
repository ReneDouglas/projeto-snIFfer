package br.edu.ifpb.sniffer.coleta

import br.edu.ifpb.sniffer.dados.modelo.Classificacao
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Trava a matriz da secao 4 do CONTEXTO.md celula por celula. Se alguem mexer
 * num limiar sem atualizar o documento (e o dashboard), estes testes quebram.
 */
class ClassificadorTest {

    // wifiConectado e um parametro proprio, e nao derivado de `rssi != null`:
    // acoplar os dois faria o caso "conectado sem RSSI" nunca ser testado, e o
    // teste de CINZA passaria pelo motivo errado.
    private fun classificar(
        rssi: Int?,
        latencia: Long?,
        resultado: ResultadoTeste,
        conectado: Boolean = rssi != null
    ) = Classificador.classificar(
        wifiConectado = conectado,
        rssi = rssi,
        latenciaMs = latencia,
        resultado = resultado
    )

    private fun ok(rssi: Int, latencia: Long) = classificar(rssi, latencia, ResultadoTeste.OK)

    // --- Linha "Forte" (>= -65 dBm) ---

    @Test fun `forte com ping bom e verde`() =
        assertEquals(Classificacao.VERDE, ok(-50, 40))

    @Test fun `forte com ping lento e amarelo`() =
        assertEquals(Classificacao.AMARELO, ok(-50, 250))

    @Test fun `forte com ping ruim e vermelho`() =
        assertEquals(Classificacao.VERMELHO, ok(-50, 900))

    // --- Linha "Fraco" (-66 a -80 dBm) ---

    @Test fun `fraco com ping bom e amarelo`() =
        assertEquals(Classificacao.AMARELO, ok(-72, 40))

    @Test fun `fraco com ping lento e amarelo`() =
        assertEquals(Classificacao.AMARELO, ok(-72, 250))

    @Test fun `fraco com ping ruim e vermelho`() =
        assertEquals(Classificacao.VERMELHO, ok(-72, 900))

    // --- Linha "Muito fraco" (< -80 dBm) ---

    @Test fun `muito fraco com ping bom e amarelo`() =
        assertEquals(Classificacao.AMARELO, ok(-88, 40))

    @Test fun `muito fraco com ping lento e vermelho`() =
        assertEquals(Classificacao.VERMELHO, ok(-88, 250))

    @Test fun `muito fraco com ping ruim e vermelho`() =
        assertEquals(Classificacao.VERMELHO, ok(-88, 900))

    // --- Fronteiras exatas dos limiares ---

    @Test fun `menos 65 ainda e forte`() =
        assertEquals(Classificacao.VERDE, ok(-65, 40))

    @Test fun `menos 66 ja e fraco`() =
        assertEquals(Classificacao.AMARELO, ok(-66, 40))

    @Test fun `menos 80 ainda e fraco`() =
        assertEquals(Classificacao.AMARELO, ok(-80, 250))

    @Test fun `menos 81 ja e muito fraco`() =
        assertEquals(Classificacao.VERMELHO, ok(-81, 250))

    @Test fun `99ms e ping bom`() =
        assertEquals(Classificacao.VERDE, ok(-50, 99))

    @Test fun `100ms ja e ping lento`() =
        assertEquals(Classificacao.AMARELO, ok(-50, 100))

    @Test fun `400ms ainda e ping lento`() =
        assertEquals(Classificacao.AMARELO, ok(-50, 400))

    @Test fun `401ms ja e ping ruim`() =
        assertEquals(Classificacao.VERMELHO, ok(-50, 401))

    // --- Casos especiais ---

    @Test fun `sem wifi e cinza mesmo sem teste`() =
        assertEquals(Classificacao.CINZA, classificar(null, null, ResultadoTeste.SEM_WIFI))

    /** Desconectado e CINZA mesmo com RSSI no objeto — quem manda e o flag. */
    @Test fun `desconectado e cinza mesmo com rssi presente`() =
        assertEquals(
            Classificacao.CINZA,
            classificar(-40, 30, ResultadoTeste.OK, conectado = false)
        )

    /** Conectado sem RSSI tambem e CINZA: sem sinal nao da para classificar. */
    @Test fun `conectado sem rssi e cinza`() =
        assertEquals(
            Classificacao.CINZA,
            classificar(null, 30, ResultadoTeste.OK, conectado = true)
        )

    @Test fun `timeout com sinal excelente e vermelho`() =
        assertEquals(Classificacao.VERMELHO, classificar(-40, null, ResultadoTeste.TIMEOUT))

    @Test fun `portal cativo e vermelho apesar da latencia baixa`() =
        assertEquals(Classificacao.VERMELHO, classificar(-40, 15, ResultadoTeste.PORTAL_CATIVO))

    @Test fun `erro de rede e vermelho`() =
        assertEquals(Classificacao.VERMELHO, classificar(-40, null, ResultadoTeste.ERRO_REDE))

    // --- Matriz REDUZIDA: camada "alcancavel" ---
    //
    // Para rede nao conectada existe RSSI mas nao existe latencia medida ali, entao
    // a latencia simplesmente nao entra. Vale sinal + internet confirmada.

    @Test fun `alcancavel forte com internet e verde`() =
        assertEquals(Classificacao.VERDE, Classificador.classificarAlcancavel(-50, true))

    @Test fun `alcancavel fraco com internet e amarelo`() =
        assertEquals(Classificacao.AMARELO, Classificador.classificarAlcancavel(-72, true))

    @Test fun `alcancavel muito fraco com internet ainda e amarelo`() =
        assertEquals(Classificacao.AMARELO, Classificador.classificarAlcancavel(-88, true))

    @Test fun `alcancavel com redes abertas mas nenhuma com internet e vermelho`() =
        assertEquals(Classificacao.VERMELHO, Classificador.classificarAlcancavel(null, true))

    @Test fun `alcancavel sem nenhuma rede aberta audivel e cinza`() =
        assertEquals(Classificacao.CINZA, Classificador.classificarAlcancavel(null, false))

    @Test fun `alcancavel usa o mesmo limiar de sinal forte da matriz completa`() {
        assertEquals(Classificacao.VERDE, Classificador.classificarAlcancavel(-65, true))
        assertEquals(Classificacao.AMARELO, Classificador.classificarAlcancavel(-66, true))
    }

    /**
     * As duas matrizes tem de concordar no caso feliz: sinal forte com internet
     * boa e verde nas duas leituras. Se divergirem aqui, uma das duas esta errada.
     */
    @Test fun `as duas matrizes concordam com sinal forte e internet boa`() {
        assertEquals(ok(-50, 40), Classificador.classificarAlcancavel(-50, true))
    }
}
