# SnIFfer

App Android de site survey Wi-Fi para a pratica de redes do IFPB Campus
Cajazeiras. Coleta sinal + latencia georreferenciados e exporta CSV para o
dashboard web.

O contrato de dados, a matriz de decisao e as decisoes de arquitetura estao em
**[CONTEXTO.md](CONTEXTO.md)** -- e a fonte da verdade do projeto.

## Monorepo

```
SnIFfer/
├── app/        aplicativo Android (Kotlin + Compose)
├── web/        dashboard mergeador de CSVs e relatório de redes abertas
├── scripts/    comandos de build em Node
├── dados/      GeoJSON do campus e rota de teste
└── dist/       APKs gerados (fora do controle de versao)
```

## Comandos

```bash
# Android
npm run apk:release    # APK assinado, para distribuir aos alunos
npm run apk:debug      # APK de desenvolvimento
npm run apk:install    # instala o debug num aparelho conectado
npm run android:test   # testes unitarios do aplicativo
npm run android:clean
npm run keystore       # gera a chave de assinatura (so na primeira vez)

# Dashboard
npm run web:dev        # servidor de desenvolvimento
npm run web:build      # pagina estatica em web/dist/
npm run web:build:public # site anonimizado, pronto para a branch gh-pages
npm run test --workspace web

# Dados de exemplo para testar o dashboard sem ir ao campus
node scripts/exemplos.mjs
```

Os APKs saem em `dist/` com o nome versionado. A release atual e
`sniffer-0.4.0-release.apk`.

SHA-256 da release 0.4.0:
`d3f09bd95312bded7771b66b371eafe49d5d8b52801c1363bbeccf535efdb564`.

Os scripts resolvem o JDK sozinhos: o JDK do sistema costuma ser mais novo do que
o AGP aceita, entao `scripts/jdk.mjs` procura um JDK 17-21 (o JBR que vem com o
Android Studio serve) e so entao chama o wrapper do Gradle. Nao e preciso
exportar `JAVA_HOME` na mao.

Pelo Android Studio tambem funciona normalmente -- ele usa o proprio JBR.

## Assinatura do APK

O release e assinado com uma chave local, gerada por `npm run keystore`:

| Arquivo | Conteudo |
|---|---|
| `keystore/sniffer-release.jks` | chave RSA 4096, valida por 30 anos |
| `keystore.properties` | senhas e alias (permissao 600) |

**Os dois estao no `.gitignore` e nunca devem ser versionados.** Faca backup
deles fora do projeto: sem a chave original, os alunos precisam **desinstalar** o
app para receber qualquer atualizacao -- o Android recusa atualizar um APK
assinado por outra chave.

Se outro professor precisar gerar a mesma release, compartilhe os dois arquivos
somente por armazenamento privado e criptografado, com a senha por um canal
separado. Quem obtiver a chave e a senha pode assinar uma atualizacao que o
Android reconhecera como legitima; por isso ela nao acompanha o codigo publico.

`npm run apk:release` gera a chave se ela nao existir, aborta se o APK sair sem
assinatura, e confirma a assinatura com `apksigner` ao final.

### Debug e release convivem

O debug usa `applicationId` com sufixo `.debug`, entao os dois se instalam no
mesmo aparelho sem conflito:

| Variante | Package | Tamanho |
|---|---|---|
| release | `br.edu.ifpb.sniffer` | 2,7 MB (R8 + shrink) |
| debug | `br.edu.ifpb.sniffer.debug` | 57 MB |

A versao vai no nome do arquivo (`sniffer-0.4.0-release.apk`), lida do
`versionName` em `app/build.gradle.kts`. Suba `versionCode` junto ao publicar uma
atualizacao: sem isso o Android recusa instalar por cima.

