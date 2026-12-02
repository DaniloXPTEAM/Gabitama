# GabiTama — estado em 02/12/2026

## Linhas Gabi e produtos Tama (registro do usuário, 02/12/2026)

**Linha Gabi (sem mascote animal):**
1. **Gabi (legacy)**: a primeira assistente, voz ElevenLabs. `com.gabi.assistant`, ramo `celular-confirmado-15-10`.
2. **Gabi V2** ("Gabi Live"): a mesma Gabi, só com o sistema de voz trocado de ElevenLabs para Gemini Live. `com.gabi.assistant.live`.
3. **GabiTama**: começou no próprio código da Gabi (`NOVO_AGENTE_HB`, `com.novoagentehb.app`, o primeiro GabiTama). É a base do Tama V2 com a Gabi por cima. O "GabiTama Final" gerado em 02/12 (repositório `DaniloXPTEAM/Gabitama`) é o **último produto com o nome GabiTama**.
4. **Gabi HB**: nome da linha **daqui para a frente**. Não existirá mais produto novo chamado GabiTama.

**Outros produtos, separados da linha Gabi:** **Tama V1**, **Tama V2** e **Muse AI**.

**Regra para não confundir:** "Tama" vem de Tamagotchi, ou seja, dos mascotes. Produto com nome **Gabi** não tem parte de Tamagotchi nem mascote. O "Quarto" é da Gabi; o "Habitat" é do mascote do Tama. O Tama V2 é um assistente com a mesma função da Gabi, feito de outro jeito; "Tama V2 Test" é do Tama V2, não é Gabi.
O usuário dita por voz: nas falas, "HB" pode ser a transcrição de "Gabi"; na dúvida, perguntar.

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
