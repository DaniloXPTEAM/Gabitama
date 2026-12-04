# Gabi V4 — plano de ação para terminar (atualizado em 02/12/2026, 21h55)

Etapas definidas pelo dono (eram quatro; ele acrescentou a da tela do computador em 03/12). Não se começa do zero. A personagem é
só a Gabi, uma criança. Nada é marcado como pronto sem teste no aparelho.
Detalhes de APIs: [CONFIGURACAO_APIS.md](CONFIGURACAO_APIS.md).

## Onde parou
- Aplicativo instalado no aparelho: **Gabi HB**, a Gabi 2 (Live) inteira, com o TAMA V2 atrás
  (ícone de computador). Código no `main` do `DaniloXPTEAM/Gabitama` (público).
- APK: `Projeto Gabi\4-Gabi4\aplicativos\Gabi-HB-versao-final.apk`, assinado com a chave do
  computador do dono (cópia em `Backup-celular\chave-de-assinatura-apps`). Atualizações
  assinadas com ela instalam por cima sem perder dados.

## Etapa 1 — trazer da Gabi 2: FEITA, com testes pendentes
Testado no aparelho: tela inicial e animação; Quarto com vídeo de entrada e animação; botão
Início; teclado no chat; clima por escrito; conexão da voz; cor marrom; cadastro de provedor
do Tama abre a lista (não volta mais).
Confirmado pelo dono: voz normal, WhatsApp, abrir e pesquisar no YouTube, clima, hora.
Falta o dono confirmar: volume no máximo, ligar, agenda, lembrete, notificações, Spotify,
Bluetooth, foto.

## Etapa 2 — trazer do TAMA V2: escrita em 03/12, falta compilar e testar
Nesta ordem:

> Escrito em 03/12 e enviado para compilar (nada testado no aparelho ainda): 1, 3 (conversa e
> imagem; voz segue só no Gemini Live), 4 (já existia), 5, 6, 7 (clipe próprio ainda não).
> Regra nova de 03/12: a única trava é "Usar somente gratuitos" no cadastro do provedor; no uso,
> nenhuma. Falta: 2 (cadastrar as chaves no aparelho).
1. **Provedores nos Ajustes da Gabi**, com o estilo, a organização e as cores da Gabi: um
   quadro com os que estão em uso e o botão "Adicionar / ver mais", que abre a lista completa
   de provedores do Tama **redesenhada no mesmo estilo** (nada parecido com a lista atual).
2. **Copiar a configuração que já funciona** do Tama V2 Test (5 provedores, grupos e
   autorizações; cópia local em `Backup-celular\config-tama-v2-test-02-12`) e cadastrar as chaves.
3. **Roteamento automático** ligado à conversa e à voz da Gabi (`ai/tama/router`): a pessoa só
   cadastra provedores; o app escolhe e reveza.
4. **Imagem**: fica só no computador (TAMA V2), como já é. Não entra na conversa nem na voz
   da Gabi (decisão de 03/12). Nada é acrescentado ao app sem o dono pedir.
5. **Computador**: o ícone abre uma conversa (rosto dela no alto), sem boas-vindas do Tama;
   navegador, arquivos, comandos e instalar aplicativos.
6. **Segunda página de Ajustes** (arrastar): Soul, avatar, memória, arquivos de sistema
   (SOUL, USER, GLOBAL, FEED PREFERENCE, HEARTBEAT), rotinas e metas, habilidades, conectores,
   mãos, computadores, agentes de código, variáveis de ambiente, uso de tokens. Em português.
7. **Avatar**: a Gabi é a principal; dragãozinho e os outros prontos como opção, cada um com o
   botão "Usar este".

## Etapa 3 — conciliação e correções
- Escrito em 03/12, **não compilado**: imagem na conversa da Gabi; ela consulta o computador;
  Nemotron 550B no computador; modelo de voz reservado. Testar no emulador e no aparelho.
