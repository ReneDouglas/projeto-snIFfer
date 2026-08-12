# SnIFfer — Contexto Consolidado v4

Sistema de site survey Wi-Fi para prática de redes de computadores com alunos do
ensino médio no **IFPB Campus Cajazeiras**. Ecossistema em duas partes: **app
mobile (sensor coletor)** e **dashboard web (mergeador/visualizador)**.

Este documento é a fonte da verdade.

---

## 1. Decisões travadas

| # | Questão | Decisão |
|---|---------|---------|
| D1 | Matriz de classificação | Matriz 3×3 (3 faixas de sinal × 3 de latência) + categoria CINZA |
| D2 | Escopo do scan Wi-Fi | AP conectado a cada 3-5s **+ APs vizinhos**; solicita scan a cada 35 s e rejeita resultados com mais de 45 s quando há dados frescos |
| D3 | Alvo do teste ativo | HTTP 204 (`generate_204`), timeout 2000ms |
| D4 | Perda de conexão Wi-Fi | Categoria própria (CINZA = sem cobertura) |
| D5 | Filtro de deslocamento | **3 m** (era 1 m; ruído do GPS indoor disparava com o aluno parado) |
| D6 | Bloco / edificação | **Removido do CSV.** Só importa o registro geoespacial e o andar |
| D7 | Pavimentos | `3A, 2A, 1A, T, E` — botões-bandeira sobre o mapa. `E` = escadas |
| D8 | Mapa no app | **Tela cheia**, Canvas sobre GeoJSON do OSM. Sem tiles, sem internet |
| D9 | Pintura | Discos **opacos** de 3 m de raio, última passagem vence |
| D10 | Registro temporal | Balde `(data, hora, andar)`; só a caminhada mais recente sobrevive |
| D11 | Substituição no balde | **Destrutiva** (DELETE das linhas antigas) |
| D12 | Fora do campus | **Modo livre automático**: grade métrica, sem internet |
| D13 | Identificação do aluno | Pedida **na exportação**, não na abertura |
| D14 | Escopo do teste ativo | Redes abertas visitadas naturalmente e até **3 APs fortes por fila guiada** |
| D15 | Granularidade do veredito | Por **BSSID** quando medido diretamente; por SSID como presunção identificada no relatório |
| D16 | Mapa | **Duas camadas alternáveis**: experiência e alcançável |
| D17 | Troca de rede | O app sugere e pode focar um AP, mas o **Android sempre decide** se associa |
| D18 | Alerta de validação | Automático após **2 leituras consecutivas** de AP aberto ainda não testado com RSSI ≥ -70 dBm |
| D19 | Limite da fila | Até **20 s por AP** e **60 s no total**; o aluno pode adiar ou encerrar e segue andando mesmo sem testar todos |
| D20 | Memória de redes | Persistente por dispositivo, data e hora; voltar ao local na mesma faixa não reinicia AP já testado |
| D21 | Relatório de redes | Existe somente no dashboard, separado do mapa e sujeito aos filtros de aluno, hora, pavimento e precisão |

---

## 1.1 Medição multi-AP

### Os dois bugs que motivaram tudo

O teste de campo no IFPB (24 pontos) mostrou que **nenhuma medição de rede jamais
funcionou**: `SEM_WIFI` em 83% dos pontos, `ERRO_REDE` nos outros 17%, latência
preenchida em **zero** linhas. Eram dois bugs distintos.

**1. HTTP em texto claro bloqueado.** `URL_TESTE` usa `http://`, o `targetSdk` é
35, e o Android bloqueia texto claro por padrão desde o `targetSdk` 28. Toda
requisição morria com `IOException` antes de sair do aparelho, virava `ERRO_REDE`
e, com sinal forte, **vermelho em qualquer rede**.

Corrigido com `network_security_config.xml` liberando cleartext **apenas** para
`connectivitycheck.gstatic.com`. HTTP é necessário ali de propósito: em HTTPS um
portal cativo não consegue interceptar, e a falha viraria um erro de SSL
indistinguível de queda de rede.

**2. Identidade da rede redigida.** `WifiFonte` usava `wifiManager.connectionInfo`,
deprecado desde o Android 12, que devolve BSSID redigido (`02:00:00:00:00:00`).
O código tratava isso como "não conectado" — os 83%.

Corrigido lendo `NetworkCapabilities.getTransportInfo()` com o callback registrado
com **`FLAG_INCLUDE_LOCATION_INFO`**. É essa flag que impede a redação: sem ela o
Android trata SSID e BSSID como informação sensível de localização e os esconde,
mesmo com a permissão concedida.

> Registro honesto: quando o emulador dava vermelho, isso foi atribuído ao sandbox
> bloquear a rede. Era o bug de cleartext desde o início — o emulador tinha saída
> TCP o tempo todo, só bloqueava ICMP.

### A ideia central

**Ter internet é propriedade da rede, não do lugar.** Se um SSID entrega
internet, entrega onde quer que seja audível — o backhaul é o mesmo. O que varia
com a posição é *quais APs se escuta e com que força*.

Isso separa a coleta em duas naturezas com custos opostos:

| | Frequência | Custo |
|---|---|---|
| Quais redes são audíveis e com que RSSI | a cada ponto | grátis, passivo |
| Esta rede entrega internet? | uma vez por rede/AP | exige associação |

### Por que por BSSID sai quase de graça

O celular já grava o BSSID a que está associado. Caminhando, ele faz roaming
sozinho entre APs do mesmo SSID — e **cada troca rende um veredito por BSSID sem
teste extra**. A multiplicação só incide sobre APs que ele nunca visita.

