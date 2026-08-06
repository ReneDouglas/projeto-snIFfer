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

O arquivo é `sniffer-0.3.0-release.apk`.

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

---

## Parte 2 — Específico do fabricante

Os dois ajustes que variam:

1. **Desativar a limitação de busca por Wi-Fi** (opções de desenvolvedor).
   Melhora a qualidade do dado: sem isso, a lista de redes vizinhas envelhece
   enquanto o aluno caminha, e a camada "Alcançável" perde precisão.

2. **Liberar o app do gerenciador de bateria.**
   O mais importante. A coleta roda de 20 a 40 minutos, muitas vezes com a tela
   apagada, e vários fabricantes encerram serviços em segundo plano por conta
   própria. Se isso acontecer no meio da caminhada, **o trecho coletado naquela
   faixa horária se perde**.

Siga o arquivo do seu fabricante.

---

## Parte 3 — Conferência antes de sair para o campus

Marque cada item no próprio aparelho:

- [ ] App abre e mostra o mapa do campus
- [ ] Não há cartão laranja de aviso no topo da tela
- [ ] O celular está conectado a **uma** rede Wi-Fi da escola (ver abaixo)
- [ ] Ao tocar **INICIAR**, o botão fica vermelho escrito **PARAR**
- [ ] O visor no topo mostra um valor em **dBm** e outro em **ms**
- [ ] Depois de andar alguns metros, o contador no botão do andar **sai do zero**

### Não é preciso conectar em cada rede na mão

Isso mudou. O app **sugere ao Android** todas as redes abertas que ouve, e o
sistema passa a circular entre elas sozinho durante a caminhada. Cada troca rende
uma medição nova sem nenhum toque do aluno.

Na primeira vez o Android mostra uma notificação pedindo autorização para o app
sugerir redes. **Aceite.** Se recusar, a coleta continua funcionando — só perde a
troca automática, e apenas a rede em que o celular estiver será medida.

### Mas conecte a alguma rede antes de começar

**Qualquer rede serve — inclusive uma sem internet.** Não há requisito de a rede
inicial funcionar.

Conectar numa rede sem internet é produtivo: o app registra que aquela rede não
entrega, e isso é dado tão válido quanto o contrário. O único caso improdutivo é
**não estar conectado a nada**, porque aí não há o que medir — a camada
Experiência fica cinza e nenhuma rede recebe veredito, o que deixa a camada
Alcançável vermelha em todo lugar.

A conexão inicial só dá a partida. Daí em diante o sistema assume.

### Se aparecer `--` no lugar dos milissegundos

Significa que a rede em que o celular está **não tem internet**.

**Não é erro, e não precisa ser corrigido.** É uma das coisas que o survey existe
para medir: o ponto é gravado como vermelho de propósito, e a rede fica marcada
como "sem internet" para o resto da caminhada.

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
- **Não fique trocando de rede na mão.** Deixe o sistema decidir: é assim que as
  outras redes vão sendo testadas sozinhas. Toque no visor do topo para abrir a
  lista de redes abertas ouvidas ali e ver quais já foram medidas.
- Ao terminar, toque **PARAR** e depois o botão de exportar (canto superior
  direito). O app pede seu nome e grava o arquivo na pasta **Downloads**.
