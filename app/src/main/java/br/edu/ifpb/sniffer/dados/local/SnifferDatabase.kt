package br.edu.ifpb.sniffer.dados.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [PontoColeta::class], version = 3, exportSchema = true)
@TypeConverters(Conversores::class)
abstract class SnifferDatabase : RoomDatabase() {

    abstract fun pontoColetaDao(): PontoColetaDao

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

        fun obter(contexto: Context): SnifferDatabase =
            instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    contexto.applicationContext,
                    SnifferDatabase::class.java,
                    "sniffer.db"
                )
                    .addMigrations(MIGRACAO_2_3)
                    // A v1 nunca teve migracao e nao tem as colunas temporais.
                    // Sem este fallback, um aparelho que ficou na 0.1.0 abriria o
                    // banco e o Room lancaria "A migration from 1 to 3 was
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
