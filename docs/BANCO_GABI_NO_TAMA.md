# Banco da Gabi na base Tama V2 — decisão e mapeamento

Status: **decisão de coexistência não destrutiva aplicada; cópia de linhas para o banco do Tama ainda não feita.**

## Fatos verificados no código
- Banco do Tama V2: `minis.db` (`com.openminis.app.data.db.AppDatabase`), `applicationId = ai.tama.assistant`.
- Banco da Gabi: `novo_agente_hb.db` (`com.novoagentehb.app.data.local.AppDatabase`), versão 2, migração `MIGRATION_1_2` já existente.
- Os dois arquivos são distintos: não há colisão de nome de arquivo nem de tabela entre os bancos.
- Tabelas da Gabi: `chat_messages`, `memory_items`, `goals`, `reminders`, `feed_events`, `task_receipts`, `skill_records`, `browser_history` (8 entidades).

## Decisão aplicada (nesta etapa)
1. O banco da Gabi **não é alterado**: o grafo da Gabi (rota `GABI`) continua abrindo `novo_agente_hb.db` como antes. Nenhum dado é apagado, sobrescrito ou recriado.
2. O banco do Tama (`minis.db`) **não é alterado** por esta etapa.
3. Nenhuma tabela da Gabi é recriada dentro do `minis.db`.

## Próximo passo (pendente) — migração para o banco do Tama
- Para cada tabela da Gabi, definir a tabela de destino no `minis.db` (ou manter separada, se não houver equivalente).
- Copiar linhas por `INSERT ... SELECT` a partir do arquivo da Gabi, anexado como banco secundário, em transação única, sem `DROP`.
- Validar contagens por tabela antes e depois, e manter `novo_agente_hb.db` intacto como cópia de segurança.
- Só depois disso remover o acesso direto ao arquivo da Gabi, em commit próprio.

Enquanto o passo pendente não for concluído, a Etapa 2 não está completa quanto ao banco.

## Atualização — minis.db v13 (commit 2990741, CI success)
- `minis.db` passou para a versão 13. A migração 12→13 só cria as 8 tabelas da Gabi, com o mesmo schema da Gabi v2. Não toca em dados existentes.
- Downgrade 13→12 é no-op; `DatabaseVersionGuard.CODE_DB_VERSION` = 13.
- `GabiLegacyDb.importFrom(db, arquivo)` copia linhas de um `novo_agente_hb.db` com `ATTACH` + `INSERT OR IGNORE`, uma vez por tabela, com registro em `gabi_import_log`. Arquivo ausente = nada a fazer.

### Limite importante
- O banco instalado da Gabi fica no sandbox do pacote antigo `com.novoagentehb.app`. O Tama (`ai.tama.assistant`) não consegue lê-lo diretamente.
- Portanto a importação precisa de um arquivo `novo_agente_hb.db` fornecido explicitamente (exportado do aparelho da Gabi). Ainda não há tela para escolher esse arquivo.
- Pendente: (a) fornecer o arquivo; (b) chamar `importFrom` na abertura do banco; (c) trocar as leituras da Gabi para o `minis.db`.