### Regra de cor da camada "alcançável"

Para rede não conectada existe RSSI mas **não existe latência naquele ponto**. A
matriz 3×3 não se aplica; usa-se a reduzida — não se inventa número que não foi
medido ali:

| Situação | Cor |
|----------|-----|
| Sinal forte (≥ -65) + internet confirmada | 🟢 VERDE |
| Sinal fraco ou muito fraco + internet confirmada | 🟡 AMARELO |
| Redes abertas audíveis, nenhuma com internet | 🔴 VERMELHO |
| Nenhuma rede aberta audível | ⬜ CINZA |

Em conflito entre redes, **vence a mais forte**.

A matriz 3×3 completa (com latência) continua valendo — só na camada de
experiência, onde a latência foi de fato medida.

### Consequências aceitas

- Só redes **abertas** entram; as privadas de servidores são filtradas por
  `ScanResult.capabilities`, sem tentativa de conexão.
- Com `WifiNetworkSuggestion`, a camada de experiência deixa de refletir uma
  escolha do aluno: passa a medir o que o **Android** decidiu.
- **Throttling de varredura passa a importar.** A lista de vizinhos virou insumo
  principal. O app pede uma varredura a cada 35 s, dentro do limite normal do
  Android 10+, e recomenda desativar a limitação nas opções de desenvolvedor para
  reduzir recusas e atrasos impostos pelo fabricante.

### Limites conhecidos do desenho

Nenhum dos dois é bug — são consequências de "ter internet é propriedade da rede"
encontrando o tempo real da caminhada.

**1. A camada alcançável é pessimista na borda de cada área nova.**

Entre *ouvir* uma rede e *confirmar* que ela tem internet passam alguns segundos:
o scan precisa detectá-la, o Android precisa associar e só então o teste roda.
Nesse intervalo a rede vale `NAO_TESTADA`, e a regra "redes abertas audíveis,
nenhuma com internet confirmada" pinta **VERMELHO**, mesmo que a rede seja boa.

O app não reescreve pontos já coletados. O dashboard faz essa correção na leitura:
um BSSID que recebeu `OK` nos arquivos carregados, na mesma data e faixa horária,
vale para todo ponto em que aquele BSSID já aparecia em
`redes_abertas_detalhe`. Quando não
há teste direto do AP, um `OK` de outro BSSID do mesmo SSID pode aparecer como
**presunção por SSID**, nunca como medição direta.

**2. Coletar a partir de uma rede privada contamina a camada de experiência.**

`WifiFonte.ler()` mede o que estiver associado, sem distinguir aberta de fechada.
Isso é proposital para a camada de experiência — mas uma caminhada feita na rede
de servidores produz um mapa de cobertura excelente que **nenhum aluno alcança**.

Há ainda um efeito de segunda ordem, pior: o Android não larga uma rede salva que
está funcionando. As sugestões só cobrem redes abertas e dificilmente vencem uma
rede salva com bom sinal, então a rotação não acontece — as abertas terminam a
caminhada inteira em `NAO_TESTADA` e a camada alcançável sai vermelha onde havia
rede boa.

A camada alcançável em si não é contaminada: só redes abertas entram em
`redesAbertas`, então a privada nunca alimenta a apuração.

Mitigação: **começar sempre numa rede aberta**. O `ssid` fica registrado em cada
ponto para permitir a análise posterior.

---

## 2. Stack (mobile)

Android nativo · Kotlin · MVVM · Jetpack Compose · Coroutines/Flows · Room
**minSdk 29** (MediaStore.Downloads sem SAF) · **targetSdk 35** · compileSdk 35

> O JDK 25 da máquina quebra o AGP. Build por linha de comando exige
> `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`.
> Pelo Android Studio não é necessário.

### Permissões

| Permissão | Motivo |
|-----------|--------|
| `ACCESS_FINE_LOCATION` | GPS + pré-requisito para ler RSSI e `getScanResults()` |
| `NEARBY_WIFI_DEVICES` | Android 13+ — leitura de APs vizinhos |
| `ACCESS_WIFI_STATE` / `ACCESS_NETWORK_STATE` | Estado da conexão e `ConnectivityManager` |
| `INTERNET` | Teste ativo |
| `FOREGROUND_SERVICE` + `_LOCATION` | Coleta com a tela apagada (tipo obrigatório no Android 14+) |
| `POST_NOTIFICATIONS` | Notificação do serviço |

`ACCESS_BACKGROUND_LOCATION` **não é necessária**: um foreground service tipo
`location`, iniciado com o app em primeiro plano, segue recebendo fixes.

**Modo desenvolvedor não é obrigatório, mas o ajuste de varredura é recomendado.**
O app usa `startScan()` no máximo a cada 35 s, cadência compatível com o limite
normal de 4 varreduras por janela fixa de 2 min no Android 10+. Alguns fabricantes
aplicam limites adicionais; desativar a limitação de busca por Wi-Fi reduz esse
risco, mas a coleta continua funcionando sem o ajuste.

### Estados que travam a coleta (`ui/Permissoes.kt`)

Três impedimentos distintos, com mensagem e ação próprias. Tratá-los como um só
travaria uma turma inteira no primeiro minuto da aula:

| Estado | Causa | Ação do botão |
|--------|-------|---------------|
| `PERMISSAO_PENDENTE` | Ainda não concedeu, ou escolheu "Aproximada" | Refaz o pedido |
| `PERMISSAO_NEGADA` | Negou o bastante para o Android parar de exibir o diálogo — insistir no pedido vira no-op | Abre as configurações do app |
| `GPS_DESLIGADO` | Permissão ok, mas a Localização do aparelho está desligada | Abre as configurações de localização |

