package br.edu.ifpb.sniffer.coleta

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import br.edu.ifpb.sniffer.R
import br.edu.ifpb.sniffer.SnifferApp
import br.edu.ifpb.sniffer.dados.local.PontoColeta
import br.edu.ifpb.sniffer.dados.local.PontoColetaDao
import br.edu.ifpb.sniffer.dados.local.RedeFaixa
import br.edu.ifpb.sniffer.dados.local.RepositorioRedes
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.Classificacao
import br.edu.ifpb.sniffer.dados.modelo.EstadoValidacao
import br.edu.ifpb.sniffer.dados.modelo.OrigemVeredito
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste
import br.edu.ifpb.sniffer.dados.modelo.Veredito
import br.edu.ifpb.sniffer.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

/**
 * Foreground service que executa o loop de coleta.
 *
 * Cadencia hibrida: mede a cada [INTERVALO_MS], mas so persiste quando o aluno
 * caminhou mais de [DESLOCAMENTO_MINIMO_M]. Medir sempre mantem o visor e o
 * pincel vivos; persistir so ao andar evita empilhar centenas de pontos
 * identicos com o aluno parado conversando no corredor.
 */
class ColetaService : Service() {

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var jobLocalizacao: Job? = null
    private var jobColeta: Job? = null

    private lateinit var wifiFonte: WifiFonte
    private lateinit var localizacaoFonte: LocalizacaoFonte
    private lateinit var redeObservador: RedeWifiObservador
    private lateinit var sugestor: SugestorRedes
    private lateinit var dao: PontoColetaDao
    private lateinit var repositorioRedes: RepositorioRedes
    private val teste = TesteConectividade()

    /** Memoria da sessao sobre quais redes entregam internet. */
    private val vereditos = VeredictoRedes()

    private var idDispositivo: String = ""

    /** Identifica esta caminhada. Nasce no iniciar, morre no parar. */
    private var sessaoId: Long = 0L

    /**
     * Baldes (data, hora, andar) que esta sessao ja limpou. So limpamos uma vez
     * por balde: do segundo ponto em diante os dados sao desta mesma sessao e
     * apaga-los seria apagar o proprio trabalho.
     */
    private val baldesReivindicados = mutableSetOf<String>()

    /** Faixa restaurada na memoria. Muda automaticamente na virada da hora. */
    private var faixaCarregada: String? = null

    /** Leituras fortes seguidas por BSSID, usadas para nao alertar por um pico. */
    private val vistasConsecutivas = mutableMapOf<String, Int>()

    private val mutexValidacao = Mutex()
    private var sessaoValidacao: SessaoValidacao? = null
    private var jobAcoesValidacao: Job? = null
    private var jobLimiteValidacao: Job? = null

    @Volatile private var ultimaLocalizacao: Location? = null
    private var ultimaPersistida: Location? = null
    private var totalPersistidos = 0

