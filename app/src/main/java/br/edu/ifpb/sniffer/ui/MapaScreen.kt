package br.edu.ifpb.sniffer.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.edu.ifpb.sniffer.coleta.Amostra
import br.edu.ifpb.sniffer.coleta.AlertaValidacao
import br.edu.ifpb.sniffer.coleta.Camada
import br.edu.ifpb.sniffer.coleta.Classificador
import br.edu.ifpb.sniffer.coleta.ProgressoValidacao
import br.edu.ifpb.sniffer.coleta.RedeAberta
import br.edu.ifpb.sniffer.coleta.RedeAvaliada
import br.edu.ifpb.sniffer.dados.local.RegistroHora
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.OrigemVeredito
import br.edu.ifpb.sniffer.dados.modelo.Veredito
import br.edu.ifpb.sniffer.mapa.MapaCampus
import br.edu.ifpb.sniffer.mapa.corDe
import br.edu.ifpb.sniffer.mapa.rememberEstadoMapa
import kotlinx.coroutines.delay

/** Tempo mínimo da tela de abertura, contado do primeiro quadro desenhado. */
private const val DURACAO_MINIMA_ABERTURA = 1300L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapaScreen(vm: ColetaViewModel = viewModel()) {
    val contexto = LocalContext.current

    val coletando by vm.coletando.collectAsStateWithLifecycle()
    val amostra by vm.ultimaAmostra.collectAsStateWithLifecycle()
    val andar by vm.andar.collectAsStateWithLifecycle()
    val camada by vm.camada.collectAsStateWithLifecycle()
    val mapa by vm.mapa.collectAsStateWithLifecycle()
    val pontos by vm.pontosMapa.collectAsStateWithLifecycle()
    val posicao by vm.posicao.collectAsStateWithLifecycle()
    val contagens by vm.contagemPorAndar.collectAsStateWithLifecycle()
    val historico by vm.historico.collectAsStateWithLifecycle()
    val faixa by vm.faixaSelecionada.collectAsStateWithLifecycle()
    val total by vm.totalPontos.collectAsStateWithLifecycle()
    val nomeSalvo by vm.idAlunoSalvo.collectAsStateWithLifecycle()
    val mensagem by vm.mensagem.collectAsStateWithLifecycle()
    val alertaValidacao by vm.alertaValidacao.collectAsStateWithLifecycle()
    val progressoValidacao by vm.progressoValidacao.collectAsStateWithLifecycle()

    val estadoMapa = rememberEstadoMapa()
    val snackbar = remember { SnackbarHostState() }
    var painelAberto by remember { mutableStateOf(false) }
    var historicoAberto by remember { mutableStateOf(false) }
    var dialogoExportar by remember { mutableStateOf(false) }

    // A abertura sai quando o mapa termina de carregar, mas nunca antes de
    // DURACAO_MINIMA_ABERTURA: em aparelho rapido o parser volta em poucos
    // quadros e a marca apareceria como um susto branco.
    var aberturaVisivel by remember { mutableStateOf(true) }

    // O marco e o PRIMEIRO QUADRO DESENHADO, nao a composicao. A composicao
    // acontece atras do splash do sistema (Android 12+), que so se retira depois
    // do primeiro quadro -- contar dali gastaria o tempo minimo escondido, e a
    // marca escrita passaria como um piscar.
    var instanteVisivel by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) {
        withFrameMillis { }
        instanteVisivel = System.currentTimeMillis()
    }

    LaunchedEffect(mapa, instanteVisivel) {
        val marco = instanteVisivel ?: return@LaunchedEffect
        if (mapa == null) return@LaunchedEffect
        val restante = DURACAO_MINIMA_ABERTURA - (System.currentTimeMillis() - marco)
        if (restante > 0) delay(restante)
        aberturaVisivel = false
    }

    LaunchedEffect(mensagem) {
        mensagem?.let {
            snackbar.showSnackbar(it)
            vm.mensagemMostrada()
        }
    }

    val permissoes = rememberEstadoPermissoes()

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { espaco ->
        Box(Modifier.fillMaxSize()) {

            MapaCampus(
                dados = mapa,
                pontos = pontos,
                posicao = posicao,
                coletando = coletando,
                estado = estadoMapa,
                camada = camada,
                modifier = Modifier.fillMaxSize()
            )

            // --- Topo: visor compacto + exportar ---
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(4f)
                    .padding(top = espaco.calculateTopPadding())
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChipVisor(
                        amostra = amostra,
                        coletando = coletando,
                        expandido = painelAberto,
                        modifier = Modifier.weight(1f),
                        onClique = { painelAberto = !painelAberto }
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledTonalIconButton(
                        onClick = { dialogoExportar = true },
                        enabled = total > 0 && !coletando
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = "Exportar CSV")
                    }
                }

                AnimatedVisibility(visible = painelAberto) {
                    PainelDetalhes(
                        amostra = amostra,
                        total = total,
                        faixa = faixa,
                        onLimparFiltro = { vm.selecionarFaixa(null) },
                        onLimparTudo = { vm.limpar() }
                    )
                }

                when {
                    progressoValidacao != null -> CartaoProgressoValidacao(
                        progresso = progressoValidacao!!,
                        onAbrirWifi = {
                            runCatching {
                                contexto.startActivity(Intent(Settings.Panel.ACTION_WIFI))
                            }.onFailure {
                                vm.informar("Não foi possível abrir o painel de Wi-Fi.")
                            }
                        },
                        onEncerrar = vm::encerrarValidacao
                    )
                    alertaValidacao != null -> CartaoAlertaValidacao(
                        alerta = alertaValidacao!!,
                        onIniciar = vm::iniciarValidacao,
                        onAdiar = vm::adiarValidacao
                    )
                }

                if (!permissoes.liberado) {
                    Spacer(Modifier.height(6.dp))
                    AvisoBloqueio(permissoes)
                }
            }

            // --- Esquerda: bandeiras de pavimento ---
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .zIndex(1f)
                    .padding(start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Andar.entries.forEach { opcao ->
                    BandeiraAndar(
                        andar = opcao,
                        selecionado = opcao == andar,
                        total = contagens[opcao] ?: 0,
                        onClique = { vm.definirAndar(opcao) }
                    )
                }
            }

            // --- Direita: historico e zoom ---
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .zIndex(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SmallFloatingActionButton(
                    onClick = { vm.alternarCamada() },
                    containerColor = if (camada == Camada.ALCANCAVEL) {
                        Color(0xFF2F9E41)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Icon(
                        Icons.Filled.Layers,
                        contentDescription = "Alternar camada: ${camada.rotulo}",
                        tint = if (camada == Camada.ALCANCAVEL) Color.White else LocalContentColor.current
                    )
                }
                SmallFloatingActionButton(onClick = { historicoAberto = true }) {
                    Icon(Icons.Filled.History, contentDescription = "Historico por hora")
                }
                SmallFloatingActionButton(onClick = { estadoMapa.aproximar() }) {
                    Icon(Icons.Filled.Add, contentDescription = "Aproximar")
                }
                SmallFloatingActionButton(onClick = { estadoMapa.afastar() }) {
                    Icon(Icons.Filled.Remove, contentDescription = "Afastar")
                }
                SmallFloatingActionButton(onClick = { estadoMapa.recentrar() }) {
                    Icon(Icons.Filled.CenterFocusStrong, contentDescription = "Recentrar")
                }
            }

            // --- Base: iniciar / parar ---
            Button(
                onClick = {
                    // Bloqueado: o toque leva a resolver o impedimento, nao a uma
                    // coleta que nao gravaria nada.
                    if (!permissoes.liberado) permissoes.resolver()
                    else vm.alternarColeta(contexto)
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = espaco.calculateBottomPadding() + 22.dp)
                    .height(62.dp)
                    .width(220.dp),
                shape = RoundedCornerShape(31.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (coletando) Color(0xFFC62828) else Color(0xFF2E7D32)
                )
            ) {
                Text(
                    text = if (coletando) "PARAR" else "INICIAR",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            AnimatedVisibility(
                visible = aberturaVisivel,
                modifier = Modifier.zIndex(10f),
                exit = fadeOut(animationSpec = tween(durationMillis = 420)),
            ) {
                TelaAbertura()
            }
        }
    }

    if (historicoAberto) {
        ModalBottomSheet(
            onDismissRequest = { historicoAberto = false },
            sheetState = rememberModalBottomSheetState()
        ) {
            FolhaHistorico(
                historico = historico,
                faixaSelecionada = faixa,
                onSelecionar = { vm.selecionarFaixa(it); historicoAberto = false }
            )
        }
    }

    if (dialogoExportar) {
        DialogoExportar(
            nomeInicial = nomeSalvo,
            totalPontos = total,
            onConfirmar = { nome ->
                dialogoExportar = false
                vm.exportar(contexto, nome)
            },
            onCancelar = { dialogoExportar = false }
        )
    }
}

