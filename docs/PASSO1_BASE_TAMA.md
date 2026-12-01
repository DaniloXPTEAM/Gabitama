# Passo 1: base do app trocada pelo Tama V2

Data: 2026-11-23. Branch: `arena/186c3b10-gabitama`.

## O que foi feito

- A árvore do app passou a ser a do repositório `DaniloXPTEAM/tama-v2`, branch `main`, commit `3711f582`.
- O histórico do GabiTama foi mantido. O commit de troca tem como pai `a8c98aa` e nada foi reescrito, sem force push.
- Os workflows antigos do GabiTama saíram da árvore. Ficou um único workflow de verificação, `validacao-base-tama.yml`, que compila o APK debug sem exportar artefato.

## O que saiu da árvore (ainda existe no histórico)

Comparação entre `a8c98aa` (GabiTama) e a árvore atual:

| Situação | Quantidade de arquivos |
|---|---|
| Só no GabiTama (saíram da árvore) | 2427 |
| Só no Tama (entraram) | 4107 |
| Mesmo caminho, conteúdo diferente | 5 |

Partes da Gabi que saíram e precisam voltar na Etapa 2:

- Avatar e animações (`android/app/src/main/assets/avatar` e `anim`): 1711 arquivos, cerca de 81,6 MB. **Não estão no build do Tama.**
- Código próprio da Gabi (`gabi`, `bridges`): 28 arquivos.
- Testes, workflows e documentação antiga do GabiTama.

Para recuperar qualquer caminho: `git show a8c98aa:<caminho>` ou `git checkout a8c98aa -- <caminho>`, sempre com caminhos explícitos.

## Não incluído neste passo

- Voz `gabi_24l`, B2/C2, Spotify, FLUX, Chat, Home e HB: aplicação na Etapa 2.
- Validação em aparelho: não feita.
- Licenciamento: fora do escopo deste documento.

## Cópias de segurança

- `.backup-passo1-antes/` (fora do Git): cópia completa do estado de `a8c98aa` e os 8 arquivos modificados que estavam no disco antes da troca.
