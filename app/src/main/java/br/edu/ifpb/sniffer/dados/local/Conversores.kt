package br.edu.ifpb.sniffer.dados.local

import androidx.room.TypeConverter
import br.edu.ifpb.sniffer.dados.modelo.Andar
import br.edu.ifpb.sniffer.dados.modelo.Classificacao
import br.edu.ifpb.sniffer.dados.modelo.EstadoValidacao
import br.edu.ifpb.sniffer.dados.modelo.OrigemVeredito
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste
import br.edu.ifpb.sniffer.dados.modelo.Veredito

/**
 * O Room nao converte enums sozinho. Persistimos o nome (nao o ordinal) para
 * que reordenar um enum no futuro nao corrompa os dados ja gravados.
 */
class Conversores {
    @TypeConverter fun andarParaTexto(v: Andar): String = v.name
    @TypeConverter fun textoParaAndar(v: String): Andar = Andar.valueOf(v)

    // Anulavel porque `classificacaoAlcancavel` pode ser nulo em linhas migradas
    // de antes dessa camada existir.
    @TypeConverter fun classificacaoParaTexto(v: Classificacao?): String? = v?.name
    @TypeConverter fun textoParaClassificacao(v: String?): Classificacao? =
        v?.let { Classificacao.valueOf(it) }

    @TypeConverter fun resultadoParaTexto(v: ResultadoTeste?): String? = v?.name
    @TypeConverter fun textoParaResultado(v: String?): ResultadoTeste? =
        v?.let { ResultadoTeste.valueOf(it) }

    @TypeConverter fun veredictoParaTexto(v: Veredito): String = v.name
    @TypeConverter fun textoParaVeredicto(v: String): Veredito = Veredito.valueOf(v)

    @TypeConverter fun origemParaTexto(v: OrigemVeredito): String = v.name
    @TypeConverter fun textoParaOrigem(v: String): OrigemVeredito = OrigemVeredito.valueOf(v)

    @TypeConverter fun estadoValidacaoParaTexto(v: EstadoValidacao): String = v.name
    @TypeConverter fun textoParaEstadoValidacao(v: String): EstadoValidacao =
        EstadoValidacao.valueOf(v)
}