- Gabi é a agente mestra: a ferramenta "usar meu computador" (`com/gabi/assistant/computer`)
  manda a tarefa ao agente do computador, que trabalha enquanto a conversa continua
  (escrita em 03/12, falta compilar e testar). O mini cérebro serve a ela, não o contrário.
- Abertura: vídeo de apresentação (o dono vai gerar no Flow; por enquanto, o do Quarto) e uma
  janela "o que a Gabi faz" com OK.
- Uma só memória (a antiga, 18 mensagens, está no banco do app e não aparece na tela nova),
  um só cadastro de chaves, um só chat.
- Textos e cadastro temporário com o nome da Gabi, não "TAMA AI"; versão "Gabi V4".
- Todas as telas vindas do Tama com o estilo e as cores da Gabi.
- Ela escolher e abrir um vídeo do YouTube (hoje só abre a busca).
- Ver o que o dono sentiu falta em relação à última versão do Tama V2.
- Apagar as telas antigas da primeira GabiTama que ficaram sem uso.

## Testes no aparelho em 03/12 (versão e312d60)
Funcionou: instalar por cima; teste da chave na Groq, Agnes, NVIDIA e OpenRouter; troca
automática de provedor no computador; imagem (Agnes 2.1) no computador; arquivo HTML criado.

Corrigir:
1. Conversa escrita da Gabi: HTTP 404 (os dois modelos fixos da OpenRouter saíram). Ordem:
   Gemini, Groq, NVIDIA, OpenRouter, endereços locais (FreeLLMAPI/roteadores), com ações em todos.
2. Computador: falha depois de usar ferramenta não passa ao próximo provedor.
3. Aviso "pode cobrar" na imagem; no máximo "usar uma vez".
4. Imagem: só Agnes Image 2.1 Flash.
5. Computador: nome "TAMA AI", cartão de estrela no GitHub, "TAMA AI Cloud", menu de perfil.
6. Chave do Gemini no lado do computador falha (recadastrar e testar).
Correções 1 a 5 escritas em 03/12 (GabiBrain com a ordem do dono; endereço local), a testar.
Sem testar: Gabi usando o computador, imagem e andamento pela conversa dela, voz, ações do celular.

## Teste de 03/12, versão 31c05a8
Funcionou: conversa escrita; imagem na conversa; computador iniciado pela Gabi (arquivos criados);
imagem no computador.
Escrito depois, **não compilado**: não anunciar "terminei" sem terminar; cota esgotada bloqueia só o
modelo; imagens aparecem em Mídia; Ideias e ferramentas em português; nome Gabi; resposta escrita
na voz Kore (gemini-3.8-flash-tts); barra de tempo no desenho; cópia na pasta "Gabi" do celular.

## Pedidos para depois (do dono)
- Feed com as imagens dela, como uma rede social; conectar ao Instagram, Facebook e outras redes.
- Chave do Gemini exclusiva para a Gabi 4 (a atual é de teste e também usada no CRM dele).
- Manter o revezamento por modelo: primeiro outros modelos do Gemini; Groq é visto como mais fraco.

## Conversa de 03/12 (tarde): pedidos do dono

Presente de Natal para a afilhada (criança): é o prazo e o público, além do próprio dono.

Escrito, não compilado: microfone da conversa mostra a voz ao vivo; sem engrenagem repetida no
alto; "página 1 de 2" nos Ajustes; todas as telas do computador também nos Ajustes da Gabi
(inclusive Aparência); configuração do computador sem alma, memória, habilidades etc.

Por fazer (conversar antes de compilar):
- Botão central "Gabi" em todas as telas, inclusive no computador, levando à conversa dela.
- Computador com cara de computador/tablet: título "Computador da Gabi", borda, ícones de
  aplicativos (etapa 4). A "conversa principal" dele não deve se confundir com a da Gabi.
- Voz sempre Kora, sem botão separado "Live" (o antigo verde era da primeira GabiTama); com a voz
  ligada, o que se escreve vai direto para ela (sugestão).
- Abertura de primeira vez: a Gabi mostra o que faz (como a tela inicial do TAMA V2); dica
  animada de arrastar para o lado; depois um tutorial.
