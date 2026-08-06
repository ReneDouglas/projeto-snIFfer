package br.edu.ifpb.sniffer.dados.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import br.edu.ifpb.sniffer.dados.modelo.Andar
import kotlinx.coroutines.flow.Flow

/** Quantos pontos ja existem em cada pavimento. Vai no badge dos botoes-bandeira. */
data class ContagemAndar(val andar: Andar, val total: Int)

/**
 * Um balde temporal: a caminhada que sobreviveu numa faixa (data, hora, andar).
 * E a unidade do historico que o aluno ve.
 */
data class RegistroHora(
    val dataLocal: String,
    val hora: Int,
    val andar: Andar,
    val total: Int,
    val inicioMillis: Long,
    val fimMillis: Long,
    val verdes: Int,
    val amarelos: Int,
    val vermelhos: Int,
    val cinzas: Int
)

@Dao
interface PontoColetaDao {

    @Insert
    suspend fun inserir(ponto: PontoColeta): Long

    @Query("SELECT * FROM pontos ORDER BY timestampMillis ASC")
    suspend fun todos(): List<PontoColeta>

    @Query("SELECT COUNT(*) FROM pontos")
    fun total(): Flow<Int>

    /**
     * Aplica a regra "so o ultimo registro de cada faixa fica salvo": ao entrar
     * num balde, a sessao corrente apaga o que qualquer sessao anterior deixou
     * ali. E destrutivo por decisao de projeto.
     */
    @Query(
        "DELETE FROM pontos WHERE dataLocal = :dataLocal AND hora = :hora " +
            "AND andar = :andar AND sessaoId <> :sessaoId"
    )
    suspend fun limparBaldeDeOutrasSessoes(
        dataLocal: String,
        hora: Int,
        andar: Andar,
        sessaoId: Long
    )

    /**
     * Pintura acumulada do pavimento, somando todas as faixas horarias que
     * sobreviveram. ORDER BY id garante que o ponto mais recente seja desenhado
     * por ultimo -- e o que faz "ultima passagem vence" funcionar.
     */
    @Query(
        "SELECT sessaoId, latitude, longitude, classificacao, classificacaoAlcancavel FROM pontos " +
            "WHERE andar = :andar ORDER BY id ASC"
    )
    fun paraMapa(andar: Andar): Flow<List<PontoMapa>>

    /** Pintura de uma unica faixa horaria, quando o aluno filtra pelo historico. */
    @Query(
        "SELECT sessaoId, latitude, longitude, classificacao, classificacaoAlcancavel FROM pontos " +
            "WHERE andar = :andar AND dataLocal = :dataLocal AND hora = :hora ORDER BY id ASC"
    )
    fun paraMapaDaFaixa(andar: Andar, dataLocal: String, hora: Int): Flow<List<PontoMapa>>

    @Query("SELECT andar, COUNT(*) AS total FROM pontos GROUP BY andar")
    fun contagemPorAndar(): Flow<List<ContagemAndar>>

    @Query(
        "SELECT dataLocal, hora, andar, COUNT(*) AS total, " +
            "MIN(timestampMillis) AS inicioMillis, MAX(timestampMillis) AS fimMillis, " +
            "SUM(CASE WHEN classificacao = 'VERDE' THEN 1 ELSE 0 END) AS verdes, " +
            "SUM(CASE WHEN classificacao = 'AMARELO' THEN 1 ELSE 0 END) AS amarelos, " +
            "SUM(CASE WHEN classificacao = 'VERMELHO' THEN 1 ELSE 0 END) AS vermelhos, " +
            "SUM(CASE WHEN classificacao = 'CINZA' THEN 1 ELSE 0 END) AS cinzas " +
            "FROM pontos GROUP BY dataLocal, hora, andar " +
            "ORDER BY dataLocal DESC, hora DESC, andar ASC"
    )
    fun historico(): Flow<List<RegistroHora>>

    @Query("UPDATE pontos SET exportado = 1")
    suspend fun marcarTodosExportados()

    @Query("DELETE FROM pontos")
    suspend fun limpar()
}
