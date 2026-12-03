# Gabi 4 (Gabi HB) — plano em 4 etapas (02/12/2026)

Definido pelo dono. São quatro etapas, nem mais nem menos. Não se começa do zero:
aproveita-se o que já está no aplicativo atual (a Gabi 4), que tem o TAMA V2 como base.

A personagem é só a Gabi, uma criança, sem mascote. A cor marrom pode ficar.
Nada é marcado como pronto sem ter sido testado no aparelho.

## Etapa 1 — trazer da Gabi 2 (Live) o que funciona
- [ ] Voz alta e clara, pelo alto-falante principal (feito no código, falta ouvir)
- [ ] Tocar na Gabi começa a conversa, sem botão e sem texto (feito no código, falta testar)
- [ ] Uma só voz, a do Gemini Live, sem voz de robô
- [ ] Tela principal limpa: Gabi grande, sem texto técnico e sem botões repetidos
- [ ] Rosto da Gabi na barra de baixo, no lugar do robô
- [ ] Chat sem mostrar nem ler "#" e "*"
- [ ] Quarto com as animações dela (andar, folhear, piscar) e o vídeo de entrada
- [ ] Imagens sem corte e tela de alimentar corrigida
- [ ] Funções por voz: ligar, agenda, e-mail, notificações, clima, pesquisa, Spotify,
      YouTube, Bluetooth, foto, compartilhar e configurações

Referência: `Jarvis-Projeto` (privado), ramo `main`, pasta `android/`.
Este repositório é **privado** desde 02/12/2026, por decisão do dono, para poder receber o código da Gabi 2.

## Etapa 2 — trazer do TAMA V2
- [ ] Criar imagem (com Agnes)
- [ ] O computador da Gabi: ver o que há nele, abrir, instalar aplicativos e usar
- [ ] Navegador próprio, abrindo os sites que ela criar
- [ ] Arquivos e comandos no computador dela

Referência: `tama-v2`, ramo `arena/cfeb18b9-tama-v2` (já está na base deste aplicativo;
falta o acesso a partir da Gabi).

## Etapa 3 — conciliação e correções
- [ ] Uma só memória, um só cadastro de chaves, um só chat
- [ ] Metas: texto legível e gravando
- [ ] Nomes na tela: "Gabi HB"; nada de "GabiTama" ou "Tama" visível
- [ ] Correções que aparecerem ao juntar

## Etapa 4 — testes no aparelho
- [ ] Cada item das etapas 1 a 3 testado no aparelho do dono, um por um

## Já comprovado antes deste plano
Memória antiga importada e conferida no aparelho; 3 testes do banco aprovados em emulador;
4 chaves cadastradas; app instalado assinado com a chave do computador do dono.

## Pedidos do dono após testar a Gabi 2 dentro da V4 (02/12, noite)

Já confirmado por ele no aparelho: voz normal, WhatsApp, abrir o YouTube e pesquisar, clima,
hora, e o acesso ao computador (Tama). A versão continua sendo a **Gabi V4**.

### Etapa 2 (o que vem do TAMA V2)
- [ ] O ícone de computador abre uma **conversa** como a do Tama (rosto dela no alto), sem as
      telas de boas-vindas do Tama
- [ ] **Ajustes da Gabi** ganham a parte de provedores: lista dos cadastrados e botão
      "Adicionar provedor" com a lista completa do Tama
- [ ] **Segunda página de ajustes** (arrastar para o lado) com: Soul, avatar, memória,
      arquivos de sistema (SOUL, USER, GLOBAL, FEED PREFERENCE, HEARTBEAT), rotinas e metas,
      habilidades, conectores, mãos, computadores, agentes de código, variáveis de ambiente
      e uso de tokens. Em português.
- [ ] Avatar: a Gabi é a principal (onde hoje seria o dragão). O dragãozinho e os outros já
      prontos ficam como opção, cada um com o botão "Usar este", que o traz para a tela.
      Aceitar clipe próprio. Nada além disso por enquanto.
- [ ] Sem configurar à mão "modelo que enxerga": o app escolhe, entre os provedores ligados,
      um que faça a tarefa e passa ao próximo se falhar (roteamento)

### Etapa 3 (conciliação e correções)
- [ ] Abertura: um **vídeo** de apresentação e uma **janela com o que a Gabi faz** (no estilo
      da boas-vindas do Tama, com o jeito da Gabi); a pessoa dá OK e cai na tela principal
- [ ] Cadastro temporário aparece como da Gabi, não "TAMA AI"
- [ ] Todas as telas vindas do Tama com as cores e o estilo da Gabi (sem o amarelo)
- [ ] Nome da versão: "Gabi V4" no lugar de "Tama 1.0.9 teste"
- [ ] Ela escolher e abrir um vídeo do YouTube (hoje só abre a busca)
- [ ] Verificar o que da última versão do Tama V2 não veio (o dono precisa apontar os itens)

## Achado em 02/12 (noite): por que o Agnes funciona no Tama V2 Test
O código da Gabi V4 contém tudo o que há no Tama V2 Test instalado (faltam só 8 arquivos de
animação do bichinho). A diferença é configuração: lá há 5 provedores cadastrados
(OpenRouter, Groq, NVIDIA, Google Gemini e "Agnes Imagem" em https://apihub.agnes-ai.com/v1),
180 modelos e grupos de revezamento. Fazer (etapa 2): levar essa configuração para a V4 e
cadastrar as chaves (estão com o dono; não ficam no repositório).

### Criação de imagem na Gabi (conferido no Tama V2 Test, 02/12)
- Caminho: o chat reconhece o pedido, usa a ferramenta `image_generation` e o provedor
  "Agnes Imagem", modelo `agnes-image-2.1-flash`.
- O dono informa que essa chave **não cobra**, só limita imagens por minuto: na Gabi, criar
  direto, sem pedir permissão a cada imagem; no limite, avisar e tentar depois.
- Obrigatório: a Gabi é uma criança e o app é usado em casa. **Recusar nudez e conteúdo sexual.**