- Avatares: tirar as três fases do mesmo bichinho; pôr os outros mascotes do TAMA V2 (aranha etc.).
- Botões da barra de baixo mais vivos; um tema infantil e claro, além do atual, que fica.
- Aprender com o uso: nome, esposa, preferências, jeito de atender, WhatsApp bem escrito (hoje a
  memória da Gabi e os arquivos do computador são separados; unificar).
- Testar MCP, habilidades na sessão e "Dispositivos".

## Regras e pedidos de 03/12 (continuação)

Divisão: a Gabi é o rosto; o computador é a ferramenta que ela usa. **Da Gabi:** alma
(personalidade), memória, habilidades (mesmo que use o computador para aplicá-las).
**Do computador:** conectores, plugins, MCP, arquivos e pastas. Mídia e artefatos criados devem
ser vistos na Gabi, sem entrar no computador.

**Controle dos pais / modo criança: SÓ NO FINAL, quando o dono mandar. Não criar nada agora.**
(Ideia dele para depois: senha ou digital do responsável.)

Por fazer: microfone pulsando com a voz (conferir o que já existe); Ajustes da Gabi em 3 páginas;
temas em Aparência (claro, escuro, automático e infantil, menina e menino); tutorial em vídeo
com a mãozinha; mascotes (o dono vai mostrar quais); ler o que existe no TAMA V2 e não aparece.
Ideia nova: a Gabi em miniatura flutuando sobre outros aplicativos (andar, parar, falar; tocar
abre o app; continua ouvindo) e, mais adiante, olhar a tela quando pedirem e opinar.

### Etapa 3 — teste de 03/12 à tarde (versão d6cc6d3)
Funcionou: Ajustes em 2 páginas; **Nemotron 550B e Kimi (NVIDIA) codaram**; "parei no meio" dito
quando parou; voz Kora na resposta escrita; imagem na conversa com barra de tempo; aba Mídia;
cópias em Imagens/Gabi e Download/Gabi.
Achado e corrigido no código (não compilado): ela dizia "vou criar" sem acionar o computador
(mini cérebro agora aciona pedidos claros); itens dos Ajustes caíam na conversa na primeira
vez; nome "TAMA AI" vindo da alma gravada; botão de provedores ilegível; aviso de arraste
repetido; "cobram" indevido no teste da chave; **habilidades na conversa da Gabi** e sem corte
em 200 letras.
Ainda aberto: se o único modelo que enxerga falhar durante a conferência do site, a tarefa para;
o plano gratuito do Gemini dá 20 pedidos por dia por modelo; texto da seção "IA de reserva
(OpenRouter)" desatualizado; biblioteca (mídia e artefatos) acessível pela Gabi.

### Etapa 3 — do NanoMuse (ver PLANO_NANOMUSE.md), reescrito, um por vez
A1 feito (habilidades inteiras). A2 balões vazios/erro copiável; A3 não puxar a tela ao rolar;
B1–B3 tarefas longas e resposta interrompida (investigar); C1 segurança do navegador sem
bloquear endereços locais (decidir). Não fazer C2 e C3 (quebrariam o diário e a conferência).
Etapa 4 e 6: usar a "tela em segundo plano" deles como referência. Feed e aprender com o uso:
referência no acompanhamento de compromissos deles.

### Etapa 3 — testes de 03/12, 15h (versão d6cc6d3)
Voz ao vivo e microfone pulsando: ok. Quarto, Avisos, Provedores: ok. Falhou: guardar nome;
criar habilidade pelo computador (sem ferramentas; passou por 9 modelos Gemini, nunca NVIDIA).
MCP: salvou o servidor (apagado depois), uso não testado. Terminal abre, mas não aceita digitação
por adb. Dispositivos depende da conta na nuvem do TAMA (decidir com o dono).
Corrigido e compilado localmente (não montado): site insiste até 4 vezes; memória garantida;
habilidades na conversa; computador sempre NVIDIA primeiro; ferramentas para habilidade/MCP;
modelos de imagem/filtro fora; nomes "Gabi HB V4" nos serviços de acessibilidade.

