package br.edu.ifpb.sniffer.dados.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [PontoColeta::class, RedeFaixa::class], version = 4, exportSchema = true)
@TypeConverters(Conversores::class)
abstract class SnifferDatabase : RoomDatabase() {

    abstract fun pontoColetaDao(): PontoColetaDao
    abstract fun redeFaixaDao(): RedeFaixaDao

    companion object {
        @Volatile private var instancia: SnifferDatabase? = null

        /**
         * v2 -> v3: as oito colunas da camada "alcancavel".
         *
         * Migracao de verdade, e nao fallbackToDestructiveMigration: ja existe
         * APK 0.2.0 em campo com o schema v2, e alunos podem ter uma aula inteira
         * coletada e ainda nao exportada. Recriar a tabela apagaria isso em
         * silencio, sem nem um aviso na tela.
         *
         * Os DEFAULT existem para as linhas antigas, que nao tem como saber o que
         * era alcancavel: ficam com NAO_TESTADA / NENHUM / CINZA, que e a leitura
         * honesta de "nao foi medido".
         */
        val MIGRACAO_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE pontos ADD COLUMN redesAbertas INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE pontos ADD COLUMN redesAbertasDetalhe TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE pontos ADD COLUMN melhorAbertaSsid TEXT")
                db.execSQL("ALTER TABLE pontos ADD COLUMN melhorAbertaBssid TEXT")
                db.execSQL("ALTER TABLE pontos ADD COLUMN melhorAbertaRssi INTEGER")
                db.execSQL(
                    "ALTER TABLE pontos ADD COLUMN melhorAbertaVeredito TEXT NOT NULL " +
                        "DEFAULT 'NAO_TESTADA'"
                )
                db.execSQL(
                    "ALTER TABLE pontos ADD COLUMN veredictoOrigem TEXT NOT NULL DEFAULT 'NENHUM'"
                )
                // NULL, e nao 'CINZA': linhas antigas nao foram medidas nessa
                // camada, e CINZA significa "nenhuma rede aberta audivel" -- uma
                // afirmacao. Exportadas com CINZA, elas pintariam zona sem
                // cobertura em cima de dado que ninguem coletou. Nulo vira celula
                // vazia no CSV, e o dashboard ja exclui essas linhas da camada.
                db.execSQL("ALTER TABLE pontos ADD COLUMN classificacaoAlcancavel TEXT")
            }
        }

        /** v3 -> v4: historico horario de redes, sem alterar os pontos existentes. */
        val MIGRACAO_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS redes_faixa (" +
                        "idDispositivo TEXT NOT NULL, dataLocal TEXT NOT NULL, hora INTEGER NOT NULL, " +
                        "andar TEXT NOT NULL, bssid TEXT NOT NULL, ssid TEXT NOT NULL, " +
                        "ultimaSessaoId INTEGER NOT NULL, primeiraObservacaoMillis INTEGER NOT NULL, " +
                        "ultimaObservacaoMillis INTEGER NOT NULL, melhorRssi INTEGER NOT NULL, " +
                        "ultimoRssi INTEGER NOT NULL, qtdObservacoes INTEGER NOT NULL, " +
                        "primeiraLatitude REAL, primeiraLongitude REAL, ultimaLatitude REAL, " +
                        "ultimaLongitude REAL, ultimaPrecisaoM REAL, qtdOk INTEGER NOT NULL, " +
                        "qtdTimeout INTEGER NOT NULL, qtdPortalCativo INTEGER NOT NULL, " +
                        "qtdErroRede INTEGER NOT NULL, qtdSemWifi INTEGER NOT NULL, " +
                        "qtdLatencias INTEGER NOT NULL, somaLatenciasMs INTEGER NOT NULL, " +
                        "ultimaLatenciaMs INTEGER, ultimoResultado TEXT, ultimoTesteMillis INTEGER, " +
                        "estadoValidacao TEXT NOT NULL, ultimaTentativaMillis INTEGER, " +
                        "PRIMARY KEY(idDispositivo, dataLocal, hora, andar, bssid))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_redes_faixa_idDispositivo_dataLocal_hora_bssid " +
                        "ON redes_faixa(idDispositivo, dataLocal, hora, bssid)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_redes_faixa_dataLocal_hora_andar " +
                        "ON redes_faixa(dataLocal, hora, andar)"
                )
            }
        }

        fun obter(contexto: Context): SnifferDatabase =
            instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    contexto.applicationContext,
                    SnifferDatabase::class.java,
                    "sniffer.db"
                )
                    .addMigrations(MIGRACAO_2_3, MIGRACAO_3_4)
                    // A v1 nunca teve migracao e nao tem as colunas temporais.
                    // Sem este fallback, um aparelho que ficou na 0.1.0 abriria o
                    // banco e o Room lancaria "A migration from 1 to 4 was
                    // required but not found" -- o app fecharia em TODA abertura,
                    // sem caminho de recuperacao pela interface. Recriar o banco
                    // de quem esta na v1 e o mal menor; quem tem dado de aula nao
                    // exportado esta na v2, coberta pela migracao acima.
                    .fallbackToDestructiveMigrationFrom(1)
                    .build()
                    .also { instancia = it }
            }
    }
}