Revalida em `ON_RESUME` (o aluno volta das configurações) **e** por um receiver de
`PROVIDERS_CHANGED`, porque desligar a Localização pela aba de atalhos não pausa a
Activity — sem o receiver o app não perceberia.

Os três casos e a recuperação foram verificados no emulador.

---

## 3. Módulo de coleta

### Cadência (gatilho híbrido)

- **Mede** a cada 4 s (faixa de 3-5 s) — mantém o visor e o pincel vivos
- **Persiste** só quando o aluno andou **> 3 m** da última coordenada gravada

> O limiar era 1 m no contexto original. Elevado para 3 m porque o ruído do GPS
> indoor (precisão de 5-20 m) faz o fix "andar" sozinho e dispararia gravações
> com o aluno parado. Ver seção 10.

### Por amostra

1. **GPS** — `FusedLocationProviderClient`, alta precisão. Grava também `accuracy`.
2. **AP conectado** — RSSI, SSID, BSSID, frequência, canal, link speed.
3. **APs vizinhos** — `getScanResults()` lê o cache. O app pede uma nova
   varredura a cada 35 s e prefere resultados com no máximo 45 s. Se o cache
   inteiro estiver velho, usa-o provisoriamente em vez de afirmar, sem evidência,
   que não há cobertura.
4. **Teste ativo** — ver abaixo.
5. **Andar** — botão-bandeira aceso no momento.

### Teste ativo

`GET http://connectivitycheck.gstatic.com/generate_204`, timeout **2000 ms**,
`instanceFollowRedirects = false`.

Escolhido em vez de ICMP porque (a) muitas redes escolares bloqueiam ICMP de
saída, o que pintaria tudo de vermelho com a internet funcionando, e (b) detecta
**portal cativo** — que responde rápido e não entrega internet.

| Resposta | `resultado_teste` |
|----------|-------------------|
| HTTP 204 | `OK` (grava a latência) |
| Outro código (200, 302, 511) | `PORTAL_CATIVO` |
| Sem resposta em 2000 ms | `TIMEOUT` |
| Exceção de socket/DNS | `ERRO_REDE` |
| Wi-Fi não associado | `SEM_WIFI` |

### Forçar o tráfego pelo Wi-Fi sem derrubar o 4G

`registerNetworkCallback` com `TRANSPORT_WIFI`, e a requisição sai pelo objeto
`Network` via `network.openConnection(url)`.

Duas escolhas deliberadas:

- **`registerNetworkCallback`, não `requestNetwork`** — o segundo exigiria
  `CHANGE_NETWORK_STATE` e tentaria *levantar* uma rede. O aluno conecta o Wi-Fi
  manualmente; só precisamos observar.
- **O pedido não exige `NET_CAPABILITY_INTERNET`** — uma rede com portal cativo
  ou sem saída ainda é Wi-Fi válido, e medir exatamente esse caso é o objetivo.
- **Não usamos `bindProcessToNetwork`** — ele prende o processo inteiro, e o app
  perderia conectividade justamente ao mapear uma zona morta.

---

## 4. Matriz de decisão

| Sinal | Faixa | | Latência | Faixa |
|-------|-------|---|----------|-------|
| Forte | RSSI ≥ -65 dBm | | Boa | < 100 ms |
| Fraco | -66 a -80 dBm | | Lenta | 100-400 ms |
| Muito fraco | < -80 dBm | | Ruim | > 400 ms ou timeout |

|                     | Ping < 100ms | 100-400ms | > 400ms / TO |
|---------------------|--------------|-----------|--------------|
| **Forte** (≥ -65)   | 🟢 VERDE     | 🟡 AMARELO| 🔴 VERMELHO  |
| **Fraco** (-66..-80)| 🟡 AMARELO   | 🟡 AMARELO| 🔴 VERMELHO  |
| **Muito fraco** (< -80) | 🟡 AMARELO | 🔴 VERMELHO| 🔴 VERMELHO |

⬜ **CINZA — Sem cobertura**: não associado a nenhum AP. Distinto de VERMELHO,
que é *"conectado, mas a internet não funciona"*. São dois problemas de rede
diferentes, com soluções diferentes.

`PORTAL_CATIVO` classifica como 🔴, preservando o flag em `resultado_teste`.

**Travada por 30 testes** em `ClassificadorTest` — cada célula da matriz, cada
fronteira de limiar (-65/-66, -80/-81, 99/100 ms, 400/401 ms) e os casos
especiais. Mexer num limiar sem atualizar este documento quebra a suíte.

---

## 5. Sticky client

O roaming entre APs do mesmo SSID é decidido pelo **firmware do chip Wi-Fi**, não
pelo Android. O firmware só busca AP melhor quando o RSSI cruza um limiar baixo
(-70 a -75 dBm) e, mesmo assim, só troca com histerese de ~6-8 dB. Resultado: o
celular **gruda** num AP distante mesmo passando debaixo de um excelente.

`delta_sticky = melhor_rssi_visivel - rssi` expõe isso:

| Condição | Leitura |
|----------|---------|
| `delta ≤ 6 dB` | Está no melhor AP disponível — sinal ruim = cobertura ruim de verdade |
| `delta > 10 dB` | **Sticky client**: há cobertura boa aqui, o roaming é que falhou |
| `qtd_aps_visiveis = 0` | Zona morta real |

O app avisa em campo quando `delta > 10 dB`.

---

## 6. Registro temporal

Cada caminhada (um ciclo iniciar → parar) recebe um `sessao_id`. Cada ponto cai
num **balde** identificado por `(data local, hora local, andar)`.

