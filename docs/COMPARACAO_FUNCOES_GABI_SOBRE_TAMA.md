# Comparação de funções: Gabi (GabiTama) × Tama V2 (base)

Data: 2026-11-23. Branch: `arena/186c3b10-gabitama`, base = Tama V2 `main` (`3711f582`).
Gabi de referência: commit `a8c98aa` (última árvore do GabiTama antes do passo 1).

**Escopo:** o que cada lado tem, onde está (caminho) e o que fazer com cada item.
Não é teste de funcionamento. "Presente" significa que existe o arquivo; não que funciona.

## Matriz

| # | Função da Gabi | Evidência na Gabi (`a8c98aa`) | Equivalente no Tama V2 | Decisão proposta | Estado |
|---|---|---|---|---|---|
| 1 | Identidade visual: avatar e animações da HB | `assets/avatar` (1137 arquivos), `assets/anim` (574 arquivos) | `io/github/nanomuse/avatar/*`, `ui/avatar/*` (avatar próprio, outro estilo) | Copiar para `assets/gabi/` sem colisão. Ligar às telas depois | **Iniciado neste passo** |
| 2 | Tela inicial com personagem HB, status e fase | `ui/home/HomeScreen.kt`, `gabi/HBCharacterController.kt` | `io/github/nanomuse/home/MainChat.kt`, `ui/home/HomeTab.kt`, `ui/avatar/AgentAvatar.kt` | Substituir a composição da Home pela da Gabi, mantendo a navegação do Tama | Pendente |
| 3 | Quarto da HB (guarda-roupa, alimentação, Spotify, ambiente, fases) | `ui/habitat/QuartoGabiScreen.kt` | Não há | Portar como tela nova | Pendente |
| 4 | Voz `gabi_24l` / Gemini Live (captura PCM, playback, barge-in) | `gabi/GeminiLiveVoiceClient.kt`, `gabi/PcmPlaybackEngine.kt`, `gabi/PcmCaptureSession.kt`, `gabi/VoiceEngineCoordinator.kt`, `gabi/SpeechText.kt` | `speech/*` (28 arquivos), voz/live do Tama | Comparar pipelines antes de decidir. Manter o perfil `gabi_24l`, foco de áudio e retomada pós-Spotify | Pendente: exige comparação de código |
| 5 | Spotify (comando e handoff) | `bridges/SpotifyBridge.kt`, `SpotifyCommandParser.kt`, `SpotifyHandoffMemory.kt` | Não há (0 arquivos) | Portar | Pendente |
| 6 | Geração de imagem FLUX | `agent/media/image/NvidiaFluxSchnellProvider.kt` | Geração de imagem genérica em `avatar/ImageGen.kt` (provedores do Tama) | Adicionar FLUX como provedor de imagem. Gemini Image continua desativado | Pendente |
| 7 | Chat | `ui/chat/ChatScreen.kt` | `ui/chat/ChatScreen.kt` (`openminis`) e `io/github/nanomuse/chat/*` (26) | Manter o chat do Tama; aplicar a aparência da Gabi | Pendente |
| 8 | Memória | `ui/memory/MemoryScreen.kt`, `agent/memory/MemoryStore.kt` | `ui/settings/MemoryManagementScreen.kt` | Manter o do Tama; comparar dados | Pendente |
| 9 | Metas e lembretes | `ui/goals/GoalsScreen.kt`, `bridges/ReminderScheduler.kt` | `ui/scheduled/*` (tarefas agendadas) | Comparar; provável equivalente | Pendente |
| 10 | Biblioteca / arquivos (SAF) | `ui/library/LibraryScreen.kt`, `bridges/SafLibraryManager.kt` | `ui/sandbox/FileBrowserScreen.kt`, `ui/settings/SharedFoldersScreen.kt` | Manter o do Tama | Pendente |
| 11 | Feed de notificações | `ui/feed/FeedScreen.kt`, `bridges/NotificationFeedService.kt` | Notificações (54 arquivos com o termo) | Comparar | Pendente |
| 12 | Computador (helper) | `ui/computer/ComputerScreen.kt`, `computer/helper/*` | `sandbox/*` (37), `ui/terminal/TerminalScreen.kt` | Manter o do Tama | Pendente |
| 13 | Navegador | `agent/browser/*` (8) | `browser/*` (9) | Comparar; manter o do Tama se equivalente | Pendente |
| 14 | Skills e MCP | `agent/skills/*` (4) | `ui/settings/SkillsManagementScreen.kt`, `MCPIntegrationsScreen.kt` | Manter o do Tama (maior cobertura) | Pendente |
| 15 | Configurações e BYOK | `ui/settings/SettingsScreen.kt`, `data/security/SecureKeyVault.kt` | `ui/settings/SettingsScreen.kt`, `ProviderListScreen.kt` | Manter o do Tama; comparar guarda de chaves | Pendente |
| 16 | Permissões | `ui/permissions/PermissionsScreen.kt` | `ui/settings/SystemPermissionsScreen.kt` | Manter o do Tama | Pendente |
| 17 | Widget, tile e acessibilidade | `bridges/HomeWidgetProvider.kt`, `GabiTileService.kt`, `AssistantAccessibilityService.kt` | Acessibilidade (36 arquivos com o termo) | Comparar | Pendente |
| 18 | Backup do chat (trabalho anterior nesta branch) | `openminis/app/backup/*`, `GabiChatBackup*` | `openminis/app/backup/*` (16) e `io/github/nanomuse/backup/*` (7): o Tama já tem backup | **Decisão do proprietário:** manter um dos dois | Pendente |
| 19 | Banco de dados (Room) | `data/local/*`, migração 1→2 | Banco próprio do Tama | **Decisão do proprietário:** os dados da Gabi precisam migrar ou ficar separados | Pendente |