@Composable
private fun CartaoAlertaValidacao(
    alerta: AlertaValidacao,
    onIniciar: () -> Unit,
    onAdiar: () -> Unit
) {
    Surface(
        color = Color(0xFFFFF8E1),
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 5.dp,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
            Text(
                "Redes abertas fortes por validar",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF6D4C00)
            )
            Text(
                "${alerta.redes.size} AP(s) apareceram em leituras seguidas. " +
                    "Quer parar por no máximo 1 minuto? O Android decide a conexão; " +
                    "o app orienta e acompanha a fila.",
                fontSize = 12.sp,
                color = Color(0xFF5D4037)
            )
            Text(
                alerta.redes.joinToString("  •  ") { it.ssid },
                maxLines = 2,
                fontSize = 11.sp,
                color = Color(0xFF795548),
                fontFamily = FontFamily.Monospace
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onAdiar) { Text("Agora não") }
                Spacer(Modifier.width(4.dp))
                Button(onClick = onIniciar) { Text("Validar por ate 1 min") }
            }
        }
    }
}

@Composable
private fun CartaoProgressoValidacao(
    progresso: ProgressoValidacao,
    onAbrirWifi: () -> Unit,
    onEncerrar: () -> Unit
) {
    var agora by remember(progresso.terminaEmMillis) {
        mutableStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(progresso.terminaEmMillis) {
        while (agora < progresso.terminaEmMillis) {
            delay(1_000)
            agora = System.currentTimeMillis()
        }
    }
    val segundos = ((progresso.terminaEmMillis - agora).coerceAtLeast(0L) + 999L) / 1_000L
    val fracao = if (progresso.total == 0) 0f else progresso.concluidas.toFloat() / progresso.total

    Surface(
        color = Color(0xFFE8F2FF),
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 5.dp,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Validando redes",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0D47A1),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${progresso.concluidas}/${progresso.total}  •  ${segundos}s",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF0D47A1)
                )
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { fracao },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Text(
                progresso.atual?.let { "Agora: ${it.ssid} (${it.rssi} dBm)" }
                    ?: "Finalizando a fila...",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(progresso.mensagem, fontSize = 11.sp, color = Color(0xFF455A64))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onAbrirWifi) { Text("Abrir Wi-Fi") }
                TextButton(onClick = onEncerrar) { Text("Encerrar") }
            }
        }
    }
}

