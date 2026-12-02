# Status da integração Gabi + Tama V2 (Etapas 2, 3 e 4)

Branch: `arena/186c3b10-gabitama` · Último commit validado no CI: `5ba8ca2` (success).

## Etapa 2 — integração

| Item | Situação | Evidência |
|---|---|---|
| Home da Gabi é a entrada do app | Feito | `AppNavigation` (`Routes.SESSION_LIST` → `NovoAgenteNavGraph`) |
| Home do Tama preservada em rota própria | Feito | `Routes.TAMA_HOME` → `NanoMuseHome`; acesso pelo botão "Abrir Tama V2" na Home da Gabi |
| Banco: tabelas da Gabi no `minis.db` do Tama | Feito | `AppDatabase` v13, 8 entidades e 8 DAOs da Gabi (commit `2990741`, CI success) |
| Migração 12→13 só cria tabelas | Feito | `MIGRATION_12_13`; downgrade 13→12 sem perda de dados |
| Importação de `novo_agente_hb.db` | Feito no código, **não validado com dados reais** | `GabiLegacyDb.importFrom`, executado na abertura do banco, idempotente por tabela |
| Assets do avatar e das animações | Feito no código, **não validado no aparelho** | `assets/avatar` (1137 arquivos) e `assets/anim` (574), caminhos que o código da Gabi lê (commit `478388f`) |
| Voz `gabi_24l` e perfis B2/C2 | Mantidos no código, **não validados no aparelho** | `VoiceEngineCoordinator`, `AppPreferences` |
| Pet | Fora do escopo (decisão do usuário) | — |
| Backup | Sistema do Tama V2 (decisão do usuário) | — |

## Etapa 3 — build e testes

- Build debug (`:app:assembleDebug`): success no CI `5ba8ca2`.
- Teste JVM `GabiLegacyDbSchemaTest`: confere o mapeamento de importação contra o schema v2 da Gabi (8 tabelas). Passa no CI `5ba8ca2`.
- Não executados no CI: testes instrumentados de migração Room 12→13 e dos DAOs, que exigem emulador ou aparelho.

## Etapa 4 — Drive

- Pasta única de entregáveis: `GabiTama-backup-27nov-f3-f4a17d9` (id `1Lry4PVwS2zIXOnSDRyl42LwIyXKgmrc6`).
- Documentos desta etapa estão nessa pasta com a versão atual do repositório.

## Pendências reais

1. Arquivo `novo_agente_hb.db` exportado do aparelho da Gabi. Não está no GitHub, no Drive nem no disco.
2. Teste no aparelho: avatar, animações, voz `gabi_24l` e Home composta. Depende de autorização para APK de teste.
3. Testes instrumentados de migração em emulador.
4. Licença: não tratada aqui, por pedido do usuário.
