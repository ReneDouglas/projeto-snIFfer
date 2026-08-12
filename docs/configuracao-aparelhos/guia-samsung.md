# Guia — Samsung (One UI)

Aplica-se a aparelhos Samsung com **One UI**: linhas Galaxy A, M, S e Note.

Antes de começar, faça a **Parte 1** do [README](README.md) (instalar o APK,
permissão de localização Precisa, localização do aparelho ligada).

> A Samsung tem **duas** camadas de economia de bateria que precisam ser tratadas
> separadamente: a do app (Passo 2) e a do sistema, que hiberna apps sozinha
> (Passo 3). Mexer só na primeira não basta.

---

## Passo 1 — Desativar a limitação de busca por Wi-Fi

Melhora a precisão da camada "Alcançável". Exige as opções de desenvolvedor.

### 1.1 Liberar as opções de desenvolvedor

1. **Configurações → Sobre o telefone**
2. **Informações do software**
3. Toque **7 vezes seguidas** em **Número da versão**
4. Digite o PIN/senha do aparelho, se pedir
5. Aparece *"O modo de desenvolvedor foi ativado"*

> Na Samsung os toques vão no **Número da versão**, que fica dentro de
> *Informações do software* — e não na tela principal de *Sobre o telefone*.

### 1.2 Desativar a limitação

1. **Configurações** → role até o final → **Opções do desenvolvedor**
2. Role até a seção de **rede**
3. Localize **Limitação de busca de Wi-Fi** e **DESATIVE**

Em algumas versões aparece como *"Wi-Fi scan throttling"*.

---

## Passo 2 — Liberar o app do gerenciador de bateria

1. **Configurações → Apps**
2. Procure e abra **SnIFfer**
3. Toque em **Bateria**
4. Escolha **Irrestrito**

Em versões mais antigas o caminho é
**Configurações → Apps → SnIFfer → Bateria → Otimizar uso da bateria → Não otimizado**.

---

## Passo 3 — Impedir que o sistema hiberne o app

Este é o passo que costuma faltar. A Samsung coloca apps "em suspensão" por conta
própria, independente da configuração do Passo 2.

1. **Configurações → Bateria e cuidados do dispositivo → Bateria**
2. Entre em **Limites de uso em segundo plano**
3. Faça as três coisas:
   - **Colocar apps não usados em suspensão** → **DESATIVAR**
   - Abra **Apps em suspensão** → se o **SnIFfer** estiver na lista, **remova**
   - Abra **Apps em suspensão profunda** → se o **SnIFfer** estiver na lista, **remova**

> Em One UI mais recentes o caminho pode ser
> **Configurações → Bateria → Limites de uso em segundo plano**, sem passar por
> "Cuidados do dispositivo". Use a busca das Configurações por
> **"suspensão"** se não encontrar.

### Bateria adaptável

Ainda em **Bateria**, existe **Bateria adaptável**. Ela aprende quais apps limitar.

Não é obrigatório desativar, mas se a coleta parar sozinha mesmo com os passos
acima, desative — é a suspeita seguinte.

---

## Passo 4 — Onde fica o Controle de Wi-Fi

A Samsung esconde essa tela atrás do menu de três pontos:

1. **Configurações → Apps**
2. Toque no **⋮** (canto superior direito) → **Acesso especial**
3. Role até o **fim da lista** → **Controle de Wi-Fi**
4. Confirme que o **SnIFfer** está **ligado**

> *Controle de Wi-Fi* fica no rodapé de uma lista longa, depois de itens como
> "Instalar apps desconhecidos" e "Modificar config. do sistema". Se não achar, use
> a busca das Configurações por **"acesso especial"**.

Você não precisa mexer aqui agora — a permissão já vem ligada. Guarde o caminho:
é o conserto se alguém recusar a notificação de sugestão de redes (passo 1.5 do
[README](README.md)).

---

## Conferência final

- [ ] Opções de desenvolvedor liberadas
- [ ] **Limitação de busca de Wi-Fi** desativada
- [ ] SnIFfer com bateria **Irrestrito**
- [ ] **Colocar apps não usados em suspensão** desativado
- [ ] SnIFfer fora das listas de **suspensão** e **suspensão profunda**
- [ ] **Controle de Wi-Fi** ligado para o SnIFfer
- [ ] Checklist da Parte 3 do [README](README.md) concluído

---

## Se a coleta parar sozinha no meio

Sintoma: o contador no botão do andar volta a zero, ou o app fecha.

O sistema encerrou o processo. **O app não reinicia sozinho** — foi decisão de
projeto, porque reiniciar automaticamente apagava a caminhada anterior daquela
faixa horária.

O que fazer, nesta ordem:
1. Confirme o Passo 3 — é o mais esquecido
2. Desative a **Bateria adaptável**
3. Mantenha a tela ligada durante a coleta, se possível
4. Toque INICIAR de novo e refaça o trecho