/**
 * Explica o impedimento e leva ao lugar exato que o resolve.
 *
 * As tres mensagens sao distintas de proposito: "conceda a permissao" nao ajuda
 * quem ja negou de vez (o Android nao mostra mais o dialogo) nem quem esta com a
 * Localizacao do aparelho desligada. Errar o texto aqui trava uma turma inteira.
 */
@Composable
private fun AvisoBloqueio(permissoes: EstadoPermissoes) {
    val (titulo, explicacao, acao) = when (permissoes.bloqueio) {
        Bloqueio.PERMISSAO_PENDENTE -> Triple(
            "Permissao de localizacao",
            "Escolha \"Preciso\" quando o Android perguntar. Com \"Aproximado\" " +
                "o sistema nao entrega nem o GPS nem o sinal do Wi-Fi.",
            "Conceder"
        )
        Bloqueio.PERMISSAO_NEGADA -> Triple(
            "Permissao negada",
            "O Android nao vai mais mostrar o pedido. Abra as configuracoes do " +
                "app e ative Permissoes > Localizacao > Preciso.",
            "Abrir configuracoes"
        )
        Bloqueio.GPS_DESLIGADO -> Triple(
            "Localizacao desligada",
            "A permissao esta ok, mas a Localizacao do aparelho esta desligada. " +
                "Nenhum ponto sera gravado ate ativar.",
            "Ativar"
        )
        Bloqueio.NENHUM -> return
    }

    Surface(
        color = Color(0xFFFFE0B2),
        shape = RoundedCornerShape(10.dp),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(titulo, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFBF360C))
            Spacer(Modifier.height(2.dp))
            Text(explicacao, fontSize = 12.sp, color = Color(0xFF5D4037))
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = permissoes.resolver,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100))
            ) { Text(acao, fontSize = 13.sp) }
        }
    }
}