## Itens só do Tama (não estavam na Gabi)

- **Camada Pet** (`io/github/nanomuse/pet/*`, 19 arquivos; `PetScreen.kt`). Regra do projeto: "zero camada Pet". **Decisão do proprietário** antes de remover.
- **Nuvem** (`io/github/nanomuse/cloud/*`, 19 arquivos) e **sincronização** (`sync/*`). Não foi pedida pelo usuário nesta etapa.
- **Hub, hands, guard, offload, debug, auth**: Tama. Não avaliados nesta etapa.

## Conflitos que dependem de decisão

1. **Pet**: manter ou remover (item de regra do projeto).
2. **Backup**: o Tama já tem um; o trabalho de backup do chat feito nesta branch é paralelo.
3. **Banco de dados**: esquemas diferentes; migração ou separação.
4. **Tamanho do APK**: os assets da Gabi somam cerca de 81,6 MB. Entram no APK se forem ligados ao build.

## Atualização: fechamento de dependências da Home (passo 2)

- A Home da Gabi (`ui/home/HomeScreen.kt`) depende, por imports, de cerca de **102 arquivos** do app da Gabi (orquestrador de agentes, banco Room, preferências, bridges, design system e voz). Lista em `docs/PASSO2_FECHAMENTO_DEPENDENCIAS.txt`.
- Portar a Home exige portar essa dependência, não só a tela. Não foi feito nesta rodada.
- Itens 3 (Quarto), 5 (Spotify), 6 (FLUX) e 7 (Chat) têm o mesmo problema: dependem do orquestrador e do banco da Gabi.

## Correção de fonte (23/11/2026)

A comparação acima usou `a8c98aa` como referência da Gabi. **Isso estava errado para as funções mais recentes.** O estado atual da Gabi está em `arena/1dba9faf-gabitama`, commit `3196cc35` (CI verde, 105 arquivos `.kt` em `com/novoagentehb/app`). `a8c98aa` não contém os commits `808dd79`, `b4a96de`, `eb64dcf`, `4790e8b`, `54d7c46` nem `b12b0e6`.

Fonte: `GABITAMA_HANDOFF_v38_PRESERVADA.md` (Drive, id `1uC5_SIXyQQZoRZ0Ya2Ym5SnqbKEIZAT3`), seção 2 e 3.

| Função | Onde está o código (em `3196cc35`) | Situação registrada no handoff |
|---|---|---|
| Provedores (F1) | `agent/models/ModelRouter.kt`, `data/providers/*` | Implementado; testado só por JVM com mocks |
| Skills locais e MCP (F2) | `agent/skills/LocalSkillExecutor.kt`, `McpJsonRpcClient.kt` | Implementado; servidores MCP reais não testados |
| Navegador embutido (F3) | `agent/browser/BrowserUseManager.kt` | Implementado; cliques em sites reais não validados |
| Geração de imagem FLUX (F4) | `agent/media/image/NvidiaFluxSchnellProvider.kt` | Implementado; geração real não validada (sem credencial e sem autorização de custo) |
| Room 1→2 | `data/local/AppDatabase.kt` | Migração instrumentada 4/4 no emulador API 34; `fallbackToDestructiveMigration` removido |
| Spotify | `bridges/SpotifyBridge.kt`, `SpotifyCommandParser.kt`, `SpotifyHandoffMemory.kt` | Implementado; reprodução não é afirmada (handoff) |
| Pausa de voz ao sair do app | `gabi/VoicePauseMemory.kt` | Implementado; ciclo de vida e áudio focus não validados no aparelho |
| Animações de respiração do Quarto | `assets/anim/scene_comer`, `scene_ler`, `scene_dormir`, `scene_comendo_reacao` | Implementado; visual não validado no aparelho |
| Voz `gabi_24l` | `gabi/VoiceProfiles.kt` (padrão `gabi_24l`) | Especificação em código. O Live usa a voz **Kore**, que não é `gabi_24l`. Pocket TTS não está embarcado |

Pendências do handoff que afetam a Etapa 2: validação no aparelho de tudo acima; Gemini Live não homologado; gate de licença ausente (decisão do proprietário, não tratada aqui); remoção de `GEMINI_LIVE_TEST_KEY` pelo proprietário.
