package br.edu.ifpb.sniffer.coleta

import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.Classificacao
import br.edu.ifpb.sniffer.dados.modelo.OrigemVeredito
import br.edu.ifpb.sniffer.dados.modelo.Veredito
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.channels.Channel

/** Uma rede aberta audivel com o que se sabe sobre ela. Alimenta a lista na tela. */
data class RedeAvaliada(
    val rede: RedeAberta,
    val veredito: Veredito,
    val origem: OrigemVeredito
)

/** Qual leitura o mapa esta pintando. */
enum class Camada(val rotulo: String) {
    EXPERIENCIA("Experiência"),
    ALCANCAVEL("Alcançável")
}

/** O que o visor ao vivo mostra a cada amostra. */
data class Amostra(
    val leitura: LeituraWifi,
    val medicao: Medicao,
    val classificacao: Classificacao,
    val classificacaoAlcancavel: Classificacao,
    /** Redes abertas ouvidas aqui, da mais forte para a mais fraca. */
    val redes: List<RedeAvaliada>,
    val melhorAberta: RedeAberta?,
    val latitude: Double?,
    val longitude: Double?,
    val precisaoM: Float?,
    /** false quando a amostra foi medida mas nao persistida (aluno parado). */
    val persistida: Boolean
)

/** Convite automatico: aparece so depois de duas leituras fortes consecutivas. */
data class AlertaValidacao(val redes: List<RedeAberta>)

/** Estado enxuto da parada guiada, limitado a um minuto. */
data class ProgressoValidacao(
    val total: Int,
    val concluidas: Int,
    val atual: RedeAberta?,
    val terminaEmMillis: Long,
    val mensagem: String
)

enum class AcaoValidacao {
    INICIAR,
    ADIAR,
    ENCERRAR
}

/**
 * Ponte entre o [ColetaService] e a UI.
 *
 * Um objeto compartilhado em vez de binder/DI: o servico escreve, a tela observa,
 * e o aluno consegue ler o codigo inteiro numa sentada. [andar] e [camada] vao no
 * sentido oposto -- a UI escreve, o servico e o mapa leem.
 */
object EstadoColeta {
    val coletando = MutableStateFlow(false)
    val andar = MutableStateFlow(Andar.TERREO)
    val camada = MutableStateFlow(Camada.EXPERIENCIA)
    val ultimaAmostra = MutableStateFlow<Amostra?>(null)
    val alertaValidacao = MutableStateFlow<AlertaValidacao?>(null)
    val progressoValidacao = MutableStateFlow<ProgressoValidacao?>(null)
    val acoesValidacao = Channel<AcaoValidacao>(Channel.BUFFERED)
    val mensagem = MutableStateFlow<String?>(null)
}