**Regra:** dentro de um balde, só a caminhada **mais recente** sobrevive. Ao
gravar o primeiro ponto num balde, a sessão corrente apaga o que qualquer sessão
anterior deixou ali.

- **A chave inclui o andar** — percorrer o térreo e depois o 1º andar dentro da
  mesma hora gera dois registros independentes. Sem isso, o segundo apagaria o
  primeiro.
- **É destrutivo** (`DELETE`), por decisão de projeto.
- **Pontos que cruzam a virada da hora** caem cada um no seu balde. Uma caminhada
  de 08:45 a 09:15 vira dois registros — coerente com "histórico por hora do dia".

O app mostra o histórico numa folha inferior: faixa (`08h-09h`), pavimento,
contagem e uma barra com a proporção das quatro cores. Tocar numa faixa filtra a
pintura do mapa; "Mostrar tudo acumulado" volta ao normal.

### Memória separada das redes abertas

As observações e tentativas de validação ficam na tabela `redes_faixa`, separadas
dos pontos. A chave física é
`(id_dispositivo, data_local, hora, andar, bssid)`, pois o dashboard precisa dizer
em qual pavimento o AP foi ouvido. Para decidir se uma rede já foi testada, o app
considera `(id_dispositivo, data_local, hora, bssid)`: um teste direto feito no
térreo vale no 1º andar durante a mesma hora.

- Parar e iniciar outra sessão não apaga esse conhecimento.
- Voltar ao mesmo lugar na mesma data e hora não recoloca um BSSID já testado na
  fila.
- Ao mudar a hora, a fila em andamento é encerrada e os APs ficam elegíveis na
  nova faixa.
- `Limpar dados locais` remove pontos e histórico de redes. Desinstalar também.
- Observar ou validar uma rede não cria ponto adicional nem voto no mapa.

Cada registro acumula primeira e última observação, melhor e último RSSI,
coordenadas, precisão, contagens por resultado, latências e o estado da tentativa:
`NAO_TESTADA`, `AGUARDANDO`, `TESTADA`, `SEM_INTERNET`, `SEM_ASSOCIACAO` ou
`PULADA`.

---

## 7. Interface

**Mapa em tela cheia.** O aluno precisa se situar enquanto caminha.

```
+------------------------------------------+
|  -67 dBm | 82 ms | [cor]  v      [ ^ ]   |  visor compacto + exportar
|                                          |
| [3A]                            ( hist ) |
| [2A]                            (  +  )  |
| [1A]        mapa do campus      (  -  )  |
| [T ]         com a pintura      (  o  )  |
| [E ]                                     |
|                                          |
|  __20 m__      ( INICIAR )   Campus IFPB |
+------------------------------------------+
```

- **Botões-bandeira** à esquerda: `3A 2A 1A T E`. Enquanto um estiver aceso, os
  pontos são gravados naquele pavimento. Ordem física (3º em cima, escada
  embaixo). Cada botão traz a contagem de pontos daquele andar.
- **Visor compacto** no topo: RSSI, latência e a cor do momento. Toca e expande
  para SSID, BSSID, canal, APs visíveis, delta sticky, precisão do GPS, total de
  pontos e limpar banco. Atende o requisito de visor do contexto original sem
  poluir o mapa.
- **INICIAR / PARAR** centralizado na base.
- **Exportar** no topo à direita: pede o nome do aluno e grava o CSV.
- **Zoom** por pinça (0,6× a 12×) e por botões `+` / `−`; `⌖` recentra.

### Alerta e fila de validação

Durante a caminhada, o app oferece uma parada quando encontra APs abertos ainda
não testados com RSSI de pelo menos -70 dBm em duas leituras consecutivas. O
cartão mostra até três candidatos e deixa a decisão com o trio:

- **Agora não:** registra a tentativa como `PULADA` e pode lembrar novamente após
  3 minutos.
- **Validar por até 1 min:** foca um BSSID por vez e mostra rede atual, progresso
  e contagem regressiva.
- **Abrir Wi-Fi:** leva às configurações para o aluno acompanhar ou ajudar a
  associação quando o fabricante não segue a sugestão.
- **Encerrar:** devolve o trio imediatamente à caminhada.

Cada candidato recebe até 20 s; o limite total de 60 s usa relógio monotônico e
não é estendido por mudança no relógio do aparelho. Se o Android não associar,
o estado é `SEM_ASSOCIACAO`, que significa somente que a conexão não ocorreu no
tempo da fila. Não prova que o AP está sem internet. Ao atingir o limite, as
demais redes ficam registradas e o aluno segue o percurso mesmo sem testar todas.

### A pintura

Cada ponto vira um **disco de 3 m de raio**, desenhado na ordem de coleta. Quem
passa por cima cobre quem passou antes — igual tinta.

**A tinta é translúcida (alpha 0.6), mas a camada é que carrega a transparência,
não cada traço.** A distinção importa: com alpha traço a traço, sobreposições
**acumulam** — passar três vezes no mesmo corredor ficaria mais escuro que passar
uma, o que mente sobre o dado e quebra a regra "última passagem vence". A pintura
é desenhada opaca dentro de um `saveLayer` próprio, e a transparência é aplicada
uma única vez ao compor a camada sobre o mapa. Verificado no emulador com uma
caminhada de ida e volta pelo mesmo trecho: intensidade uniforme.

Os **contornos dos prédios são redesenhados por cima** da pintura. Mesmo
translúcida, a tinta apaga as bordas, e sem elas o aluno perde a referência
justamente no trecho mais percorrido — onde ele mais precisa se situar.

Ajuste fino: a constante `ALPHA_PINTURA` em `MapaCampus.kt`. 1.0 esconde o mapa,
0.3 some com a cobertura.