## Etapa 4 — tela do computador da Gabi (acrescentada pelo dono em 03/12)
- Tela em estilo tablet/celular, no quarto dela, aberta ao tocar no computador: ver de verdade o
  que ela está fazendo (terminal, arquivos, navegador, linha do que está em andamento), com toque
  longo para apagar ou desinstalar. Aproveitar o que o TAMA V2 já tem (terminal, navegador,
  arquivos). Hoje não existe área de trabalho visual.

## Etapa 5 — testes no aparelho
Cada item das etapas anteriores, um por um, com o dono.

## Avisos para quem continuar
- "Está no código" não é "funciona".
- A compilação leva 20 a 25 minutos (GitHub, só no `main`; mudanças apenas em `.md` não
  compilam). O repositório fica público por decisão do dono.
- Nunca gravar chaves no código.

## Etapa 6 — a Gabi em miniatura no celular (depois dos testes)
Corpo inteiro, tamanho padrão de um ícone (ajustável nos Ajustes), por cima dos outros
aplicativos: andar, ficar parada, falar, brincar; tocar abre o app, que continua rodando e
ouvindo. Mais adiante: olhar a tela quando pedirem e opinar com a personalidade dela.
Referência do dono: o mascote dele, Kirana, feito para o Clawd on Desk
(`C:\CRiando coisa nova\Central\kirana`, programa `montar_tema.py`).


## Testes da versão bf814fa (03/12, tarde) — pausados pelo dono

- Memória do nome da esposa: salva no banco. Resposta diz "eu já lembrava" na primeira vez (a corrigir).
- Mini cérebro: "faz um site..." foi direto para o computador. OK.
- Site da lista de compras: arquivos criados em Download/Gabi, mas terminou em "Parei no meio".
  Causas: (1) pedido com captura de tela não trocava de modelo quando o Kimi dava 503;
  (2) a conversa única do computador retomou a tarefa anterior (livro de receitas).
  **Corrigidas no código** (`ChatViewModel.kt`, `GabiComputer.kt`), compilação local conferida.
  **Sem commit, sem versão nova e sem teste no aparelho.**
- Falta testar: o site até o fim, nome da pessoa, habilidade, MCP, Ajustes abrindo de primeira,
  título "Gabi", nomes na acessibilidade, WhatsApp/ligação/alarme (perguntar antes de confirmar).
- No aparelho, só a acessibilidade de voz da V4 estava ligada; a "mãos do computador" não.

### Continuação (03/12, 17h), mesma versão bf814fa

- Nome da pessoa e da esposa: guardou e respondeu. OK.
- Ajustes da Gabi abrindo o computador de primeira (Alma) e título "Gabi". OK.
- Habilidade: criada pelo computador (NVIDIA), arquivo salvo e usada pela conversa da Gabi. OK.
  A `teste-gabi` ficou **desligada** (não apagada).
- MCP: servidor público `deepwiki` cadastrado, conectado e usado pelo computador a pedido da Gabi. OK.
  O servidor de teste continua cadastrado.
- Nomes na acessibilidade: OK ("voz e celular" ligada; "mãos do computador" desligada).
- Correção extra no código: a Gabi não responde mais "eu já lembrava" para fato novo (`JavisRepository.kt`).
- Falta: WhatsApp/ligação/alarme (combinar com o dono) e testar as 3 correções depois da próxima versão.

## Pedidos de 03/12 (noite), nesta versão — falta testar no aparelho

- Conversa escrita mais rápida: modelo com cota estourada (429) ou ocupado (503) vai para o fim da fila.
- Avatares: Mariposa, Musgo, Marés e Bolota no lugar de Companheiro/Explorador/Evoluído, com movimento.
  Eles têm uma imagem só cada um; o movimento é feito pelo aplicativo (não há vídeos).
