# Configuração dos aparelhos antes da coleta

Guia para preparar os celulares dos alunos antes da prática de site survey.

Escolha o arquivo do fabricante do aparelho:

| Fabricante | Arquivo |
|---|---|
| Xiaomi / Redmi / POCO (MIUI e HyperOS) | [guia-xiaomi.md](guia-xiaomi.md) |
| Samsung (One UI) | [guia-samsung.md](guia-samsung.md) |
| Motorola (Moto G e afins) | [guia-motorola.md](guia-motorola.md) |

> **Os nomes dos menus mudam entre versões.** Se um caminho descrito não existir no
> aparelho, use a **busca das Configurações** (a lupa no topo) e procure pelo termo
> em **negrito** de cada passo. O termo costuma sobreviver mesmo quando o caminho
> muda.

---

## Parte 1 — Vale para todos os aparelhos

Estes três passos independem do fabricante e são obrigatórios. Sem eles o app não
coleta nada.

### 1.1 Instalar o APK

O arquivo é `sniffer-0.4.0-release.apk`.

Ao abrir o arquivo, o Android vai avisar que a origem é desconhecida e oferecer um
botão para permitir. É esperado: o app não vem da Play Store.

> Se algum aluno tiver uma versão **de teste** instalada antes (o ícone aparece
> como "SnIFfer" duplicado, ou o app foi instalado por cabo), desinstale a antiga
> primeiro. Atualizar por cima da versão oficial anterior é seguro e **preserva os
> dados já coletados**.

### 1.2 Permissão de localização — **Precisa**

Na primeira abertura o app pede a permissão. Ao aparecer o diálogo:

- Escolha **"Ao usar o app"**
- E confirme que a opção marcada é **"Preciso"**, e não "Aproximado"

Com "Aproximado" o Android não entrega **nem o GPS nem o sinal do Wi-Fi**, e o app
fica sem medir nada. Ele avisa na tela quando isso acontece.

Se a permissão foi negada por engano, o app mostra um cartão laranja com um botão
que leva direto à tela certa.

### 1.3 Localização do aparelho ligada

O interruptor geral do sistema, na aba de atalhos (arraste a tela de cima para
baixo) ou em **Configurações → Localização**.

O app detecta quando está desligado e mostra um aviso com botão para ativar.

### 1.4 Controle de Wi-Fi — confira que está ligado

É a permissão que autoriza o app a **sugerir redes** ao Android. Com ela, o sistema
pode circular sozinho entre redes abertas durante a caminhada e também receber o
foco da validação guiada. A decisão final de associação continua sendo do Android.

**Ela já vem concedida na instalação** — este passo é conferência, não ativação. O
motivo de estar aqui é o passo 1.5: um toque errado a remove, e aí é preciso saber
onde religar. O caminho exato varia por fabricante e está no guia de cada um.

### 1.5 A notificação de sugestão de redes — **aceite**

Na primeira coleta o Android pede autorização para o app sugerir redes:

- **Android 11 ou mais novo:** um **diálogo**, se o app estiver aberto na tela; uma
  **notificação**, se estiver em segundo plano.
- **Android 10:** sempre uma **notificação**, com o app aberto ou não.

**Recusar não é neutro.** Ao tocar em negar, o Android **retira do app a permissão
de controle de Wi-Fi** (`CHANGE_WIFI_STATE`), e todas as tentativas seguintes de
sugerir rede falham. A coleta continua rodando, mas só a rede em que o celular já
estiver será medida — e a camada Alcançável fica pobre justamente onde havia mais
rede para descobrir.

**Dá para desfazer sem reinstalar.** Basta religar o Controle de Wi-Fi (passo 1.4)
pelo caminho do seu fabricante. O app tenta registrar as sugestões de novo a cada
**20 segundos**, então religar a permissão no meio da caminhada retoma a rotação
sozinho — não precisa parar a coleta nem reiniciar o app.

> Como o diálogo aparece com o app em primeiro plano, o momento mais provável de um
> "não" acidental é logo depois do primeiro toque em INICIAR, quando o aluno está
> olhando o mapa. Avise a turma antes de sair a campo.

---

## Parte 2 — Específico do fabricante

Os três ajustes que variam:

1. **Desativar a limitação de busca por Wi-Fi** (opções de desenvolvedor).
   Melhora a qualidade do dado: sem isso, a lista de redes vizinhas envelhece
   enquanto o aluno caminha, e a camada "Alcançável" perde precisão.

2. **Liberar o app do gerenciador de bateria.**
   O mais importante. A coleta roda de 20 a 40 minutos, muitas vezes com a tela
   apagada, e vários fabricantes encerram serviços em segundo plano por conta
   própria. Se isso acontecer no meio da caminhada, os pontos já gravados ficam
   salvos, mas a rota termina incompleta.