/** Botao-bandeira de pavimento. Enquanto estiver aceso, os pontos vao para ele. */
@Composable
private fun BandeiraAndar(
    andar: Andar,
    selecionado: Boolean,
    total: Int,
    onClique: () -> Unit
) {
    val fundo = if (selecionado) Color(0xFF0D47A1) else Color.White.copy(alpha = 0.92f)
    val texto = if (selecionado) Color.White else Color(0xFF37474F)

    Surface(
        color = fundo,
        shape = RoundedCornerShape(10.dp),
        shadowElevation = 3.dp,
        modifier = Modifier
            .size(width = 46.dp, height = 42.dp)
            .border(
                width = if (selecionado) 0.dp else 1.dp,
                color = Color(0xFFB0BEC5),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClique)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(andar.sigla, color = texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(
                text = if (total > 0) "$total" else "-",
                color = texto.copy(alpha = 0.75f),
                fontSize = 9.sp
            )
        }
    }
}

/** Faixa fina com o essencial: sinal, latencia e a cor do momento. */
@Composable
private fun ChipVisor(
    amostra: Amostra?,
    coletando: Boolean,
    expandido: Boolean,
    modifier: Modifier = Modifier,
    onClique: () -> Unit
) {
    Surface(
        color = Color.White.copy(alpha = 0.93f),
        shape = RoundedCornerShape(10.dp),
        shadowElevation = 3.dp,
        modifier = modifier.clickable(onClick = onClique)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (amostra == null) {
                Text(
                    text = if (coletando) "Medindo..." else "Toque em INICIAR",
                    fontSize = 13.sp,
                    color = Color(0xFF546E7A),
                    modifier = Modifier.weight(1f)
                )
            } else {
                Text(
                    text = amostra.leitura.rssi?.let { "$it dBm" } ?: "sem Wi-Fi",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                )
                Text("  |  ", fontSize = 13.sp, color = Color(0xFFB0BEC5))
                Text(
                    text = amostra.medicao.latenciaMs?.let { "$it ms" } ?: "--",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(13.dp)
                        .clip(CircleShape)
                        .background(corDe(amostra.classificacao))
                )
                Spacer(Modifier.width(6.dp))
            }
            Icon(
                imageVector = if (expandido) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = "Detalhes",
                tint = Color(0xFF607D8B)
            )
        }
    }
}