- Saíram dos ajustes do computador: provedores, computadores, permissões, segundo plano, armazenamento,
  pastas, cópia e restauração e aparência. Os Ajustes da Gabi ganharam as duas pastas e perderam
  agentes de código e uso de tokens (ficam no computador).
- Versão mostrada: "Gabi HB 4.0" (a busca de atualização era a do aplicativo original).

Pendente de decisão do dono: vermelho piscando no topo do computador (aviso de troca de modelo);
linha "Gabi Cloud"; terceira página de ajustes.
Achado: a cópia e restauração não parece incluir a memória e a conversa da Gabi (conferir).

## Teste da versão 1f4b7db no aparelho (03/12, 18h)

- Resposta escrita: 5,3 s na primeira (dois modelos recusaram) e 1,4 s na seguinte. OK.
- Memória sem "eu já lembrava". OK. Mariposa na tela principal, com movimento (fundo branco). OK.
- Ajustes do computador separados e versão "Gabi HB 4.0". OK.
- **Falhou:** site pedido à Gabi — o computador, na conversa única (178 mensagens), continuou o assunto
  anterior e disse "Terminei". Em conversa nova o mesmo pedido criou o site (24 passos, sem erro).
- Corrigido no código (sem versão nova ainda): coisa nova abre conversa nova; sem usar ferramenta
  não conta como feito (`GabiComputer.kt`).

## 03/12, 20h — correções feitas no código (falta versão nova e teste no aparelho)

- Computador: tarefa grande vira `PLANO.md` em fases, uma fase por resposta, até acabar (limite de
  40 respostas ou 3 horas; desiste após 4 tentativas seguidas sem avançar). Conversa longa se resume sozinha.
- Computador: presença em segundo plano durante a tarefa inteira.
- Aviso com som e vibração quando termina ou para; o app pede a permissão de notificações.
- Ligação: aceita número; sem a permissão de telefone abre o discador e diz isso, em vez de "Ligando".
- Visto no teste: "liga para o numero ..." era recusado (só aceitava contato salvo).

Ordem das etapas: 3 (esta) → 4 tela do computador estilo tablet → 5 testes no aparelho → 6 mini Gabi flutuante.

Ideia a avaliar (não começada): computador externo em máquina virtual gratuita. O repositório já traz o
agente de computador que roda em servidor (`Dockerfile`, `docker-compose.yml`, `nanomuse serve`).
Falta conferir se cabe em 1 GB e como o aplicativo se conecta a ele sem o Gabi Cloud.

## 03/12, 20h30 — ligação testada pelo dono e fundo dos mascotes

- Ligação para contato: ela achava o contato, mas o Android abria "Completar ação usando". Corrigido no
  código: liga pelo sistema de telefonia; o discador, quando usado, é o aplicativo de telefone padrão.
- Mascotes (4 do Tama e o Dragãozinho) sem fundo branco.
- Visto nos registros, a conferir no teste: na conversa por voz ela diz "ligando" antes de perguntar, e
  repete a frase depois do "sim".

## Futuro (registrado a pedido do dono em 03/12; não começar sem ele pedir)

Gabi fazer a ligação e conversar: "liga para a Luciane e avisa que vou atrasar" — ela liga, dá o aviso,
conversa e anota o recado. A ideia é ser pelo WhatsApp. O caminho oficial que apareceu é a Calling API do
WhatsApp Business: exige número comercial, a pessoa autorizar receber ligação e um servidor; é preciso ler
os termos da Meta sobre uso de IA antes de planejar.

## 03/12, 20h50 — o que o dono viu no aplicativo (próxima leva; entra na etapa 4)

1. Quarto: o vídeo de apresentação está sem som, e o original tinha. Roupas no quarto, desbloqueadas
   com o uso: ideia ainda em dúvida (não existe para os mascotes); não fazer sem ele decidir.
2. Tela do computador ainda parece o Tama: não pode ser igual. Precisa ficar claro que se está no
   computador da Gabi (nome "Computador da Gabi" no lugar de "Gabi", visual de computador e não de
   conversa de mensagens). O ícone pequeno da Gabi dali agradou; pensar em usar também no lado da Gabi.
