# Guia — Motorola (Moto G, Moto E, Edge)

Aplica-se a aparelhos Motorola, que usam Android próximo do original com poucos
acréscimos.

Antes de começar, faça a **Parte 1** do [README](README.md) (instalar o APK,
permissão de localização Precisa, localização do aparelho ligada).

> **É o fabricante mais fácil dos três.** O Android original é bem menos agressivo
> em matar apps que MIUI e One UI, e os caminhos de menu são os padrão.

---

## Passo 1 — Desativar a limitação de busca por Wi-Fi

Melhora a precisão da camada "Alcançável". Exige as opções de desenvolvedor.

### 1.1 Liberar as opções de desenvolvedor

1. **Configurações → Sobre o telefone**
2. Toque **7 vezes seguidas** em **Número da versão**
3. Digite o PIN/senha do aparelho, se pedir
4. Aparece *"Agora você é um desenvolvedor"*

### 1.2 Desativar a limitação

1. **Configurações → Sistema → Opções do desenvolvedor**
2. Role até a seção de **rede**
3. Localize **Limitação de busca por Wi-Fi** e **DESATIVE**

Em algumas versões aparece como *"Wi-Fi scan throttling"*.

---

## Passo 2 — Liberar o app do gerenciador de bateria

1. **Configurações → Apps**
2. **Ver todos os apps** → procure e abra **SnIFfer**
3. Toque em **Bateria**
4. Escolha **Irrestrito**

As três opções que costumam aparecer são *Irrestrito*, *Otimizado* e *Restrito*.
Precisa ser **Irrestrito** — "Otimizado" ainda permite que o sistema encerre o
serviço numa caminhada longa com a tela apagada.

---

## Passo 3 — Conferir os recursos da Motorola

A Motorola acrescenta poucos gerenciadores próprios, mas vale checar dois:

### Bateria adaptável

1. **Configurações → Bateria → Bateria adaptável**
2. Se estiver ligada, não é obrigatório desativar — mas é a primeira suspeita se
   a coleta parar sozinha

### Modo de economia de bateria

Confirme que **não** está ativo durante a coleta. Ele limita atividade em segundo
plano de forma geral e ignora a configuração do Passo 2.

Fica em **Configurações → Bateria → Economia de bateria**, ou no atalho rápido da
aba de notificações (ícone de pilha).

> Atenção ao **acionamento automático**: muitos aparelhos ligam a economia sozinhos
> quando a bateria cai abaixo de 15% ou 20%. Peça aos alunos que saiam para a
> coleta com o celular **acima de 30%**.

---

## Passo 4 — Onde fica o Controle de Wi-Fi

É o caminho padrão do Android, sem alteração da Motorola:

1. **Configurações → Apps**
2. **Acesso especial a apps**
3. **Controle de Wi-Fi**
4. Confirme que o **SnIFfer** está **ligado**

Em algumas versões *Acesso especial a apps* está atrás de **Configurações → Apps →
Avançado**. Se não achar, use a busca das Configurações por **"acesso especial"**.

Você não precisa mexer aqui agora — a permissão já vem ligada. Guarde o caminho:
é o conserto se alguém recusar a notificação de sugestão de redes (passo 1.5 do
[README](README.md)).

---

## Conferência final

- [ ] Opções de desenvolvedor liberadas
- [ ] **Limitação de busca por Wi-Fi** desativada
- [ ] SnIFfer com bateria **Irrestrito**
- [ ] Economia de bateria **desligada** e aparelho acima de 30%
- [ ] **Controle de Wi-Fi** ligado para o SnIFfer
- [ ] Checklist da Parte 3 do [README](README.md) concluído

---

## Se a coleta parar sozinha no meio

Sintoma: o contador no botão do andar volta a zero, ou o app fecha.

O sistema encerrou o processo. **O app não reinicia sozinho** — foi decisão de
projeto, porque reiniciar automaticamente apagava a caminhada anterior daquela
faixa horária.

O que fazer, nesta ordem:
1. Confirme que a bateria do app está mesmo em **Irrestrito**
2. Verifique se a economia de bateria não ligou sozinha por bateria baixa
3. Desative a **Bateria adaptável**
4. Toque INICIAR de novo e refaça o trecho