    private data class SessaoValidacao(
        val dataLocal: String,
        val hora: Int,
        val andar: Andar,
        val total: Int,
        val pendentes: MutableList<RedeAberta>,
        val terminaEmMillis: Long,
        val terminaEmDecorrido: Long,
        var inicioAtualDecorrido: Long
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as SnifferApp
        dao = app.banco.pontoColetaDao()
        repositorioRedes = RepositorioRedes(app.banco.redeFaixaDao())
        wifiFonte = WifiFonte(this)
        localizacaoFonte = LocalizacaoFonte(this)
        redeObservador = RedeWifiObservador(this)
        sugestor = SugestorRedes(this)
        criarCanalNotificacao()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACAO_PARAR -> pararColeta()
            ACAO_INICIAR -> iniciarColeta()
            // Intent nulo e o sistema RECRIANDO o servico depois de matar o
            // processo. Nao se pode tratar isso como "iniciar": a sessao nova
            // teria outro sessaoId e o andar voltaria ao padrao TERREO, e o
            // primeiro ponto gravado apagaria por DELETE o balde da caminhada
            // anterior. Melhor nao ressuscitar -- a coleta e uma acao deliberada
            // do aluno, e ele percebe que parou.
            else -> {
                Log.w(TAG, "onStartCommand sem acao (recriacao do servico): encerrando")
                pararColeta()
            }
        }
        return START_NOT_STICKY
    }

    private fun iniciarColeta() {
        if (EstadoColeta.coletando.value) return

        ServiceCompat.startForeground(
            this,
            ID_NOTIFICACAO,
            construirNotificacao("Iniciando..."),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        )

        sessaoId = System.currentTimeMillis()
        baldesReivindicados.clear()
        // A memoria e recarregada do banco assim que soubermos data e hora. A
        // validade e horaria, nao limitada a esta caminhada: voltar ao corredor
        // na mesma aula nao deve repetir testes ja feitos.
        vereditos.limpar()
        faixaCarregada = null
        vistasConsecutivas.clear()
        EstadoColeta.alertaValidacao.value = null
        EstadoColeta.progressoValidacao.value = null
        while (EstadoColeta.acoesValidacao.tryReceive().isSuccess) {
            // Descarta toques que ficaram na fila depois de uma sessao anterior.
        }
        sugestor.limpar()
        ultimaPersistida = null
        totalPersistidos = 0

        EstadoColeta.coletando.value = true
        // registerNetworkCallback pode lancar TooManyRequestsException. Sem o
        // runCatching a excecao subiria pelo onStartCommand e derrubaria o app na
        // cara do aluno, sem explicacao.
        runCatching { redeObservador.registrar() }
            .onFailure { Log.e(TAG, "Falha ao observar a rede Wi-Fi", it) }

        jobLocalizacao = escopo.launch {
            localizacaoFonte.atualizacoes().collect { ultimaLocalizacao = it }
        }

        jobColeta = escopo.launch {
            idDispositivo = (application as SnifferApp).preferencias.obterIdDispositivo()
            while (isActive) {
                runCatching { amostrar() }
                    .onFailure { Log.e(TAG, "Falha ao amostrar", it) }
                delay(INTERVALO_MS)
            }
        }

        jobAcoesValidacao = escopo.launch {
            for (acao in EstadoColeta.acoesValidacao) {
                runCatching { processarAcaoValidacao(acao) }
                    .onFailure { Log.e(TAG, "Falha na validacao guiada", it) }
            }
        }
    }

    private suspend fun amostrar() {
        val agora = System.currentTimeMillis()
        val zonado = Instant.ofEpochMilli(agora).atZone(ZoneId.systemDefault())
        val dataLocal = zonado.toLocalDate().toString()
        val hora = zonado.hour
        val andar = EstadoColeta.andar.value
        garantirFaixaCarregada(dataLocal, hora)

        val leitura = wifiFonte.ler(redeObservador.info.value)

        // Observacoes de APs sao acumuladas mesmo com o aluno parado, mas numa
        // tabela separada. Elas enriquecem o relatorio sem criar novos votos no
        // mapa de cobertura.
        repositorioRedes.observar(
            idDispositivo = idDispositivo,
            dataLocal = dataLocal,
            hora = hora,
            andar = andar,
            sessaoId = sessaoId,
            agora = agora,
            local = ultimaLocalizacao,
            redes = leitura.redesAbertas
        )
        atualizarVistasConsecutivas(leitura.redesAbertas)

        // Sugere ao sistema as abertas ouvidas: e o que faz o celular circular
        // entre elas sozinho e render vereditos novos sem toque do aluno.
        sugestor.atualizar(leitura.redesAbertas)

        val redeWifi = if (leitura.conectado) redeObservador.rede.value else null
        val medicao = teste.medir(redeWifi)

        // Cada teste feito com o celular associado alimenta o cache. E daqui que
        // sai o veredito por BSSID de graca, sem nenhuma associacao forcada.
        var testeAbertoPersistido = false
        if (leitura.conectado) {
            // So um AP que tambem aparece como aberto na varredura alimenta os
            // vereditos da camada alcancavel. Isso evita atribuir a uma aberta
            // um teste feito numa rede protegida de mesmo nome.
            val abertaConectada = leitura.bssid?.let { conectado ->
                leitura.redesAbertas.firstOrNull { it.bssid.equals(conectado, ignoreCase = true) }
            }
            if (abertaConectada != null) {
                vereditos.registrar(abertaConectada.bssid, abertaConectada.ssid, medicao.resultado)
                testeAbertoPersistido = repositorioRedes.registrarTeste(
                    idDispositivo = idDispositivo,
                    dataLocal = dataLocal,
                    hora = hora,
                    andar = andar,
                    bssid = abertaConectada.bssid,
                    resultado = medicao.resultado,
                    latenciaMs = medicao.latenciaMs,
                    agora = agora
                )
            }
        }

        avancarValidacao(
            leitura = leitura,
            medicao = medicao,
            agora = System.currentTimeMillis(),
            agoraDecorrido = SystemClock.elapsedRealtime(),
            testeAbertoPersistido = testeAbertoPersistido
        )

        val historicoRedes = repositorioRedes.daFaixa(idDispositivo, dataLocal, hora)
        atualizarAlertaValidacao(leitura.redesAbertas, historicoRedes, agora)

        val classificacao = Classificador.classificar(
            wifiConectado = leitura.conectado,
            rssi = leitura.rssi,
            latenciaMs = medicao.latenciaMs,
            resultado = medicao.resultado
        )

        // Camada "alcancavel": a melhor rede aberta com internet confirmada que se
        // ouve daqui. Vence a mais forte.
        val melhorAberta = vereditos.melhorComInternet(leitura.redesAbertas)
        val alcancavel = Classificador.classificarAlcancavel(
            melhorRssiComInternet = melhorAberta?.rssi,
            haRedesAbertas = leitura.redesAbertas.isNotEmpty()
        )
        // Para o CSV: se nenhuma aberta tem internet, reporta a mais forte assim
        // mesmo com o veredito real, para a coluna nao ficar degenerada.
        val avaliada = vereditos.melhorAvaliada(leitura.redesAbertas)

        val local = ultimaLocalizacao
        val anterior = ultimaPersistida
        val andou = local != null &&
            (anterior == null || anterior.distanceTo(local) >= DESLOCAMENTO_MINIMO_M)

        // `andou` so e verdadeiro quando `local` nao e nulo, dai o smart cast abaixo.
        if (andou) {
            dao.inserir(
                PontoColeta(
                    idAluno = "",
                    idDispositivo = idDispositivo,
                    sessaoId = sessaoId,
                    timestampMillis = agora,
                    dataLocal = dataLocal,
                    hora = hora,
                    latitude = local.latitude,
                    longitude = local.longitude,
                    precisaoM = local.accuracy,
                    andar = andar,
                    wifiConectado = leitura.conectado,
                    ssid = leitura.ssid,
                    bssid = leitura.bssid,
                    rssi = leitura.rssi,
                    frequenciaMhz = leitura.frequenciaMhz,
                    canal = leitura.canal,
                    linkSpeedMbps = leitura.linkSpeedMbps,
                    melhorBssidVisivel = leitura.melhorBssidVisivel,
                    melhorRssiVisivel = leitura.melhorRssiVisivel,
                    deltaSticky = leitura.deltaSticky,
                    qtdApsVisiveis = leitura.qtdApsVisiveis,
                    latenciaMs = medicao.latenciaMs,
                    resultadoTeste = medicao.resultado,
                    redesAbertas = leitura.qtdRedesAbertas,
                    redesAbertasDetalhe = leitura.redesAbertas.paraTexto(),
                    melhorAbertaSsid = avaliada?.first?.ssid,
                    melhorAbertaBssid = avaliada?.first?.bssid,
                    melhorAbertaRssi = avaliada?.first?.rssi,
                    melhorAbertaVeredito = avaliada?.second?.veredito ?: Veredito.NAO_TESTADA,
                    veredictoOrigem = avaliada?.second?.origem ?: OrigemVeredito.NENHUM,
                    classificacao = classificacao,
                    classificacaoAlcancavel = alcancavel
                )
            )
            // Reivindicar DEPOIS de inserir, e nao antes: o balde apaga o que
            // outra sessao deixou aqui, e se o insert falhasse (disco cheio,
            // SQLiteException) o antigo ja teria sido destruido sem nada no lugar.
            // Cada ponto cai no balde da sua propria hora, entao uma caminhada que
            // atravessa a virada vira dois registros -- de proposito.
            reivindicarBalde(dataLocal, hora, andar)

            ultimaPersistida = local
            totalPersistidos++
            atualizarNotificacao(classificacao)
        }

        EstadoColeta.ultimaAmostra.value = Amostra(
            leitura = leitura,
            medicao = medicao,
            classificacao = classificacao,
            classificacaoAlcancavel = alcancavel,
            redes = leitura.redesAbertas.map { aberta ->
                val achado = vereditos.consultar(aberta.bssid, aberta.ssid)
                RedeAvaliada(aberta, achado.veredito, achado.origem)
            },
            melhorAberta = melhorAberta,
            latitude = local?.latitude,
            longitude = local?.longitude,
            precisaoM = local?.accuracy,
            persistida = andou
        )
    }

    private suspend fun garantirFaixaCarregada(dataLocal: String, hora: Int) {
        val chave = "$dataLocal|$hora"
        if (faixaCarregada == chave) return

        if (faixaCarregada != null) encerrarValidacao(MotivoFim.MUDANCA_FAIXA)
        val registros = repositorioRedes.daFaixa(idDispositivo, dataLocal, hora)
        vereditos.restaurar(registros)
        vistasConsecutivas.clear()
        EstadoColeta.alertaValidacao.value = null
        faixaCarregada = chave
        Log.d(TAG, "Historico de redes restaurado para $chave (${registros.size} registros)")
    }

    private fun atualizarVistasConsecutivas(abertas: List<RedeAberta>) {
        val atuais = abertas.map { RepositorioRedes.chaveBssid(it.bssid) }.toSet()
        vistasConsecutivas.keys.retainAll(atuais)
        atuais.forEach { chave ->
            vistasConsecutivas[chave] = (vistasConsecutivas[chave] ?: 0) + 1
        }
    }

    private fun atualizarAlertaValidacao(
        abertas: List<RedeAberta>,
        registros: List<RedeFaixa>,
        agora: Long
    ) {
        if (sessaoValidacao != null) {
            EstadoColeta.alertaValidacao.value = null
            return
        }

        val candidatas = PoliticaValidacao.candidatas(
            abertas = abertas,
            registros = registros,
            vistasConsecutivas = vistasConsecutivas,
            agora = agora,
            testadaDiretamente = vereditos::foiTestadaDiretamente
        )
        EstadoColeta.alertaValidacao.value = candidatas
            .takeIf { it.isNotEmpty() }
            ?.let(::AlertaValidacao)
    }

    private suspend fun processarAcaoValidacao(acao: AcaoValidacao) {
        when (acao) {
            AcaoValidacao.INICIAR -> iniciarValidacao()
            AcaoValidacao.ADIAR -> adiarAlerta()
            AcaoValidacao.ENCERRAR -> encerrarValidacao(MotivoFim.MANUAL)
        }
    }

    private suspend fun iniciarValidacao() {
        val alerta = EstadoColeta.alertaValidacao.value ?: return
        val redes = alerta.redes.take(PoliticaValidacao.MAXIMO_REDES)
        if (redes.isEmpty()) return

        mutexValidacao.withLock {
            if (sessaoValidacao != null) return
            val agora = System.currentTimeMillis()
            val agoraDecorrido = SystemClock.elapsedRealtime()
            val zonado = Instant.ofEpochMilli(agora).atZone(ZoneId.systemDefault())
            val dataLocal = zonado.toLocalDate().toString()
            val hora = zonado.hour
            val andar = EstadoColeta.andar.value

            redes.forEach { rede ->
                repositorioRedes.marcarTentativa(
                    idDispositivo = idDispositivo,
                    dataLocal = dataLocal,
                    hora = hora,
                    andar = andar,
                    bssid = rede.bssid,
                    estado = EstadoValidacao.AGUARDANDO,
                    agora = agora
                )
            }

            sessaoValidacao = SessaoValidacao(
                dataLocal = dataLocal,
                hora = hora,
                andar = andar,
                total = redes.size,
                pendentes = redes.toMutableList(),
                terminaEmMillis = agora + PoliticaValidacao.JANELA_TOTAL_MS,
                terminaEmDecorrido = agoraDecorrido + PoliticaValidacao.JANELA_TOTAL_MS,
                inicioAtualDecorrido = agoraDecorrido
            )
            EstadoColeta.alertaValidacao.value = null
            sugestor.focar(redes.first())
            publicarProgresso("Aguardando o Android conectar ao AP")

            jobLimiteValidacao?.cancel()
            jobLimiteValidacao = escopo.launch {
                delay(PoliticaValidacao.JANELA_TOTAL_MS)
                mutexValidacao.withLock {
                    finalizarValidacaoBloqueada(MotivoFim.TEMPO)
                }
                jobLimiteValidacao = null
            }
        }
    }

    private suspend fun adiarAlerta() {
        val alerta = EstadoColeta.alertaValidacao.value ?: return
        val agora = System.currentTimeMillis()
        val zonado = Instant.ofEpochMilli(agora).atZone(ZoneId.systemDefault())
        val dataLocal = zonado.toLocalDate().toString()
        val hora = zonado.hour
        val andar = EstadoColeta.andar.value

        alerta.redes.forEach { rede ->
            repositorioRedes.marcarTentativa(
                idDispositivo = idDispositivo,
                dataLocal = dataLocal,
                hora = hora,
                andar = andar,
                bssid = rede.bssid,
                estado = EstadoValidacao.PULADA,
                agora = agora
            )
        }
        EstadoColeta.alertaValidacao.value = null
        EstadoColeta.mensagem.value = "Tudo bem: o app pode lembrar novamente em 3 minutos."
    }

    private suspend fun avancarValidacao(
        leitura: LeituraWifi,
        medicao: Medicao,
        agora: Long,
        agoraDecorrido: Long,
        testeAbertoPersistido: Boolean
    ) {
        mutexValidacao.withLock {
            val sessao = sessaoValidacao ?: return
            if (agoraDecorrido >= sessao.terminaEmDecorrido) {
                finalizarValidacaoBloqueada(MotivoFim.TEMPO)
                return
            }

            val indiceAssociado = if (leitura.conectado && medicao.resultado != ResultadoTeste.SEM_WIFI) {
                sessao.pendentes.indexOfFirst { alvo ->
                    alvo.bssid.equals(leitura.bssid, ignoreCase = true)
                }
            } else {
                -1
            }

            if (indiceAssociado >= 0) {
                val testada = sessao.pendentes.removeAt(indiceAssociado)
                if (!testeAbertoPersistido) {
                    repositorioRedes.registrarTeste(
                        idDispositivo = idDispositivo,
                        dataLocal = sessao.dataLocal,
                        hora = sessao.hora,
                        andar = sessao.andar,
                        bssid = testada.bssid,
                        resultado = medicao.resultado,
                        latenciaMs = medicao.latenciaMs,
                        agora = agora
                    )
                    vereditos.registrar(testada.bssid, testada.ssid, medicao.resultado)
                }
                if (sessao.pendentes.isEmpty()) {
                    finalizarValidacaoBloqueada(MotivoFim.CONCLUIDA)
                    return
                }
                if (indiceAssociado == 0) {
                    sessao.inicioAtualDecorrido = agoraDecorrido
                    sugestor.focar(sessao.pendentes.first())
                }
                publicarProgresso("AP testado; seguindo a fila")
                return
            }

            if (
                agoraDecorrido - sessao.inicioAtualDecorrido >=
                PoliticaValidacao.JANELA_POR_REDE_MS
            ) {
                val semAssociacao = sessao.pendentes.removeFirst()
                repositorioRedes.marcarTentativa(
                    idDispositivo = idDispositivo,
                    dataLocal = sessao.dataLocal,
                    hora = sessao.hora,
                    andar = sessao.andar,
                    bssid = semAssociacao.bssid,
                    estado = EstadoValidacao.SEM_ASSOCIACAO,
                    agora = agora
                )
                if (sessao.pendentes.isEmpty()) {
                    finalizarValidacaoBloqueada(MotivoFim.CONCLUIDA)
                    return
                }
                sessao.inicioAtualDecorrido = agoraDecorrido
                sugestor.focar(sessao.pendentes.first())
                publicarProgresso("O AP anterior não associou; tentando o próximo")
                return
            }

            publicarProgresso("Aguardando o Android conectar ao AP")
        }
    }

    private fun publicarProgresso(mensagem: String) {
        val sessao = sessaoValidacao ?: return
        EstadoColeta.progressoValidacao.value = ProgressoValidacao(
            total = sessao.total,
            concluidas = sessao.total - sessao.pendentes.size,
            atual = sessao.pendentes.firstOrNull(),
            terminaEmMillis = sessao.terminaEmMillis,
            mensagem = mensagem
        )
    }

    private suspend fun encerrarValidacao(motivo: MotivoFim) {
        jobLimiteValidacao?.cancel()
        jobLimiteValidacao = null
        mutexValidacao.withLock { finalizarValidacaoBloqueada(motivo) }
    }

    /** Deve ser chamada com [mutexValidacao] adquirido. */
    private suspend fun finalizarValidacaoBloqueada(motivo: MotivoFim) {
        val sessao = sessaoValidacao ?: return
        val agora = System.currentTimeMillis()

        when (motivo) {
            MotivoFim.TEMPO -> {
                sessao.pendentes.firstOrNull()?.let { atual ->
                    repositorioRedes.marcarTentativa(
                        idDispositivo, sessao.dataLocal, sessao.hora, sessao.andar,
                        atual.bssid, EstadoValidacao.SEM_ASSOCIACAO, agora
                    )
                }
                sessao.pendentes.drop(1).forEach { restante ->
                    repositorioRedes.marcarTentativa(
                        idDispositivo, sessao.dataLocal, sessao.hora, sessao.andar,
                        restante.bssid, EstadoValidacao.PULADA, agora
                    )
                }
            }
            MotivoFim.MANUAL,
            MotivoFim.MUDANCA_FAIXA -> sessao.pendentes.forEach { restante ->
                repositorioRedes.marcarTentativa(
                    idDispositivo, sessao.dataLocal, sessao.hora, sessao.andar,
                    restante.bssid, EstadoValidacao.PULADA, agora
                )
            }
            MotivoFim.CONCLUIDA -> Unit
        }

        val concluidas = sessao.total - sessao.pendentes.size
        if (motivo != MotivoFim.TEMPO) {
            jobLimiteValidacao?.cancel()
            jobLimiteValidacao = null
        }
        sessaoValidacao = null
        EstadoColeta.progressoValidacao.value = null
        sugestor.liberarFoco()
        EstadoColeta.mensagem.value = when (motivo) {
            MotivoFim.CONCLUIDA ->
                "Validação encerrada: $concluidas de ${sessao.total} redes processadas."
            MotivoFim.TEMPO ->
                "Tempo limite atingido. Continue andando; as demais ficaram registradas."
            MotivoFim.MANUAL -> "Validação encerrada. Continue a coleta normalmente."
            MotivoFim.MUDANCA_FAIXA -> "A hora mudou; a fila anterior foi encerrada."
        }
    }

    private enum class MotivoFim {
        CONCLUIDA,
        TEMPO,
        MANUAL,
        MUDANCA_FAIXA
    }

    private suspend fun reivindicarBalde(dataLocal: String, hora: Int, andar: Andar) {
        val chave = "$dataLocal|$hora|${andar.name}"
        if (chave in baldesReivindicados) return
        dao.limparBaldeDeOutrasSessoes(dataLocal, hora, andar, sessaoId)
        // Marcar so DEPOIS do DELETE. Marcar antes faria uma falha de banco
        // (disco cheio, SQLiteException) deixar o balde marcado para sempre, e a
        // caminhada anterior conviveria com esta no mapa -- violando a D10 em
        // silencio, sem retentativa.
        baldesReivindicados += chave
        Log.d(TAG, "Balde $chave assumido pela sessao $sessaoId")
    }

    private fun pararColeta() {
        jobColeta?.cancel()
        jobLocalizacao?.cancel()
        jobAcoesValidacao?.cancel()
        jobLimiteValidacao?.cancel()
        jobLimiteValidacao = null
        sessaoValidacao = null
        redeObservador.cancelar()
        // Sem isso o celular do aluno continuaria entrando nessas redes sozinho
        // depois da aula.
        sugestor.limpar()
        EstadoColeta.coletando.value = false
        EstadoColeta.ultimaAmostra.value = null
        EstadoColeta.alertaValidacao.value = null
        EstadoColeta.progressoValidacao.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (::redeObservador.isInitialized) redeObservador.cancelar()
        // Rede de seguranca: se o processo morrer sem passar por pararColeta(),
        // as sugestoes ficariam ativas indefinidamente.
        if (::sugestor.isInitialized) sugestor.limpar()
        EstadoColeta.alertaValidacao.value = null
        EstadoColeta.progressoValidacao.value = null
        escopo.cancel()
        EstadoColeta.coletando.value = false
        super.onDestroy()
    }

    private fun criarCanalNotificacao() {
        val canal = NotificationChannel(
            ID_CANAL,
            getString(R.string.canal_coleta_nome),
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = getString(R.string.canal_coleta_descricao) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    private fun construirNotificacao(texto: String): Notification {
        val abrir = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, ID_CANAL)
            .setContentTitle(getString(R.string.notificacao_titulo))
            .setContentText(texto)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(abrir)
            .build()
    }

    private fun atualizarNotificacao(classificacao: Classificacao) {
        val texto = "$totalPersistidos pontos - ultimo: ${classificacao.rotulo}"
        getSystemService(NotificationManager::class.java)
            .notify(ID_NOTIFICACAO, construirNotificacao(texto))
    }

    companion object {
        private const val TAG = "ColetaService"
        private const val ID_CANAL = "coleta"
        private const val ID_NOTIFICACAO = 1

        const val ACAO_INICIAR = "br.edu.ifpb.sniffer.INICIAR"
        const val ACAO_PARAR = "br.edu.ifpb.sniffer.PARAR"

        /** Dentro da faixa de 3 a 5 s definida no CONTEXTO.md. */
        const val INTERVALO_MS = 4000L

        /**
         * 3 m, e nao 1 m: o ruido do GPS indoor (precisao de 5 a 20 m) faz a
         * coordenada "andar" sozinha e dispararia gravacoes com o aluno parado.
         */
        const val DESLOCAMENTO_MINIMO_M = 3f

        fun iniciar(contexto: Context) {
            val intent = Intent(contexto, ColetaService::class.java).setAction(ACAO_INICIAR)
            contexto.startForegroundService(intent)
        }

        fun parar(contexto: Context) {
            val intent = Intent(contexto, ColetaService::class.java).setAction(ACAO_PARAR)
            contexto.startService(intent)
        }
    }
}