3. As configurações dentro do computador continuam completas: se são do computador, avisar na tela.
4. Passam para a Gabi, e saem do computador: metas (criar meta e suas categorias), ideias, feed
   (escrever, editar) e rotinas.
5. MCP: ver onde deve ficar (ele acha que só no começo).

## Teste da versão 5aa2eaad no aparelho (03/12, 21h30)

- Site pedido à Gabi com o app minimizado: OK. Plano de 7 fases, uma por resposta, todas marcadas,
  5 arquivos criados e copiados para Download/Gabi, cerca de 9 minutos, aviso "Gabi terminou no
  computador" apareceu (som não conferido: aparelho em não perturbe).
- Ligação para número, com confirmação: OK, abriu direto o telefone do aparelho (sem escolher app).
- **Falhou** na primeira tentativa: um modelo fraco respondeu "Ligando para..." sem acionar a
  ferramenta. Corrigido no código (falta versão): pedido claro de ligação vai direto à confirmação.
- WhatsApp: não testado (a tela apagou antes do envio da frase).
- A conversa da Gabi mostra a formatação crua (**negrito**, tabelas) do resumo do computador.

## 03/12, 21h55 — WhatsApp e confirmação

- WhatsApp por texto: pergunta de confirmação correta (contato e texto) e "Cancelar" não envia. OK.
- O dono viu o envio por voz sair direto. Voz pergunta falando (sem botão); achado no código: a
  transcrição atrasada do próprio pedido contava como "sim". Corrigido (falta versão e teste). O envio
  relatado não aparece no histórico da Gabi HB.
- Na conversa por voz ela ouviu o dono ditando para outra pessoa e abriu uma tarefa no computador.

## Etapa 4 — Computador da Gabi (03/12/2026)

Feito (compila; falta conferir no aparelho):
- Tela "Computador da Gabi" em moldura de tablet, com o andamento e os programas: Trabalho, Terminal,
  Arquivos, Pastas, Programação, Conectores, MCP e Ajustes do computador.
- Faixa no topo das telas que vieram do Tama V2, dizendo onde a pessoa está, com "Voltar para a Gabi".
- Metas, Ideias, Feed e Biblioteca na tela inicial da Gabi; nessas páginas somem a barra de abas,
  a gaveta e os menus do computador.
- A conversa de trabalho se chama "Computador da Gabi".

Não feito nesta passada:
- Ícone próprio de navegador (ele abre de dentro da conversa de trabalho).
- Apagar ao segurar: já existe no navegador de arquivos; não há desinstalar programas.

## 04/12 — correções da etapa 4 e etapa 6 (miniatura)

Etapa 4, depois do teste no aparelho: resumo do computador curto; faixa visível por cima do terminal;
"Voltar para a Gabi" leva ao início; fechar um programa volta à tela do computador.

Etapa 6 (`com/gabi/assistant/mini`): miniatura pela janela da acessibilidade da Gabi, ligada em
Ajustes → "Gabi no celular" (desligada por padrão), com tamanho ajustável. Parada, passeia, lê, come,
dorme após 5 minutos sem nada, mostra quando ouve, fala e trabalha no computador, avisa quando
termina, arrasta, e abre o app ao toque. Não há desenho de andar: o passo é feito por movimento do
aplicativo. "Pensando" e "preciso de você" ainda não aparecem na miniatura. Olhar a tela e opinar
ficou para depois, como no plano.

## 04/12 — tradução e tema infantil

- Textos em inglês escritos direto no código passados para português (telas do computador, terminal,
  arquivos, provedores, habilidades, rotinas). Nomes de modelos e mensagens técnicas continuam em inglês.
- Tema infantil 1, "Caçadora" (estilo Demon Slayer), em Ajustes → Mais ajustes: cores de noite,
  glicínias, faixa xadrez e o vestido da Gabi repintado nas poses em pé (sem imagem nova; nenhuma
  arte do anime). Vale para os lados da Gabi; o computador mantém o visual dele.