3. **Onde fica o Controle de Wi-Fi.** A tela existe em todos, com nomes e caminhos
   diferentes. É o conserto do passo 1.5.

Siga o arquivo do seu fabricante.

---

## Parte 3 — Conferência antes de sair para o campus

Marque cada item no próprio aparelho:

- [ ] App abre e mostra o mapa do campus
- [ ] Não há cartão laranja de aviso no topo da tela
- [ ] **Controle de Wi-Fi** ligado para o SnIFfer (passo 1.4)
- [ ] O celular está conectado a **uma** rede Wi-Fi da escola (ver abaixo)
- [ ] Ao tocar **INICIAR**, o botão fica vermelho escrito **PARAR**
- [ ] O visor no topo mostra um valor em **dBm** e outro em **ms**
- [ ] Depois de andar alguns metros, o contador no botão do andar **sai do zero**

### Não é preciso conectar em cada rede na mão

Isso mudou. O app **sugere ao Android** as redes abertas que ouve. O sistema pode
circular entre elas durante a caminhada, e cada troca rende uma medição nova sem
toque do aluno. A associação, porém, continua sendo decisão do Android; o app não
garante que todas serão visitadas.

Na primeira vez o Android pede autorização para o app sugerir redes. **Aceite** — o
passo 1.5 explica o que acontece se recusar, e como religar depois.

### Mas conecte a alguma rede antes de começar

**Qualquer rede serve — inclusive uma sem internet.** Não há requisito de a rede
inicial funcionar.

Conectar numa rede sem internet é produtivo: o app registra que aquela rede não
entrega, e isso é dado tão válido quanto o contrário. Começar sem associação é
menos útil: a camada Experiência fica cinza até o Android conectar a algum AP.
Não dependa da fila guiada para dar a partida.

A conexão inicial só dá a partida. Daí em diante o sistema assume.

### Se aparecer `--` no lugar dos milissegundos

O traço significa que não houve uma latência válida naquela leitura. Pode ser
timeout, portal cativo, erro de rede ou ausência momentânea de associação. Abra o
visor para ver o resultado. Não tente transformar o traço em um número: essa
falha também é evidência da coleta.

Siga andando normalmente.

### O app não usa a internet do celular

Ele não baixa mapa, não envia nada e não consulta servidor nenhum — o mapa do
campus vem embutido e os CSVs ficam no aparelho.

O único acesso à rede é o teste de conectividade, e ele **é a medição**: sai
obrigatoriamente pela interface Wi-Fi. Não consome dados móveis nem depende deles.

### Os dados móveis podem ficar ligados

**Podem, e é o recomendado.** O teste é amarrado à interface Wi-Fi, então mesmo
que o Android esteja usando o 4G para todo o resto, a medição continua sendo do
Wi-Fi da escola.

Deixar ligado tem uma vantagem prática: ao entrar numa rede aberta sem internet, o
aluno mantém WhatsApp e o resto funcionando, em vez de ficar sem nada e
interromper a coleta para resolver isso.

Desligar também não quebra nada — é escolha de cada um.

---

## Durante a coleta

- Selecione o **pavimento** na coluna da esquerda (`3A 2A 1A T E`) e mantenha
  atualizado ao trocar de andar.
- **Confira o contador de vez em quando.** Se ele zerar, o sistema encerrou o app
  e a caminhada precisa recomeçar — o app não reinicia sozinho, de propósito.
- Fora da validação guiada, **não fique trocando de rede na mão**. Deixe o sistema
  fazer o roaming e toque no visor do topo para acompanhar as redes abertas,
  incluindo as não testadas.
- Quando aparecer **Redes abertas fortes por validar**, só pare se o local for
  seguro e não bloquear a circulação. O alerta exige duas leituras seguidas com
  RSSI de pelo menos -70 dBm e mostra no máximo três APs.
- Toque **Validar por até 1 min** para acompanhar a fila. Cada AP recebe até 20 s
  e o limite total é 60 s. O botão **Abrir Wi-Fi** permite acompanhar ou ajudar a
  associação; depois volte ao SnIFfer. O Android ainda pode não conectar.
- **Não associou** não significa "sem internet". Significa apenas que o Android
  não conectou àquele BSSID no tempo da fila.
- Se não puder parar, toque **Agora não**. O app pode lembrar novamente depois de
  3 minutos. Também é possível **Encerrar** a fila e seguir andando.
- Não espere testar todas as redes. Ao atingir o limite, continue a rota. Se o
  trio voltar ao local na mesma data e hora, os BSSIDs já testados permanecem
  salvos; ao mudar a hora, tornam-se elegíveis para uma nova faixa.
- Ao terminar, toque **PARAR** e depois o botão de exportar (canto superior
  direito). O app pede seu nome e grava na pasta **Downloads** um CSV com os
  pontos do mapa e o histórico consolidado das redes abertas.
