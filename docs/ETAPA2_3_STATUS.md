# Status da integração Gabi + Tama V2 (Etapas 2, 3 e 4)

Branch: `arena/186c3b10-gabitama` · Último commit validado no CI: `819f9e3` (success).

## Etapa 2 — integração

| Item | Situação | Evidência |
|---|---|---|
| Home da Gabi é a entrada do app | Feito | `AppNavigation` (`Routes.SESSION_LIST` → `NovoAgenteNavGraph`) |
| Home do Tama preservada em rota própria | Feito | `Routes.TAMA_HOME` → `NanoMuseHome`; acesso pelo botão “Abrir Tama V2” na Home da Gabi |
| Compartilhamento cai na Home do Tama | Feito | ajuste no efeito de `ShareCoordinator` |
| Banco: Gabi no `minis.db` do Tama | Feito | `AppDatabase` v13, 8 entidades e 8 DAOs da Gabi; CI 1 em `8f0a667` |
| Migração 12→13 só cria tabelas | Feito | `MIGRATION_12_13`; downgrade 13→12 no-op |
| Importação de `novo_agente_hb.db` | Feito no código, **não validado com dados reais** | `GabiLegacyDb.importFrom`, executado na abertura do banco, idempotente por tabela |
| Avatar, animações e voz `gabi_24l` | **Não validado no aparelho** | assets em `assets/avatar` (1137) e `assets/anim` (574), caminhos que o código da Gabi lê (commit `478388f`); CI não executa a interface |
| Pet | Fora do escopo (decisão do usuário) | — |
| Backup | Sistema do Tama V2 (decisão do usuário) | — |

## Etapa 3 — build e testes

- Build debug (`:app:assembleDebug`): **success** no CI `819f9e3`.
- Teste JVM `GabiLegacyDbSchemaTest`: confere o mapeamento de importação com o schema v2 exportado da Gabi (8 tabelas, colunas na mesma ordem). Passa no CI `819f9e3`.
- Ainda **não executados no CI**: testes instrumentados de migração Room (12→13) e dos DAOs em dispositivo. Precisam de emulador.

## Etapa 4 — Drive

- Pasta de trabalho: `GabiTama-backup-27nov-f3-f4a17d9` (id `1Lry4PVwS2zIXOnSDRyl42LwIyXKgmrc6`), onde está o handoff v38 usado nesta sessão.
- Documentos enviados nesta etapa: ver seção “Entregáveis” abaixo.

## Pendências reais

1. Arquivo `novo_agente_hb.db` exportado do aparelho da Gabi (não existe no repositório nem no Drive; o relatório de recuperação de 28/11 não o cita).
2. Teste no aparelho: avatar, animações e voz `gabi_24l`.
3. Testes instrumentados de migração em emulador.
4. Licença: não tratada aqui, por pedido do usuário.