@Composable
private fun PainelDetalhes(
    amostra: Amostra?,
    total: Int,
    faixa: FaixaHoraria?,
    onLimparFiltro: () -> Unit,
    onLimparTudo: () -> Unit
) {
    Surface(
        color = Color.White.copy(alpha = 0.95f),
        shape = RoundedCornerShape(10.dp),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Column(
            Modifier
                .heightLimitada()
                .padding(12.dp)
        ) {
            if (amostra != null) {
                val leitura = amostra.leitura
                Linha("Qualidade", amostra.classificacao.rotulo)
                Linha("Teste ativo", amostra.medicao.resultado.rotulo)
                Linha("Rede", leitura.ssid ?: "-")
                Linha("AP conectado", leitura.bssid ?: "-")
                Linha(
                    "Canal",
                    leitura.canal?.let { "$it (${leitura.frequenciaMhz} MHz)" } ?: "-"
                )
                Linha("APs visiveis", leitura.qtdApsVisiveis.toString())
                Linha("Delta sticky", leitura.deltaSticky?.let { "$it dB" } ?: "-")

                val delta = leitura.deltaSticky
                if (delta != null && delta > Classificador.LIMIAR_STICKY_DB) {
                    Text(
                        "Sticky client: ha um AP $delta dB melhor aqui, mas o celular nao trocou.",
                        fontSize = 11.sp,
                        color = Color(0xFFE65100)
                    )
                }

                if (amostra.redes.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Text(
                        "Redes abertas aqui (${amostra.redes.size})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF546E7A)
                    )
                    amostra.redes.forEach { avaliada -> ItemRede(avaliada, amostra.melhorAberta) }
                }

                HorizontalDivider(Modifier.padding(vertical = 6.dp))

                Linha("Precisao do GPS", amostra.precisaoM?.let { "%.0f m".format(it) } ?: "-")
                if ((amostra.precisaoM ?: 0f) > 20f) {
                    Text(
                        "GPS impreciso: este ponto pode cair fora do lugar no mapa.",
                        fontSize = 11.sp,
                        color = Color(0xFFE65100)
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
            }

            Linha("Pontos no aparelho", total.toString())

            if (faixa != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Mostrando so ${faixaLegivel(faixa.hora)}",
                        fontSize = 12.sp,
                        color = Color(0xFF0D47A1),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onLimparFiltro) { Text("Ver tudo") }
                }
            }

            TextButton(onClick = onLimparTudo, enabled = total > 0) {
                Text("Limpar banco local", color = Color(0xFFC62828))
            }
        }
    }
}

@Composable
private fun FolhaHistorico(
    historico: List<RegistroHora>,
    faixaSelecionada: FaixaHoraria?,
    onSelecionar: (FaixaHoraria?) -> Unit
) {
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Text("Historico por faixa horaria", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(
            "Dentro de cada faixa e pavimento, apenas a caminhada mais recente fica salva.",
            fontSize = 12.sp,
            color = Color(0xFF607D8B)
        )
        Spacer(Modifier.height(10.dp))

        TextButton(
            onClick = { onSelecionar(null) },
            enabled = faixaSelecionada != null
        ) { Text("Mostrar tudo acumulado") }

        if (historico.isEmpty()) {
            Text(
                "Nenhuma coleta registrada ainda.",
                fontSize = 13.sp,
                color = Color(0xFF78909C),
                modifier = Modifier.padding(vertical = 16.dp)
            )
            return@Column
        }

        LazyColumn(Modifier.height(340.dp)) {
            items(historico) { registro ->
                val selecionado = faixaSelecionada?.dataLocal == registro.dataLocal &&
                    faixaSelecionada.hora == registro.hora
                Surface(
                    color = if (selecionado) Color(0xFFE3F2FD) else Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clickable {
                            onSelecionar(FaixaHoraria(registro.dataLocal, registro.hora))
                        }
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                faixaLegivel(registro.hora),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                registro.andar.rotulo,
                                fontSize = 12.sp,
                                color = Color(0xFF0D47A1)
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${registro.total} pts",
                                fontSize = 12.sp,
                                color = Color(0xFF607D8B)
                            )
                        }
                        Text(
                            dataLegivel(registro.dataLocal),
                            fontSize = 11.sp,
                            color = Color(0xFF90A4AE)
                        )
                        Spacer(Modifier.height(5.dp))
                        BarraQualidade(registro)
                    }
                }
            }
        }
    }
}

