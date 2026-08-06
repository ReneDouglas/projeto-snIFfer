package br.edu.ifpb.sniffer.dados.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "sniffer_prefs")

/** Identidade do coletor: quem coletou e com qual aparelho. */
class PreferenciasRepositorio(contexto: Context) {

    private val ds = contexto.applicationContext.dataStore

    val idAluno: Flow<String> = ds.data.map { it[CHAVE_ID_ALUNO].orEmpty() }

    suspend fun definirIdAluno(valor: String) {
        ds.edit { it[CHAVE_ID_ALUNO] = valor.trim() }
    }

    /**
     * UUID estavel gerado no primeiro uso. Desempata alunos homonimos e permite
     * rastrear de qual aparelho veio uma medicao esquisita -- modelos diferentes
     * calibram o RSSI de formas diferentes.
     */
    suspend fun obterIdDispositivo(): String {
        val existente = ds.data.first()[CHAVE_ID_DISPOSITIVO]
        if (existente != null) return existente
        val novo = UUID.randomUUID().toString()
        ds.edit { it[CHAVE_ID_DISPOSITIVO] = novo }
        return novo
    }

    private companion object {
        val CHAVE_ID_ALUNO = stringPreferencesKey("id_aluno")
        val CHAVE_ID_DISPOSITIVO = stringPreferencesKey("id_dispositivo")
    }
}
