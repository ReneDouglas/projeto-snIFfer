# Guia — Xiaomi, Redmi e POCO (MIUI / HyperOS)

Aplica-se a aparelhos com **MIUI** ou **HyperOS**: Redmi Note, Redmi, POCO, Xiaomi.

Antes de começar, faça a **Parte 1** do [README](README.md) (instalar o APK,
permissão de localização Precisa, localização do aparelho ligada).

> **O MIUI é o sistema mais agressivo em encerrar apps em segundo plano.** Destes
> três passos, o **Passo 2** é o que decide se a coleta chega ao fim.

---

## Passo 1 — Desativar a limitação de busca por Wi-Fi

Melhora a precisão da camada "Alcançável". Exige as opções de desenvolvedor.

### 1.1 Liberar as opções de desenvolvedor

1. **Configurações → Sobre o telefone**
2. Toque **7 vezes seguidas** em **Versão do MIUI** (ou **Versão do HyperOS**)
3. Aparece a mensagem *"Agora você é um desenvolvedor"*

> No MIUI é a **versão do MIUI** que recebe os toques, e não o "Número da versão"
> como no Android puro. É o engano mais comum.

### 1.2 Desativar a limitação

1. **Configurações → Configurações adicionais → Opções do desenvolvedor**
2. Role até a seção de **rede**
3. Localize **Limitar pesquisa Wi-Fi** e **DESATIVE**

Em algumas versões aparece como *"Limitação de busca de Wi-Fi"* ou
*"Wi-Fi scan throttling"*.

### Não mexa nestes

Na mesma tela existem outros itens de rede. Deixe todos como estão:

| Opção | Por quê |
|---|---|
| Registro extenso do Wi-Fi | Só serve para depurar; enche o log e gasta bateria |
| Randomização de MAC | Muda o MAC do celular, não o BSSID dos APs. Não afeta a medição |
| Sempre manter dados móveis ativados | O app já força o teste pelo Wi-Fi. Só gasta bateria |
| **Otimização MIUI** | **Não desative.** Mexer aqui altera o comportamento de permissões e costuma causar mais problema do que resolve |

---

## Passo 2 — Liberar o app do gerenciador de bateria

**É o passo mais importante deste guia.**

1. **Configurações → Apps → Gerenciar apps**
2. Procure e abra **SnIFfer**
3. Toque em **Economia de bateria**
4. Escolha **Sem restrições**

Em algumas versões a opção se chama *"Sem restrição"* ou *"Sem limites"*. O que
importa é **não** deixar em "Economia inteligente" nem "Restringir atividade em
segundo plano".

### Sobre "Início automático"

Na mesma tela do app existe **Início automático**. **Não é necessário** para este
projeto.

Essa permissão controla se o app pode ser acordado **sem o usuário abrir** — por
broadcast do sistema, no boot, ou por outro app. O SnIFfer não faz nada disso: ele
não tem receiver de inicialização e a coleta só começa quando o aluno toca
INICIAR com o app aberto.

Ligar não faz mal, só não muda nada.

---

## Passo 3 — Travar o app na tela de recentes

Protege contra o limpador de memória do MIUI quando o aluno troca de app.

1. Abra a **tela de recentes**
   - Com gestos: deslize de baixo para cima **e segure**
   - Com botões: toque no botão de recentes
2. Encontre o card do **SnIFfer**
3. **Segure o dedo sobre o card** por cerca de 1 segundo
4. Toque no ícone de **cadeado** (às vezes escrito **Bloquear**)

**Confirmação:** aparece um cadeadinho no canto do card, e o botão de limpar tudo
(o ✕) deixa de fechar esse app.

### Se segurar não abrir menu nenhum

Em certas versões o gesto é outro: **deslize o card para baixo**. Ele vira e trava,
com o mesmo cadeado.

Se nenhum dos dois funcionar, sua versão não tem o recurso. **Não tem problema** —
o Passo 2 é que protege o cenário real (tela apagada durante a caminhada). O
cadeado é reforço.

---

## Passo 4 — Onde fica o Controle de Wi-Fi

**O MIUI é o único dos três que não usa o nome padrão do Android.** Aqui a permissão
se chama **Alterar conectividade WLAN** e mora nas *Outras permissões* do app, não
numa tela de "acesso especial":

1. **Configurações → Apps → Gerenciar apps**
2. Procure e abra **SnIFfer**
3. **Permissões** → **Outras permissões**
4. Confirme que **Alterar conectividade WLAN** está **permitido**

Dependendo da versão o item aparece como *"Alterar conexões Wi-Fi"*, *"Alterar
conectividade Wi-Fi"* ou *"Change WLAN connectivity"*. Se não achar, use a busca das
Configurações por **"WLAN"**.

> **Aqui há um agravante do MIUI.** Quando essa permissão está em *"Perguntar
> sempre"* em vez de *"Permitir"*, o MIUI abre um pop-up **a cada tentativa** de
> sugerir rede. Como o app tenta a cada 20 s durante toda a caminhada, o aluno leva
> uma enxurrada de diálogos no meio do campo e acaba negando por reflexo. Deixe em
> **Permitir** antes de sair.

Se a sua versão também tiver a tela padrão do Android
(**Configurações → Apps → Acesso especial → Controle de Wi-Fi**), ela reflete a
mesma permissão — ajustar em qualquer uma das duas resolve.

---

## Conferência final

- [ ] Opções de desenvolvedor liberadas
- [ ] **Limitar pesquisa Wi-Fi** desativado
- [ ] SnIFfer com bateria **Sem restrições**
- [ ] Card travado na tela de recentes (se a versão permitir)
- [ ] **Alterar conectividade WLAN** em *Permitir* (não em "Perguntar sempre")
- [ ] Checklist da Parte 3 do [README](README.md) concluído

---

## Se a coleta parar sozinha no meio

Sintoma: o contador no botão do andar volta a zero, ou o app fecha.

O MIUI encerrou o processo. **O app não reinicia sozinho** — foi decisão de
projeto, porque reiniciar automaticamente apagava a caminhada anterior daquela
faixa horária.

O que fazer:
1. Confirme que o Passo 2 está mesmo em **Sem restrições**
2. Mantenha a tela ligada durante a coleta, se possível
3. Toque INICIAR de novo e refaça o trecho