Discos isolados não bastam: caminhando a ~1,4 m/s com amostragem de 4 s, os
pontos ficam ~5,6 m distantes e discos de 3 m de raio mal se encostam, deixando
a trilha **pontilhada** (verificado no emulador). Por isso pontos consecutivos
**da mesma sessão** são ligados por um traço da mesma espessura, com ponta
arredondada. Saltos acima de 25 m não são ligados — senão um GPS perdido
desenharia um risco atravessando o campus.

Parado e coletando, o aluno vê o disco sob si mudando de cor conforme a
qualidade oscila: é o pincel encostado no papel.

**A pintura filtra pelo pavimento selecionado.** A pegada dos prédios é a mesma
nos 3 andares; pintar tudo junto viraria uma mancha sem significado.

---

## 8. Contrato de dados — CSV

UTF-8, separador `,`, decimal `.`, cabeçalho na primeira linha. Campos vazios
representam ausência de dado — nunca `0` nem `N/A`.

**Arquivo:** `sniffer_<nome>_<yyyyMMdd_HHmmss>.csv` em Downloads (MediaStore).

O arquivo da v0.4.0 tem **55 colunas** e dois tipos de linha:

- `PONTO`: amostra georreferenciada. Participa da votação e da pintura do mapa.
- `REDE`: histórico acumulado de um AP na faixa. Alimenta o relatório e a
  reavaliação da camada Alcançável, mas nunca vota no mapa.

#### Identificação e campos de ponto

| # | Coluna | Observação |
|---|--------|------------|
| 1 | `tipo_registro` | `PONTO` ou `REDE` |
| 2 | `id_aluno` | Informado na exportação, escrito em todas as linhas |
| 3 | `id_dispositivo` | UUID gerado no 1º uso; desempata homônimos |
| 4 | `sessao_id` | Agrupa os pontos; em `REDE`, indica a última sessão que viu o AP |
| 5 | `timestamp` | ISO-8601 com offset, ex. `2026-08-05T14:23:11-03:00` |
| 6 | `latitude` | 7 casas |
| 7 | `longitude` | 7 casas |
| 8 | `precisao_m` | `Location.accuracy`, essencial para filtrar ruído |
| 9 | `andar` | `ANDAR_3`, `ANDAR_2`, `ANDAR_1`, `TERREO`, `ESCADAS` |
| 10 | `wifi_conectado` | `true`/`false` |
| 11 | `ssid` | Vazio se não conectado em um `PONTO`; rede observada em `REDE` |
| 12 | `bssid` | AP associado no ponto ou AP descrito pela linha `REDE` |
| 13 | `rssi` | dBm |
| 14 | `frequencia_mhz` | Ex. 2437, 5180 |
| 15 | `canal` | Derivado da frequência (2,4/5/6 GHz) |
| 16 | `link_speed_mbps` | Taxa negociada |
| 17 | `melhor_bssid_visivel` | Melhor AP do mesmo SSID no cache |
| 18 | `melhor_rssi_visivel` | dBm |
| 19 | `delta_sticky` | `melhor_rssi_visivel - rssi` |
| 20 | `qtd_aps_visiveis` | Total de APs no cache |
| 21 | `latencia_ms` | Vazio se não houve resposta |
| 22 | `resultado_teste` | `OK`, `TIMEOUT`, `PORTAL_CATIVO`, `ERRO_REDE`, `SEM_WIFI` |
| 23 | `redes_abertas` | Quantas redes sem senha foram ouvidas aqui |
| 24 | `redes_abertas_detalhe` | `ssid~bssid~rssi;…`, da mais forte para a mais fraca |
| 25 | `melhor_aberta_ssid` | Melhor aberta com internet, ou a mais forte quando nenhuma foi confirmada |
| 26 | `melhor_aberta_bssid` | BSSID da coluna anterior |
| 27 | `melhor_aberta_rssi` | dBm |
| 28 | `melhor_aberta_veredito` | `OK`, `SEM_INTERNET`, `NAO_TESTADA` |
| 29 | `veredito_origem` | `BSSID` (medido), `SSID` (presumido) ou `NENHUM` |
| 30 | `classificacao` | Camada **Experiência**, matriz 3×3 |
| 31 | `classificacao_alcancavel` | Camada **Alcançável**, matriz reduzida; vazia em pontos antigos migrados |

#### Campos exclusivos do histórico de rede

Em linhas `PONTO`, as colunas 32 a 55 ficam vazias.

| # | Coluna | Observação |
|---|--------|------------|
| 32 | `data_local` | Data que delimita a validade do histórico |
| 33 | `hora_local` | Hora inicial da faixa, de 0 a 23 |
| 34 | `primeira_observacao` | Primeiro instante em que o AP foi ouvido |
| 35 | `ultima_observacao` | Instante mais recente em que o AP foi ouvido |
| 36 | `melhor_rssi_rede` | Melhor RSSI observado para o BSSID |
| 37 | `ultimo_rssi_rede` | RSSI da observação mais recente |
| 38 | `qtd_observacoes_rede` | Quantas vezes o AP foi ouvido |
| 39–40 | `primeira_latitude`, `primeira_longitude` | Primeiro local em que foi ouvido |
| 41–42 | `ultima_latitude`, `ultima_longitude` | Local da observação mais recente |
| 43 | `ultima_precisao_m` | Precisão GPS da observação mais recente |
| 44 | `qtd_ok` | Testes com HTTP 204 |
| 45 | `qtd_timeout` | Testes sem resposta no limite |
| 46 | `qtd_portal_cativo` | Respostas indicativas de portal |
| 47 | `qtd_erro_rede` | Erros de socket ou DNS |
| 48 | `qtd_sem_wifi` | Tentativas sem associação Wi-Fi |
| 49 | `qtd_latencias` | Quantas latências válidas foram acumuladas |
| 50 | `soma_latencias_ms` | Soma para cálculo da média no dashboard |
| 51 | `ultima_latencia_rede_ms` | Última latência válida |
| 52 | `ultimo_resultado_rede` | Resultado do teste mais recente |
| 53 | `ultimo_teste` | Instante do teste mais recente |
| 54 | `estado_validacao` | Estado atual da fila para o AP |
| 55 | `ultima_tentativa` | Instante usado no intervalo de 3 min |

