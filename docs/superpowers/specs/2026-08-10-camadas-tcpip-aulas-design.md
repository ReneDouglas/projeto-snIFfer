# Da onda ao servidor: design das aulas sobre camadas TCP/IP

## Contexto

O SnIFfer transforma medições de Wi-Fi em mapas e relatórios. A primeira aula do
projeto apresenta RSSI, latência, SSID, BSSID, roaming e classificação. Este novo
material deve ligar esses conceitos ao modelo TCP/IP conhecido pelos alunos, sem
repetir a primeira aula nem aprofundar protocolos além do necessário.

O material será usado em duas aulas de aproximadamente 50 minutos:

1. antes da coleta, para preparar o olhar dos alunos;
2. depois da coleta, para interpretar dados reais e formular diagnósticos.

As duas aulas ficarão em um único HTML independente e em um único PDF.

## Objetivos de aprendizagem

Ao final dos dois módulos, o aluno deverá conseguir:

- explicar que uma experiência de internet depende de várias camadas;
- relacionar rádio, RSSI, AP, SSID, BSSID e associação ao acesso à rede;
- relacionar IP e roteamento à camada Internet;
- explicar, em nível introdutório, o papel de TCP e portas no transporte;
- reconhecer HTTP 204 como uma resposta da camada de Aplicação;
- entender que a latência registrada pelo SnIFfer é de ponta a ponta e não isola
  uma camada;
- usar RSSI, resultado do teste, BSSID e classificações como evidências;
- diferenciar evidência, hipótese e comprovação;
- propor um teste adicional antes de afirmar a causa de uma falha.

## Delimitação conceitual

O material usará o modelo TCP/IP como referência principal:

| Parte da jornada | Modelo TCP/IP | Conceitos do projeto |
|---|---|---|
| Rádio e enlace Wi-Fi | Acesso à Rede | sinal, RSSI, AP, SSID, BSSID, associação e roaming |
| Entrega entre redes | Internet | IP, interface Wi-Fi, gateway e roteamento |
| Comunicação fim a fim | Transporte | TCP, porta e entrega confiável, sem detalhar janela ou controle de congestionamento |
| Pedido e resposta | Aplicação | HTTP, resposta 204 e noção breve de DNS quando pertinente |

A Física e o Enlace serão explicados como partes do acesso à rede. A aula os
nomeará para conectar ao vocabulário técnico, mas não misturará modelos como se
fossem equivalentes. A camada de Enlace é a camada adicional mais diretamente
relacionada ao SnIFfer. Transporte participa do teste, porém o aplicativo não
mede o desempenho do TCP isoladamente.

## Estrutura do material

Título: **Da onda ao servidor — como as camadas fazem a rede funcionar**

O documento terá 20 slides, com índice que permite abrir qualquer
módulo diretamente. Cada módulo terá capa própria e marcador persistente:
`ANTES DO CAMPO` ou `DEPOIS DO CAMPO`.

### Módulo 1: antes da coleta

Tempo total: 50 minutos.

| Slide | Conteúdo | Função pedagógica |
|---|---|---|
| 1 | Capa e pergunta: “Wi-Fi cheio garante internet?” | Recuperar a provocação da primeira aula |
| 2 | O mapa simplificado do modelo TCP/IP | Ativar conhecimento prévio sem exigir memorização |
| 3 | Visão geral da jornada celular → servidor | Criar a narrativa que organiza o módulo |
| 4 | Acesso à Rede: rádio, RSSI e obstáculos | Relacionar o meio físico ao dado coletado |
| 5 | Acesso à Rede: AP, SSID, BSSID e associação | Mostrar o papel do Enlace e do roaming |
| 6 | Internet: IP, gateway e roteamento | Explicar como o pedido sai do campus |
| 7 | Transporte e Aplicação: TCP, porta e HTTP 204 | Dar o mínimo necessário para entender o teste |
| 8 | O que a latência do SnIFfer realmente inclui | Evitar atribuir a medição a uma única camada |
| 9 | Simulação “Onde o caminho quebrou?” | Exercitar associação entre sintomas e hipóteses |
| 10 | Preparação para o campo e desafio de saída | Transformar conceitos em perguntas de observação |

Distribuição sugerida: 5 minutos de provocação, 15 de jornada, 15 de simulação,
10 de preparação e 5 de fechamento.

### Módulo 2: depois da coleta

Tempo total: 50 minutos.

| Slide | Conteúdo | Função pedagógica |
|---|---|---|
| 11 | Capa: “Agora temos evidências” | Marcar a mudança da previsão para a investigação |
| 12 | Evidência, hipótese e comprovação | Impedir diagnósticos precipitados |
| 13 | Como ler mapa e relatório no dashboard | Preparar a análise coletiva |
| 14 | Caso A: RSSI forte com timeout | Mostrar que sinal forte não garante internet |
| 15 | Caso B: RSSI fraco com HTTP 204 | Separar alcance de disponibilidade |
| 16 | Caso C: Experiência vermelha e Alcançável verde | Discutir escolha de AP, rede alternativa e roaming |
| 17 | Caso D: AP audível que não associou | Distinguir ausência de associação de falta de internet |
| 18 | Simulação “Plantão da rede” | Construir diagnóstico em grupo |
| 19 | Laboratório com os CSVs reais da turma | Aplicar o roteiro ao dashboard do projeto |
| 20 | Por que saber redes importa + saída | Ligar o conteúdo a estudo, trabalho e cidadania digital |