Se voce instalou uma versao de debug **anterior** a essa mudanca, ela ocupa o
package sem sufixo e o release falha com `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.
Desinstale-a uma vez (`adb uninstall br.edu.ifpb.sniffer`) e o problema nao volta.

## Estrutura

```
app/src/main/java/br/edu/ifpb/sniffer/
├── SnifferApp.kt              container de dependencias
├── dados/
│   ├── modelo/Modelo.kt       enums: Classificacao, ResultadoTeste, Andar
│   ├── local/                 Room: pontos, historico de APs e baldes horarios
│   └── prefs/                 DataStore: nome do aluno e id do dispositivo
├── coleta/
│   ├── Classificador.kt       matriz 3x3 + CINZA
│   ├── PoliticaValidacao.kt   alerta, fila, limites e intervalo de repeticao
│   ├── WifiFonte.kt           AP conectado + melhor vizinho (delta sticky)
│   ├── TesteConectividade.kt  HTTP 204 pela Network do Wi-Fi
│   ├── LocalizacaoFonte.kt    GPS via FusedLocationProvider
│   ├── RedeWifiObservador.kt  mantem viva a referencia a Network do Wi-Fi
│   ├── EstadoColeta.kt        ponte servico <-> UI, alerta e progresso da fila
│   └── ColetaService.kt       foreground service, loop 4s, filtro 3 m, baldes
├── mapa/
│   ├── CampusGeoJson.kt       parser do GeoJSON em assets
│   ├── Projecao.kt            graus -> pixels; modo campus e modo livre
│   └── MapaCampus.kt          Canvas: mapa, pincel, escala, grade
├── exportacao/ExportadorCsv.kt  CSV misto de pontos e historico de redes
└── ui/MapaScreen.kt           tela cheia: bandeiras, visor, historico, export

