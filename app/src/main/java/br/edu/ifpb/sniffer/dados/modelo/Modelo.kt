package br.edu.ifpb.sniffer.dados.modelo

/**
 * Classificacao final de um ponto, conforme a matriz da secao 4 do CONTEXTO.md.
 *
 * CINZA e deliberadamente distinto de VERMELHO: "nao ha cobertura aqui" e um
 * problema de rede diferente de "estou conectado, mas a internet nao funciona".
 */
enum class Classificacao(val rotulo: String) {
    VERDE("Excelente"),
    AMARELO("Regular"),
    VERMELHO("Ruim"),
    CINZA("Sem cobertura")
}

/** Desfecho do teste ativo HTTP 204. */
enum class ResultadoTeste(val rotulo: String) {
    OK("OK"),
    TIMEOUT("Timeout"),
    PORTAL_CATIVO("Portal cativo"),
    ERRO_REDE("Erro de rede"),
    SEM_WIFI("Sem Wi-Fi")
}

/** O que se sabe sobre a entrega de internet de uma rede aberta. */
enum class Veredito(val rotulo: String) {
    OK("Tem internet"),
    SEM_INTERNET("Sem internet"),
    NAO_TESTADA("Nao testada")
}

/**
 * De onde veio o veredito.
 *
 * Vai para o CSV de proposito: BSSID significa medido naquele AP; SSID significa
 * presumido pela rede. A analise precisa distinguir medicao de presuncao.
 */
enum class OrigemVeredito {
    BSSID,
    SSID,
    NENHUM
}

/** Progresso de uma rede na orientacao de validacao da hora atual. */
enum class EstadoValidacao(val rotulo: String) {
    NAO_TESTADA("Nao testada"),
    AGUARDANDO("Aguardando conexao"),
    TESTADA("Testada"),
    SEM_INTERNET("Sem internet"),
    SEM_ASSOCIACAO("Nao conectou"),
    PULADA("Pulada")
}

/**
 * Pavimento, registrado manualmente: a altitude do GPS nao tem precisao para
 * distinguir andares.
 *
 * [sigla] e o texto dos botoes-bandeira sobre o mapa; [rotulo] aparece no painel
 * de detalhes. ESCADAS existe porque a caixa de escada e um buraco classico de
 * cobertura -- e o unico lugar onde "que andar?" nao tem resposta.
 */
enum class Andar(val sigla: String, val rotulo: String) {
    ANDAR_3("3A", "3o andar"),
    ANDAR_2("2A", "2o andar"),
    ANDAR_1("1A", "1o andar"),
    TERREO("T", "Terreo"),
    ESCADAS("E", "Escadas")
}