Distribuição sugerida: 5 minutos de retomada, 10 de leitura orientada, 20 de
casos, 10 de diagnóstico em grupo e 5 de fechamento.

## Simulações e exemplos

### Jornada da requisição

Uma sequência visual permite avançar por celular, rádio, AP, gateway, Internet,
TCP e servidor HTTP. Cada etapa revela:

- a camada ou parte do modelo;
- o que ela fornece;
- um exemplo de falha;
- qual dado do SnIFfer pode ajudar.

### Onde o caminho quebrou?

Quatro cenários curtos apresentam um sintoma e três escolhas de camada. Após a
escolha, o slide revela uma análise com três campos: `EVIDÊNCIA`, `HIPÓTESE` e
`PRÓXIMO TESTE`. Mais de uma hipótese pode ser aceitável quando os dados não
isolam a causa.

### Plantão da rede

Casos simulados apresentam RSSI, latência, resultado do teste, BSSID, camada
Experiência e camada Alcançável. Os grupos devem:

1. identificar as camadas possivelmente envolvidas;
2. citar o dado que sustenta a hipótese;
3. apontar uma limitação da medição;
4. propor um teste adicional.

Os valores simulados serão identificados como `EXEMPLO DIDÁTICO`. O material não
os apresentará como dados coletados no campus.

### Laboratório com dados reais

O slide 19 não embutirá um resultado fixo. Ele orientará o professor a carregar
os CSVs produzidos pela turma e conduzir três perguntas:

1. Onde as camadas Experiência e Alcançável divergem?
2. Quais APs foram testados diretamente e quais foram apenas presumidos?
3. Qual conclusão é sustentada pelos dados e qual teste ainda falta?

## Direção visual

O material manterá parentesco visual com
`docs/aula-redes/sniffer-conceitos-wifi.html`, mas terá identidade própria baseada
na metáfora de percurso e estações.

- Acesso à Rede: verde;
- Internet: azul;
- Transporte: laranja;
- Aplicação: violeta;
- evidência confirmada: verde;
- hipótese ou atenção: amarelo;
- falha observada: vermelho;
- ausência de evidência: cinza.

Diagramas, caminhos, cartões de casos e miniaturas do dashboard serão compostos
com HTML, CSS e SVG. Não haverá dependência de imagens ou bibliotecas externas.

## Interação e apresentação

O HTML será autônomo e funcionará offline. Ele terá:

- navegação anterior/próximo, índice e salto entre módulos;
- teclado, indicadores de progresso e foco visível;
- respostas reveláveis e botão de reinício nas simulações;
- notas do professor com tempo, pergunta sugerida e resposta esperada;
- suporte a `prefers-reduced-motion`;
- modo de visão geral;
- impressão em A4 paisagem.

Na apresentação, as respostas ficam ocultas. No PDF, respostas e notas do
professor ficam visíveis para que o arquivo sirva como material de consulta.

## Arquivos

- `docs/aula-redes/sniffer-camadas-tcpip.html`
- `docs/aula-redes/sniffer-camadas-tcpip.pdf`

Os arquivos da primeira aula não serão substituídos.

## Fora do escopo

- decorar as sete camadas do modelo OSI;
- cabeçalhos binários, three-way handshake detalhado ou controle de congestionamento;
- cálculo de sub-redes;
- análise de pacotes em Wireshark;
- afirmar que uma cor ou um timeout identifica sozinho a camada com falha;
- integrar o HTML diretamente ao banco ou ao dashboard.

## Critérios de aceitação

1. Um único HTML contém os dois módulos e funciona sem rede.
2. O PDF tem todas as páginas em A4 paisagem, sem cortes.
3. Cada módulo cabe em aproximadamente 50 minutos conforme as notas.
4. O material usa corretamente o modelo TCP/IP e explica o papel do Enlace.
5. O teste do SnIFfer aparece como HTTP sobre TCP e IP pela interface Wi-Fi.
6. A latência é descrita como medição de ponta a ponta.
7. As simulações distinguem evidência, hipótese e próximo teste.
8. Exemplos simulados são rotulados e os dados reais ficam reservados ao laboratório.
9. Navegação, teclado, foco, contraste e redução de movimento são verificados.
10. A primeira aula permanece inalterada.

## Verificação prevista

- inspeção dos 20 slides nas resoluções 1440×900 e 1280×720;
- teste de todas as escolhas, revelações, reinícios e saltos entre módulos;
- varredura de IDs duplicados e atributos de acessibilidade;
- impressão e inspeção visual de todas as páginas do PDF;
- conferência textual dos conceitos contra o comportamento documentado do SnIFfer;
- verificação de que o HTML não depende de recursos externos.