> **Por que a coluna 24 não é "a melhor com internet".** Reportar só as
> confirmadas tornava a 27 degenerada: ela nunca poderia valer `SEM_INTERNET`, e
> um ponto vermelho *por medição* sairia com "nada testado". Agora, sem nenhuma
> confirmada, reporta-se a mais forte com o veredito real dela.
>
> **Vazio ≠ CINZA na coluna 30.** Pontos coletados antes desta camada existir são
> migrados com valor nulo, não com CINZA — CINZA afirma "nenhuma rede aberta
> audível", e ninguém mediu isso. O dashboard exclui esses pontos da camada.
>
> CSVs antigos de 22 ou 30 colunas continuam abrindo normalmente. Como não têm
> linhas `REDE`, eles não alimentam o relatório consolidado nem permitem a
> correção retrospectiva por faixa horária.

SSID e nome do aluno são escapados no padrão RFC 4180. Valores iniciados por
`=`, `+`, `-` ou `@` são neutralizados para não executar fórmulas ao abrir o CSV
em uma planilha.

---

## 9. Mapa

**Local:** IFPB — Campus Cajazeiras, Rua José Antônio Pessoa, 300, Jardim Oásis.
**OSM:** `way/554958596` · **Centro:** `-6.8900610, -38.5445269`
**BBox:** `-38.5461, -6.8915, -38.5429, -6.8885` (~236 × 250 m)

### Google Maps está descartado — não por preço

Os Termos da Google Maps Platform proíbem armazenar, pré-carregar ou redistribuir
tiles (cláusula de *no caching*). **Não existe plano pago que libere exportação
de tiles para uso offline** — não é um produto que a Google venda. O recurso
"mapas offline" existe só no app de consumidor da própria Google. O obstáculo é
de licença, não de custo. Idem para a imagem de satélite.

### Por que também não usamos mapa online

Um mapa que depende de rede **falha exatamente onde o dado importa**: o aluno
chega na zona vermelha e é justamente aí que o mapa para de carregar. Seria um
instrumento de medição que quebra na presença do fenômeno que mede. Além disso
competiria por banda com o próprio teste de latência.

### O que usamos

`app/src/main/assets/campus.geojson` — 22 KB, 62 feições extraídas da API oficial
do OSM, desenhadas num `Canvas` do Compose com projeção equirretangular local (a
250 m de lado, exata dentro de centímetros).

> **Enquadramento pelo polígono do terreno, não por todas as feições.** A API do
> OSM devolve as **vias inteiras** que cruzam o bbox consultado, com nós centenas
> de metros além dele. Enquadrar por elas dava 1030 m de extensão contra os 250 m
> reais do campus, e os prédios viravam um selo no centro da tela. O mesmo
> polígono define "estou no campus" para o modo livre.

13 edificações, 11 nomeadas: `Direção`, `Auditorio e Biblioteca`, `Bloco 2` a
`Bloco 8`, `Bloco 4-A`, `Paróquia Sagrada Família`. Mais 14 calçadas, 15 vias,
6 estacionamentos, quadras e piscina.

> Os nomes dos prédios **não viram dado** (ver D6). Ficam desenhados apenas para
> o aluno se situar: "estou entre o Bloco 4 e o 6".

Paleta calibrada pelo render oficial do OSM: calçadas tracejadas em salmão,
terreno do campus amarelado, piscina azul, quadras em verde-água. Barra de escala
no canto inferior esquerdo.

**Licença ODbL 1.0** — exibir "© colaboradores do OpenStreetMap".

### Modo livre (fora do campus)

Quando a posição do GPS cai fora do bbox do campus + 100 m de folga, o mapa troca
sozinho: grade métrica de 10 m centrada no aluno, sem geometria. **A pintura, os
pavimentos e o histórico funcionam identicamente** — muda só o que está desenhado
por baixo. Continua sem nenhuma dependência de rede. Um selo no canto indica
`Campus IFPB` ou `Modo livre`.

Serve para testar o app em qualquer lugar e para eventuais surveys fora do campus.

---

## 10. Ponto de atenção — GPS indoor

O filtro de 3 m opera sobre fixes com precisão indoor de **5 a 20 m**:

1. **Ruído dispara o gatilho** — parado, o fix "anda" e grava pontos espúrios.
2. **Posição pode ser errada** — um ponto do 2º andar pode cair na rua ao lado.

**Mitigação:** `precisao_m` vai em toda linha, o app avisa quando passa de 20 m,
e o dashboard filtra. Nenhum dado se perde na coleta; a decisão de qualidade fica
na Web, onde é reversível.

Vale registrar para a aula: essa limitação **é conteúdo**, não defeito. Site
surveys profissionais indoor não usam GPS justamente por isso — usam planta baixa
com marcação manual.

---

## 11. Dashboard web

