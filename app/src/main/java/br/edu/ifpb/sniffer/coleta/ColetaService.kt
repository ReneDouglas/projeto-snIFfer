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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import br.edu.ifpb.sniffer.R
import br.edu.ifpb.sniffer.SnifferApp
import br.edu.ifpb.sniffer.dados.local.PontoColeta
import br.edu.ifpb.sniffer.dados.local.PontoColetaDao
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.Classificacao
import br.edu.ifpb.sniffer.dados.modelo.OrigemVeredito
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

    @Volatile private var ultimaLocalizacao: Location? = null
    private var ultimaPersistida: Location? = null
    private var totalPersistidos = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as SnifferApp
        dao = app.banco.pontoColetaDao()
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
        // Vereditos valem por sessao: a rede pode ter caido desde a caminhada
        // anterior, e herdar isso mentiria sobre o estado atual.
        vereditos.limpar()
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
    }

    private suspend fun amostrar() {
        val leitura = wifiFonte.ler(redeObservador.info.value)

        // Sugere ao sistema as abertas ouvidas: e o que faz o celular circular
        // entre elas sozinho e render vereditos novos sem toque do aluno.
        sugestor.atualizar(leitura.redesAbertas)

        val redeWifi = if (leitura.conectado) redeObservador.rede.value else null
        val medicao = teste.medir(redeWifi)

        // Cada teste feito com o celular associado alimenta o cache. E daqui que
        // sai o veredito por BSSID de graca, sem nenhuma associacao forcada.
        if (leitura.conectado) {
            vereditos.registrar(leitura.bssid, leitura.ssid, medicao.resultado)
        }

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
            val agora = System.currentTimeMillis()
            val zonado = Instant.ofEpochMilli(agora).atZone(ZoneId.systemDefault())
            val dataLocal = zonado.toLocalDate().toString()
            val hora = zonado.hour
            val andar = EstadoColeta.andar.value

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
        redeObservador.cancelar()
        // Sem isso o celular do aluno continuaria entrando nessas redes sozinho
        // depois da aula.
        sugestor.limpar()
        EstadoColeta.coletando.value = false
        EstadoColeta.ultimaAmostra.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (::redeObservador.isInitialized) redeObservador.cancelar()
        // Rede de seguranca: se o processo morrer sem passar por pararColeta(),
        // as sugestoes ficariam ativas indefinidamente.
        if (::sugestor.isInitialized) sugestor.limpar()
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
