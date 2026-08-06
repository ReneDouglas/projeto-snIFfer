package br.edu.ifpb.sniffer.ui

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** O que esta impedindo a coleta agora. */
enum class Bloqueio {
    NENHUM,

    /** Ainda nao concedeu (ou escolheu "Aproximada" em vez de "Precisa"). */
    PERMISSAO_PENDENTE,

    /**
     * Negou vezes suficientes para o Android parar de exibir o dialogo. Insistir
     * em pedir nao faz mais nada -- so as configuracoes do app resolvem.
     */
    PERMISSAO_NEGADA,

    /** Permissao ok, mas a Localizacao do aparelho esta desligada. */
    GPS_DESLIGADO
}

class EstadoPermissoes(
    val bloqueio: Bloqueio,
    /** Executa a acao certa para o bloqueio atual. */
    val resolver: () -> Unit
) {
    val liberado: Boolean get() = bloqueio == Bloqueio.NENHUM
}

/**
 * Vigia as duas coisas que travam a coleta e sabe como destravar cada uma.
 *
 * Reavalia em ON_RESUME (o aluno volta das configuracoes) e tambem ouve
 * PROVIDERS_CHANGED, porque desligar a Localizacao pela aba de atalhos nao pausa
 * a Activity -- sem o receiver o app nao perceberia.
 */
@Composable
fun rememberEstadoPermissoes(): EstadoPermissoes {
    val contexto = LocalContext.current
    val activity = remember(contexto) { contexto.encontrarActivity() }

    var concedidas by remember { mutableStateOf(temPermissoesObrigatorias(contexto)) }
    var gpsLigado by remember { mutableStateOf(localizacaoDoSistemaLigada(contexto)) }
    var negadaDeVez by remember { mutableStateOf(false) }

    val pedido = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        concedidas = temPermissoesObrigatorias(contexto)
        negadaDeVez = !concedidas && activity != null && semDialogoRestante(activity)
    }

    LaunchedEffect(Unit) {
        if (!concedidas) pedido.launch(permissoesSolicitadas())
    }

    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME) {
                concedidas = temPermissoesObrigatorias(contexto)
                gpsLigado = localizacaoDoSistemaLigada(contexto)
                if (concedidas) negadaDeVez = false
            }
        }
        ciclo.lifecycle.addObserver(observador)
        onDispose { ciclo.lifecycle.removeObserver(observador) }
    }

    DisposableEffect(contexto) {
        val receptor = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                gpsLigado = localizacaoDoSistemaLigada(contexto)
            }
        }
        ContextCompat.registerReceiver(
            contexto,
            receptor,
            IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { runCatching { contexto.unregisterReceiver(receptor) } }
    }

    val bloqueio = when {
        !concedidas && negadaDeVez -> Bloqueio.PERMISSAO_NEGADA
        !concedidas -> Bloqueio.PERMISSAO_PENDENTE
        !gpsLigado -> Bloqueio.GPS_DESLIGADO
        else -> Bloqueio.NENHUM
    }

    return remember(bloqueio, activity) {
        EstadoPermissoes(bloqueio) {
            when (bloqueio) {
                Bloqueio.PERMISSAO_PENDENTE -> pedido.launch(permissoesSolicitadas())
                Bloqueio.PERMISSAO_NEGADA -> abrir(contexto, intentConfiguracoesDoApp(contexto))
                Bloqueio.GPS_DESLIGADO ->
                    abrir(contexto, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                Bloqueio.NENHUM -> Unit
            }
        }
    }
}

/** Sem estas, o Android nao entrega GPS nem RSSI. A coleta fica bloqueada. */
fun permissoesObrigatorias(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.NEARBY_WIFI_DEVICES)
    }
}.toTypedArray()

/** POST_NOTIFICATIONS entra no pedido, mas negar so esconde a notificacao. */
fun permissoesSolicitadas(): Array<String> = buildList {
    addAll(permissoesObrigatorias())
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
}.toTypedArray()

fun temPermissoesObrigatorias(contexto: Context): Boolean =
    permissoesObrigatorias().all {
        ContextCompat.checkSelfPermission(contexto, it) == PackageManager.PERMISSION_GRANTED
    }

/**
 * O interruptor do sistema (aba de atalhos / Config -> Localizacao). Permissao
 * concedida com este desligado nao entrega fix nenhum -- e a falha silenciosa
 * que deixaria o aluno olhando "Aguardando GPS" para sempre.
 */
fun localizacaoDoSistemaLigada(contexto: Context): Boolean {
    val gerente = contexto.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    return gerente?.isLocationEnabled == true
}

/**
 * Quando toda permissao negada ja perdeu o direito ao dialogo, o pedido vira
 * no-op. E o caso em que insistir no botao nao produz nada visivel.
 */
private fun semDialogoRestante(activity: Activity): Boolean {
    val negadas = permissoesObrigatorias().filter {
        ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
    }
    return negadas.isNotEmpty() &&
        negadas.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
}

private fun intentConfiguracoesDoApp(contexto: Context) = Intent(
    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    Uri.fromParts("package", contexto.packageName, null)
)

private fun abrir(contexto: Context, intent: Intent) {
    val alvo = if (contexto.encontrarActivity() == null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } else {
        intent
    }
    runCatching { contexto.startActivity(alvo) }
}

private fun Context.encontrarActivity(): Activity? {
    var atual: Context = this
    while (atual is ContextWrapper) {
        if (atual is Activity) return atual
        atual = atual.baseContext
    }
    return null
}