- **Stack:** React + TypeScript + react-leaflet
- **Sem banco de dados.** É um mergeador: os CSVs que os alunos entregam entram,
  o merge acontece em memória, o mapa sai. Pode ser página estática, com os
  arquivos arrastados para dentro do navegador — sem backend, sem hospedagem e
  sem dado de aluno em servidor nenhum.
- **Grid espacial:** grade métrica de **3 m**, fixa (`RESOLUCAO_M` em `merge.ts`)
- **Resolução de conflitos:** maioria entre alunos na mesma célula — 3 verdes
  contra 1 amarelo dá **verde**; só o **empate** rebaixa um nível
- **Renderização:** discos, como no mobile — não quadrados de grid
- **Retrocompatibilidade:** aceita CSVs antigos de 22 e 30 colunas
- **Deduplicação:** exportações são cumulativas; pontos e registros de rede
  repetidos entre arquivos são contados uma só vez

### Camada Alcançável recalculada

Depois de reunir os arquivos, o dashboard reaplica os vereditos de rede aos
pontos da mesma data e hora. A regra procura primeiro um teste direto do BSSID.
Se não houver, pode usar o sucesso de outro BSSID com o mesmo SSID, marcando a
origem como presunção. Entre as redes confirmadas ou presumidas que eram audíveis
no ponto, vence a de maior RSSI.

Essa correção é feita em memória e não altera o CSV original. Linhas `REDE` não
entram na grade espacial; portanto, parar 60 s diante de um AP não aumenta o peso
daquela célula na votação.

### Relatório consolidado de redes abertas

O painel mostra uma seção única com:

- APs detectados e percentual testado diretamente por BSSID;
- APs presumidos pelo SSID;
- tentativas sem associação;
- APs testados sem internet;
- APs intermitentes, com sucessos e falhas na mesma faixa;
- APs ainda não testados;
- melhor rede confirmada, com melhor RSSI e média das latências válidas.

Cada BSSID é contado uma vez por data e hora, mesmo que tenha sido ouvido em mais
de um pavimento ou por mais de um arquivo carregado. `SEM_ASSOCIACAO` não entra em
"sem internet": a ausência de associação no tempo da fila não é um teste do
backhaul. "Presumido pelo SSID" também permanece separado de "testado no BSSID".

Os filtros de aluno, hora, pavimento e precisão GPS recortam o relatório. Os
filtros de qualidade e de camada alteram somente o mapa.

### Os três números que pareciam o mesmo

Especificados em momentos diferentes, produziam visuais incompatíveis até serem
reconciliados:

| Valor | Onde | O que é |
|-------|------|---------|
| 3 m | mobile | Filtro de **deslocamento**: só grava se o aluno andou 3 m |
| 3 m | mobile | **Raio do pincel**: cada ponto vira disco de 3 m de raio |
| ~1 m | web (original) | Célula do grid, da regra "5ª casa decimal" |

A web desenhava quadrados de 1 m; o mobile, pincelada de 6 m de largura. Mesmo
dado, aparência oposta.

**Reconciliação: o grid decide a cor, o círculo decide a aparência.** A célula
apurada é desenhada como disco de raio igual à resolução. Em 3 m — o mesmo passo
do filtro de deslocamento — a pintura da web fica idêntica à que o aluno viu em
campo.

> A grade passou a ser definida em **metros**, não em casas decimais. A regra
> antiga produzia células retangulares (1,11 m em latitude contra 1,10 m em
> longitude) e rótulos que mentiam sobre o tamanho.

### Por que a web precisa de maioria e o mobile não

No mobile é um aluno só, em ordem cronológica: "última passagem vence" é o
comportamento natural de um pincel. Na web são vários alunos **sem ordem entre
si** — quem ficasse por cima seria decidido pela ordem em que os arquivos foram
arrastados, que é arbitrária. Daí a apuração por maioria.

### Por que 3 m, e não a regra original de 1 m²

Medido sobre os CSVs de exemplo (255 amostras, 3 alunos):

| Resolução | Células | Amostras/célula | Com disputa |
|-----------|---------|-----------------|-------------|
| 1 m (regra original) | 227 | 1,1 | **12%** |
| **3 m (adotada)** | 72 | 3,5 | 82% |
| 10 m | 14 | 18,2 | 93% |

A 1 m quase toda célula tem uma amostra só: a regra da maioria **não decide
nada** e o mapa vira "o último ponto gravado ali". A 3 m — o mesmo passo do
filtro de deslocamento do app — a apuração passa a valer em 82% das células.

**Não é um controle na tela.** Foi cogitado e descartado: o professor não teria
base para escolher no momento de usar, e qualquer valor diferente da cadência de
coleta é ou mais fino que o dado ou perda de detalhe. Fica numa constante.

O que continua visível são os **diagnósticos** — "Amostras por célula" e "Células
com disputa (%)". Se depois do teste de campo vierem 1,0 amostra por célula, é
sinal de que as rotas dos alunos não se sobrepuseram e o número precisa ser
revisto. O painel avisa em texto quando nenhuma célula tem disputa.
- **Ordem de rebaixamento:** VERDE > AMARELO > VERMELHO > CINZA
- **Camada extra:** `delta_sticky`, separando falha de cobertura de falha de roaming

O mesmo `campus.geojson` serve de camada base, via `<GeoJSON>` do react-leaflet.

### Filtros — e em que ordem aplicá-los

| Filtro | Quando aplica | Origem |
|--------|---------------|--------|
| Aluno | antes do merge | `id_aluno` |
| Faixa de horário | antes do merge | `timestamp` |
| Andar | antes do merge | `andar` |
| Precisão do GPS | antes do merge | `precisao_m` |
| **Qualidade** | **depois do merge** | `classificacao` da célula |