/** Proporcao das cores daquela caminhada, em barra unica. */
@Composable
private fun BarraQualidade(registro: RegistroHora) {
    val total = registro.total.coerceAtLeast(1)
    Row(
        Modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(4.dp))
    ) {
        listOf(
            registro.verdes to Color(0xFF2E7D32),
            registro.amarelos to Color(0xFFF9A825),
            registro.vermelhos to Color(0xFFC62828),
            registro.cinzas to Color(0xFF546E7A)
        ).forEach { (quantidade, cor) ->
            if (quantidade > 0) {
                Box(
                    Modifier
                        .weight(quantidade.toFloat() / total)
                        .fillMaxSize()
                        .background(cor)
                )
            }
        }
    }
}

@Composable
private fun DialogoExportar(
    nomeInicial: String,
    totalPontos: Int,
    onConfirmar: (String) -> Unit,
    onCancelar: () -> Unit
) {
    var texto by remember { mutableStateOf(nomeInicial) }
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Exportar CSV") },
        text = {
            Column {
                Text(
                    "$totalPontos pontos serao exportados para a pasta Downloads. " +
                        "Seu nome vai em todas as linhas e permite filtrar por aluno no dashboard.",
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it.take(80) },
                    label = { Text("Nome ou matricula") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirmar(texto.trim()) }, enabled = texto.isNotBlank()) {
                Text("Exportar")
            }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } }
    )
}

/**
 * Uma rede aberta na lista viva. O veredito diz o que se sabe dela; a origem
 * distingue "medido neste AP" de "presumido pela rede".
 */
@Composable
private fun ItemRede(avaliada: RedeAvaliada, melhor: RedeAberta?) {
    val (estado, cor) = when (avaliada.veredito) {
        Veredito.OK -> "tem internet" to Color(0xFF2E7D32)
        Veredito.SEM_INTERNET -> "sem internet" to Color(0xFFC62828)
        Veredito.NAO_TESTADA -> "não testada" to Color(0xFF90A4AE)
    }
    val texto = when (avaliada.origem) {
        OrigemVeredito.BSSID -> estado
        OrigemVeredito.SSID -> "$estado (presumida)"
        OrigemVeredito.NENHUM -> estado
    }
    val ehMelhor = melhor != null && melhor.bssid == avaliada.rede.bssid

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = (if (ehMelhor) "★ " else "") + avaliada.rede.ssid,
            fontSize = 11.sp,
            fontWeight = if (ehMelhor) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "${avaliada.rede.rssi} dBm",
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = Color(0xFF546E7A)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = texto,
            fontSize = 11.sp,
            color = cor
        )
    }
}

@Composable
private fun Linha(rotulo: String, valor: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(rotulo, fontSize = 12.sp, color = Color(0xFF546E7A))
        Text(
            valor,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun Modifier.heightLimitada(): Modifier = this.then(
    Modifier.verticalScroll(rememberScrollState())
)

private fun faixaLegivel(hora: Int): String =
    "%02dh-%02dh".format(hora, (hora + 1) % 24)

private fun dataLegivel(dataLocal: String): String = runCatching {
    val (ano, mes, dia) = dataLocal.split("-")
    "$dia/$mes/$ano"
}.getOrDefault(dataLocal)