app/src/main/assets/campus.geojson     mapa offline empacotado no APK
dados/campus-ifpb-cajazeiras.geojson   mesmo arquivo, para o dashboard web
dados/rota-teste-campus.gpx            caminhada de 571 m para o emulador
```

## Preparar os aparelhos dos alunos

Guias passo a passo por fabricante em
[`docs/configuracao-aparelhos/`](docs/configuracao-aparelhos/README.md) --
Xiaomi/MIUI, Samsung/One UI e Motorola. Cobrem permissoes, opcoes de
desenvolvedor e, principalmente, liberar o app do gerenciador de bateria, que e o
que decide se a coleta chega ao fim.

## Material de aula

- [`sniffer-conceitos-wifi.html`](docs/aula-redes/sniffer-conceitos-wifi.html):
  apresentação interativa com navegação, respostas reveláveis e notas do professor
- [`sniffer-conceitos-wifi.pdf`](docs/aula-redes/sniffer-conceitos-wifi.pdf):
  12 páginas em A4 paisagem para apresentação e consulta
- [`sniffer-camadas-tcpip.html`](docs/aula-redes/sniffer-camadas-tcpip.html):
  duas aulas interativas de 50 minutos, antes e depois da coleta, ligando o
  SnIFfer às camadas Acesso à Rede, Internet, Transporte e Aplicação
- [`sniffer-camadas-tcpip.pdf`](docs/aula-redes/sniffer-camadas-tcpip.pdf):
  20 páginas em A4 paisagem, com respostas das simulações e notas do professor

## Uso em campo

1. Conceder a permissao de localizacao **precisa** -- sem ela o Android nao
   entrega nem GPS nem RSSI.
2. Conectar o celular no Wi-Fi da escola manualmente.
3. Escolher o pavimento na bandeira lateral (`3A 2A 1A T E`) e tocar INICIAR.
4. Caminhar. O mapa vai sendo pintado com a cor da qualidade em tempo real.
5. Quando surgir o alerta de redes fortes ainda não testadas, o trio decide se
   pode parar em segurança e toca em **Validar por até 1 min**. A fila tenta no
   máximo 3 APs, por até 20 segundos cada. O Android ainda decide a associação.
6. Ao terminar, PARAR e tocar em exportar (canto superior direito). O app pede o
   nome e grava o CSV na pasta Downloads.

O visor no topo mostra RSSI, latencia e a cor do momento; tocando nele abre o
painel completo, que avisa sobre *sticky client* e GPS impreciso.

O botao de historico lista as faixas horarias ja coletadas. Dentro de cada faixa
e pavimento, so a caminhada mais recente fica salva. O historico de redes abertas
fica separado dos pontos e continua valido no mesmo dia e hora, mesmo se o trio
parar a coleta ou voltar ao lugar. Ele não cria votos extras no mapa.

## Testar fora do campus

Ao sair da area do campus, o mapa troca sozinho para o **modo livre**: grade
metrica de 10 m centrada em voce. Pintura, pavimentos e historico funcionam
igual, sem nenhuma dependencia de rede.

No emulador, use `Extended Controls (...) -> Location -> Routes -> Import
GPX/KML` com `dados/rota-teste-campus.gpx`. Injete tambem um ponto inicial em
`-6.8900610, -38.5445269` para o primeiro fix chegar.

## Mapa offline

62 feicoes extraidas da API oficial do OpenStreetMap (`way/554958596`), incluindo
os 13 predios -- 11 nomeados (Bloco 2 ao 8, Bloco 4-A, Direcao, Auditorio e
Biblioteca). Desenhado direto num Canvas do Compose: sem tiles, sem servidor,
sem internet.

Licenca ODbL 1.0 -- exibir "(c) colaboradores do OpenStreetMap" no mapa.

## Dashboard (web/)

Pagina estatica, sem backend e sem banco de dados. Os CSVs sao arrastados para
dentro do navegador, o merge acontece em memoria e **nada e enviado a servidor
nenhum** -- o que tambem resolve a questao de dado de aluno fora do seu controle.

```bash
npm run web:dev      # http://localhost:5173
npm run web:build    # web/dist/ roda ate abrindo o index.html do disco
```

O que ele faz:

- junta os CSVs de todos os alunos numa grade métrica de 3 m
- resolve conflito na mesma celula pela maioria; empate **rebaixa** a
  classificacao (VERDE+AMARELO = AMARELO)
- filtra por **qualidade, aluno, faixa horaria, pavimento e precisao do GPS**
- mostra a apuracao: celulas por cor, amostras usadas, alunos e quantos empates
  foram rebaixados
- passar o mouse numa celula mostra a votacao que a decidiu
- recalcula a camada Alcançável quando um AP recebe veredito mais tarde na mesma
  data e faixa horária
- consolida APs detectados, testados diretamente, presumidos pelo SSID, sem
  associação, sem internet, intermitentes e não testados

Arquivos antigos, contendo apenas pontos, continuam aceitos. Na exportação da
v0.4.0, linhas `PONTO` alimentam o mapa e linhas `REDE` alimentam o relatório e a
reavaliação da camada Alcançável; uma parada para validar não cria amostras
artificiais no mapa.

### Versao publica

`npm run web:build:public` le somente os CSVs cumulativos locais em
`dados/campo/relatorios-campo-alunos/`, elimina duplicatas e gera um conjunto
derivado em `web/src/dados/campanha-publica.json`. O arquivo publico nao contem
nomes, identificadores de aparelho, sessoes, nomes de CSV nem horarios exatos.
Nesse modo, o dashboard abre com a campanha carregada e esconde upload, filtro e
detalhes por aluno. Os CSVs originais estao no `.gitignore` e nao sao publicados.

O conteudo de `web/dist/` pode ser enviado diretamente para uma branch
`gh-pages`; nao e necessario servidor, banco de dados ou workflow de CI/CD.

**A ordem dos filtros e parte da regra.** Aluno, hora, pavimento e precisao
escolhem quais pontos entram na apuracao (antes do merge). Qualidade esconde
celulas ja apuradas (depois do merge) -- se rodasse antes, pedir "somente
vermelho" numa celula de 5 verdes e 2 vermelhos deixaria so os 2 vermelhos e o
mapa inventaria uma zona morta. Ha teste travando esse comportamento.

### Testar sem ir ao campus

```bash
node scripts/exemplos.mjs   # gera 3 CSVs em dados/exemplos/
```

Tres alunos com rotas propositalmente cruzadas, em duas faixas horarias e dois
pavimentos, com dois APs ficticios gerando gradiente de qualidade. Arraste a
pasta inteira para o dashboard.