**A ordem não é detalhe de implementação — ela muda o resultado.**

Os quatro primeiros escolhem *quais pontos participam* do merge, então rodam
antes. Já o filtro de qualidade tem de rodar **depois**: se ele removesse os
pontos verdes antes da apuração, uma célula com 5 verdes e 2 vermelhos passaria
a ter só os 2 vermelhos e seria pintada de vermelho — o mapa inventaria uma zona
morta que não existe.

Aplicado depois, ele apenas **esconde células já apuradas**. "Mostrar só o
vermelho" vira o modo de caçar zona morta, e "só o cinza" mostra onde não há
cobertura alguma. Os filtros se combinam (E lógico): *Maria + 08h-09h + 1º andar
+ só vermelho* é uma pergunta legítima.

---

## 12. Campanhas de campo

Registro do que cada ida ao campus mediu. É a evidência de que uma correção
funcionou — sem a linha de base anterior, "melhorou" não é afirmação verificável.

### #1 — 06/08/2026 · v0.2.0 · 24 pontos

Primeira ida ao campus. Dados em
[`dados/campo/campanha-01-20260806.csv`](dados/campo/campanha-01-20260806.csv),
22 colunas (anterior à medição multi-AP).

Cinco sessões curtas entre 09h34 e 12h08, cobrindo térreo (8 pontos), 1º andar
(14) e escadas (2).

| `resultado_teste` | Pontos | |
|---|---|---|
| `SEM_WIFI` | 20 (83%) | → CINZA |
| `ERRO_REDE` | 4 (17%) | → VERMELHO |
| latência preenchida | **0 linhas** | |

**Nenhuma medição de rede funcionou.** Dois bugs simultâneos, ambos descritos em
§1.1: cleartext HTTP bloqueado e identidade da rede redigida no Android 12+.

Dado aproveitável apesar dos bugs, e é o que dimensionou a medição multi-AP: o
celular **visitou 1 BSSID** (`b0:48:7a:b7:ad:38`, rede `IFSPB-307`) enquanto ouvia
**mediana de 7 APs por ponto** — nenhum ponto ouviu menos de 3, e alguns ouviram
9. Fator **~7×** entre o que era audível e o que foi medido.

O app da época gravava só a *contagem* de APs, não quais nem se eram abertos; a
lacuna foi fechada pelas 8 colunas novas da v0.3.0.

> O arquivo exportado do aparelho continha ainda 2 pontos de um teste doméstico da
> noite anterior, em outra rede e outro endereço. Foram removidos: não são campanha
> de campo, e é a diferença entre "26 pontos, 77% `SEM_WIFI`, 2 BSSIDs" — os
> números que circularam antes — e os corretos acima. O CSV versionado é o do
> campus, e serve também de fixture de retrocompatibilidade de 22 colunas para o
> dashboard.

### #2 — 10/08/2026 · v0.3.x · correção confirmada

Foram feitos dois percursos no mesmo aparelho. O primeiro arquivo,
[`sniffer_rene_20260810_105951.csv`](dados/campo/sniffer_rene_20260810_105951.csv),
ainda usa o contrato antigo de 22 colunas: 35 pontos no térreo, 25 associados,
nenhuma latência e nenhuma resposta `OK`. Ele preserva a falha da versão que ainda
estava instalada e não deve ser usado como evidência da correção.

Após atualizar o aplicativo, o arquivo
[`sniffer_rene_20260810_112327.csv`](dados/campo/sniffer_rene_20260810_112327.csv)
registrou 54 pontos entre 11h13 e 11h23, cobrindo térreo, escadas e 1º andar.

| Evidência | Resultado |
|---|---:|
| Pontos com `wifi_conectado=true` | **54 de 54** |
| `resultado_teste=OK` e latência preenchida | **33 de 54** |
| APs abertos distintos em `redes_abertas_detalhe` | **20** |
| BSSIDs aos quais o aparelho se associou | **8** |
| Experiência | 24 amarelos · 30 vermelhos |
| Alcançável | 16 verdes · 17 amarelos · 21 vermelhos |
| Pontos em que as duas camadas divergem | **23 de 54** |
| Precisão GPS ≤ 20 m | **53 de 54** |

Os dados confirmam que a identidade Wi-Fi deixou de ser redigida, o teste HTTP
passou a alcançar a rede e a camada Alcançável reconhece APs com internet. A
divergência entre as camadas apareceu em 43% dos pontos, que é um achado útil para
a discussão em aula: a rede usada pelo aparelho nem sempre era a melhor opção
aberta audível.

Houve também uma verificação paralela relatada em campo: `IFPB-INFO5` respondeu
entre 16 e 248 ms e `IFSPB-307` em torno de 40 ms. Ela confirma saída para a
internet nessas redes, mas não substitui os valores do CSV, pois não foi produzida
pelo mesmo ciclo de medição do aplicativo.

### #3 — próxima validação de campo · v0.4.0

A fila guiada e o histórico `REDE` passaram por testes automatizados e inspeção
visual, mas ainda precisam de um percurso real. Conferir:

1. alerta somente após duas leituras de AP aberto com RSSI ≥ -70 dBm;
2. no máximo três candidatos, 20 s por AP e 60 s no total;
3. retorno imediato à caminhada mesmo quando nem todos associam;
4. BSSID testado não reaparece ao voltar ao local na mesma hora;
5. mudança de hora torna o AP elegível novamente;
6. exportação contém linhas `PONTO` e `REDE` sem aumentar votos no mapa;
7. relatório do dashboard distingue teste direto, presunção por SSID, falta de
   associação, falta de internet, intermitência e rede não testada.
