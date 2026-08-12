package br.edu.ifpb.sniffer.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.edu.ifpb.sniffer.SnifferApp
import br.edu.ifpb.sniffer.coleta.Camada
import br.edu.ifpb.sniffer.coleta.ColetaService
import br.edu.ifpb.sniffer.coleta.EstadoColeta
import br.edu.ifpb.sniffer.coleta.AcaoValidacao
import br.edu.ifpb.sniffer.dados.local.ContagemAndar
import br.edu.ifpb.sniffer.dados.local.PontoMapa
import br.edu.ifpb.sniffer.dados.local.RegistroHora
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.exportacao.ExportadorCsv
import br.edu.ifpb.sniffer.mapa.CampusGeoJson
import br.edu.ifpb.sniffer.mapa.MapaCampusDados
import br.edu.ifpb.sniffer.mapa.PosicaoAtual
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Faixa horaria escolhida no historico. null = mostrar tudo acumulado. */
data class FaixaHoraria(val dataLocal: String, val hora: Int)

@OptIn(ExperimentalCoroutinesApi::class)
class ColetaViewModel(aplicacao: Application) : AndroidViewModel(aplicacao) {

    private val app = aplicacao as SnifferApp
    private val dao = app.banco.pontoColetaDao()
    private val exportador = ExportadorCsv(dao, app.banco.redeFaixaDao())

    val coletando = EstadoColeta.coletando
    val ultimaAmostra = EstadoColeta.ultimaAmostra
    val andar = EstadoColeta.andar
    val camada = EstadoColeta.camada
    val mensagem = EstadoColeta.mensagem
    val alertaValidacao = EstadoColeta.alertaValidacao
    val progressoValidacao = EstadoColeta.progressoValidacao

    private val _faixaSelecionada = MutableStateFlow<FaixaHoraria?>(null)
    val faixaSelecionada: StateFlow<FaixaHoraria?> = _faixaSelecionada.asStateFlow()

    private val _mapa = MutableStateFlow<MapaCampusDados?>(null)
    val mapa: StateFlow<MapaCampusDados?> = _mapa.asStateFlow()

    val idAlunoSalvo: StateFlow<String> = app.preferencias.idAluno
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val totalPontos: StateFlow<Int> = dao.total()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val contagemPorAndar: StateFlow<Map<Andar, Int>> = dao.contagemPorAndar()
        .map { lista -> lista.associate { it.andar to it.total } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val historico: StateFlow<List<RegistroHora>> = dao.historico()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * A pintura do mapa. Por padrao soma tudo do pavimento; se o aluno escolher
     * uma faixa no historico, mostra so aquela.
     */
    val pontosMapa: StateFlow<List<PontoMapa>> =
        combine(andar, _faixaSelecionada) { andarAtual, faixa -> andarAtual to faixa }
            .flatMapLatest { (andarAtual, faixa) ->
                if (faixa == null) {
                    dao.paraMapa(andarAtual)
                } else {
                    dao.paraMapaDaFaixa(andarAtual, faixa.dataLocal, faixa.hora)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val posicao: StateFlow<PosicaoAtual?> = ultimaAmostra
        .map { amostra ->
            val latitude = amostra?.latitude
            val longitude = amostra?.longitude
            if (latitude == null || longitude == null) {
                null
            } else {
                PosicaoAtual(
                    latitude = latitude,
                    longitude = longitude,
                    precisaoM = amostra.precisaoM ?: 0f,
                    classificacao = amostra.classificacao,
                    classificacaoAlcancavel = amostra.classificacaoAlcancavel
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { CampusGeoJson.carregar(app) }
                .onSuccess { _mapa.value = it }
                .onFailure { mensagem.value = "Falha ao carregar o mapa do campus." }
        }
    }

    fun definirAndar(valor: Andar) {
        andar.value = valor
    }

    /** Alterna entre o que o aluno sentiu e o que era alcançável naquele ponto. */
    fun alternarCamada() {
        camada.value =
            if (camada.value == Camada.EXPERIENCIA) Camada.ALCANCAVEL else Camada.EXPERIENCIA
    }

    fun selecionarFaixa(faixa: FaixaHoraria?) {
        _faixaSelecionada.value = faixa
    }

    fun alternarColeta(contexto: Context) {
        if (coletando.value) ColetaService.parar(contexto) else ColetaService.iniciar(contexto)
    }

    fun iniciarValidacao() {
        EstadoColeta.acoesValidacao.trySend(AcaoValidacao.INICIAR)
    }

    fun adiarValidacao() {
        EstadoColeta.acoesValidacao.trySend(AcaoValidacao.ADIAR)
    }

    fun encerrarValidacao() {
        EstadoColeta.acoesValidacao.trySend(AcaoValidacao.ENCERRAR)
    }

    fun exportar(contexto: Context, nome: String) = viewModelScope.launch {
        app.preferencias.definirIdAluno(nome)
        runCatching { exportador.exportar(contexto, nome) }
            .onSuccess {
                mensagem.value =
                    "${it.pontos} pontos e ${it.redes} redes exportados: ${it.nomeArquivo}"
            }
            .onFailure { mensagem.value = it.message ?: "Falha ao exportar." }
    }

    fun limpar() = viewModelScope.launch {
        dao.limpar()
        app.banco.redeFaixaDao().limpar()
        _faixaSelecionada.value = null
        mensagem.value = "Banco local limpo."
    }

    fun mensagemMostrada() {
        mensagem.value = null
    }

    fun informar(texto: String) {
        mensagem.value = texto
    }
}
