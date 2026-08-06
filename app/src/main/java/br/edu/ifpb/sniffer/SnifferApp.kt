package br.edu.ifpb.sniffer

import android.app.Application
import br.edu.ifpb.sniffer.coleta.SugestorRedes
import br.edu.ifpb.sniffer.dados.local.SnifferDatabase
import br.edu.ifpb.sniffer.dados.prefs.PreferenciasRepositorio

/**
 * Container de dependencias feito a mao. O projeto e pequeno o bastante para
 * dispensar Hilt, e o aluno consegue seguir de onde vem cada objeto.
 */
class SnifferApp : Application() {
    val banco: SnifferDatabase by lazy { SnifferDatabase.obter(this) }
    val preferencias: PreferenciasRepositorio by lazy { PreferenciasRepositorio(this) }

    override fun onCreate() {
        super.onCreate()
        // Se o processo morreu no meio de uma coleta, o onDestroy do servico nao
        // rodou e as sugestoes de rede ficaram registradas no sistema -- elas
        // sobrevivem a reboot. Limpar no arranque e a unica defesa que cobre esse
        // caminho.
        SugestorRedes.limparResiduos(this)
    }
}
