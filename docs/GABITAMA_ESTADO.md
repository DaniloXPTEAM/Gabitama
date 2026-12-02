# GabiTama — estado em 02/12/2026

## O que é
Código do TAMA V2 (`DaniloXPTEAM/tama-v2`, ramo `arena/cfeb18b9-tama-v2`, commit `45c3a4f`)
com a Gabi por cima (Etapas 2 e 3). Pacote Android em `android/src/android`.

## Regras do dono
- A personagem é somente a Gabi, uma criança. Nenhum mascote animal em menu, tela,
  notificação ou sobre outros apps.
- "Quarto" é o quarto da Gabi (`com/novoagentehb/app/ui/habitat/QuartoGabiScreen.kt`, nome
  interno antigo "habitat"). Não confundir com o Habitat do mascote.
- Um único branch: `main`.

## O que foi feito em 02/12
- Aplicada a diferença `3711f582..45c3a4f` do tama-v2 sobre a Etapa 2/3, sem conflitos.
- Mascote sem acesso: barra, cabeçalho, perfil e rota `tama/pet` (a rota só volta).
  O código do mascote (`ai/tama/pet`, `io/github/nanomuse/pet`) continua no projeto porque o
  chat, as skills e as metas registram eventos nele.
- Automações: ficou só `validacao-base-tama.yml`, que compila no `main`.
- Branches `arena/*` encerrados. Pontas antigas: `95eef0c`, `3196cc3`, `660f4bf` (todas
  contidas no `main`). `main` anterior: `f1fb03e`.

## O que ainda não está comprovado
- A união **compilou** em 02/12 (`2f34f5b`, APK debug montado e teste de mapeamento do banco
  aprovado), após corrigir `nmChoosingName` fora de escopo no `ChatScreen.kt` (vinha do TAMA V2).
  A automação não publica APK.
- Nada testado em aparelho. Importação de `novo_agente_hb.db` não validada com dados reais.
- Telas do Tama ainda não revisadas visualmente (pode haver imagem ou texto que não seja da Gabi).
- Testes instrumentados do mascote não são executados e podem falhar com os acessos desligados.

## Documentos anteriores (histórico)
`PASSO1_BASE_TAMA.md` (a base citada, `3711f582`, foi substituída), `ETAPA2_3_STATUS.md`,
`BANCO_GABI_NO_TAMA.md`, `COMPARACAO_FUNCOES_GABI_SOBRE_TAMA.md`.
