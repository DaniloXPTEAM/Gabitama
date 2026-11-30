# Matriz de capacidades: Tama V2 (fonte completa) × GabiTama

Data: 2026-11-30. Branch `arena/186c3b10-gabitama`.

**Escopo deste documento:** inventário de **presença no código**, não de funcionamento. Cada linha conta arquivos `.kt` que citam o termo. Uma contagem alta **não** prova que a função foi integrada, e uma contagem baixa **não** prova que ela falta. Este documento não é um teste de capacidade.

Fonte do Tama V2: `DaniloXPTEAM/tama-v2`, branch `main`, commit `3711f582`, clonado para inspeção (cópia temporária fora do repositório). Tama V2 tem 1.252 arquivos `.kt`, 147 pacotes Kotlin distintos e 4.175 arquivos no total. GabiTama tem 227 arquivos `.kt` no diretório `android/`.

## 1. Bloqueio de licença que precede qualquer integração

O próprio Tama V2 declara, em `LICENCIAMENTO_TAMA.md` e `NOTICE`, o seguinte:

- A árvore contém nanoMuse e código derivado do OpenMinis 1.13, sob GPL-3.0.
- A licença MIT (`LICENSE-TAMA-MIT`) cobre apenas as contribuições próprias do autor. **Não presume que um diretório inteiro é exclusivamente MIT.**
- Texto MIT não transforma o aplicativo inteiro em MIT.
- Não há inventário de autoria por arquivo.
- O repositório do Tama V2 tem `LICENSE` com GPL-3.0 na raiz.

Logo, integrar o Tama V2 "como um todo" traz código GPL-3.0 para o GabiTama. O aplicativo resultante não pode ser tratado como MIT. Essa decisão cabe ao proprietário.

Dependências vendorizadas no Tama V2 com licenças não MIT: `deps/proot` (GPL-2.0), `deps/talloc` (LGPL-3.0+), `deps/ffmpeg-patch`, `deps/lame-3.100` (LGPL), `deps/ish` (GPL-3.0), `deps/rclone-mobile` (licença a verificar).

## 2. Matriz de presença (contagem de arquivos `.kt` que citam o termo)

| Capacidade | Tama V2 | GabiTama | Situação registrada |
|---|---:|---:|---|
| Sandbox / sessão | 150 | 44 | parcial: sandbox portado, falta confirmar paridade |
| PRoot / runtime Linux | 75 | 35 | parcial; GPL-2.0 |
| Ferramentas (tool) | 325 | 36 | parcial |
| Live (voz em tempo real) | 354 | 56 | parcial |
| Imagem | 323 | 36 | parcial; geração FLUX em 12 arquivos da Gabi |
| Navegador | 152 | 27 | parcial |
| Voz / fala | 109 (voice) / 93 (speech) | 38 / 10 | parcial; `gabi_24l` preservada |
| Gemini | 76 | 41 | presente |
| Skills | 65 | 27 | parcial |
| MCP | 48 | 17 | parcial; não confirmada a paridade |
| Computador próprio | 48 | 41 | parcial; helper separado |
| Nuvem (cloud) | 165 | 4 | **ausente na prática** |
| Backup | 90 | 5 | **ausente na prática** |
| Avatar | 78 | 13 | parcial; identidade Gabi preservada |
| Notificações | 54 | 21 | parcial |
| Acessibilidade | 36 | 7 | parcial |
| Spotify | 0 | 27 | só no GabiTama (não existe no Tama V2) |
| FLUX | 1 | 12 | só no GabiTama |
| WebP / animações | 30 | 13 | parcial |

Os números medem presença, não paridade. "Parcial" significa que o termo aparece nos dois lados, sem que eu tenha verificado o comportamento.

## 3. Lacunas identificadas por evidência de código

- **Nuvem e backup:** o Tama V2 tem 165 e 90 arquivos com esses termos, e o GabiTama tem 4 e 5. A ausência é clara pela contagem.
- **Organização por pacote:** o Tama V2 organiza 147 pacotes (`ui`, `data`, `provider`, `sandbox`, `speech`, `backup`, `config`, `auth`, `tools`, `browser`, `hub`, `hands`, `pet`, `guard`, `sync` etc.). O GabiTama tem uma estrutura própria, com outra organização.
- **Pet / camada Pet:** o Tama V2 tem `io.github.nanomuse.pet` (36 arquivos). Este pacote não deve entrar: a própria auditoria do projeto marca "zero camada Pet" como requisito.

## 4. O que não foi feito

- Nenhuma integração de código foi executada nesta etapa.
- Nenhum arquivo de código do GabiTama foi alterado.
- A matriz não substitui testes de funcionamento de cada capacidade.
- A integração completa exige decisão do proprietário sobre licença (seção 1) antes de qualquer distribuição. Desenvolvimento interno pode continuar, mas o aplicativo resultante não pode ser publicado como MIT.

## 5. Próximo passo técnico proposto

1. Mapear, por pacote do Tama V2, quais arquivos são autorais do autor e quais são de nanoMuse/OpenMinis, para saber exatamente o que é GPL.
2. Decidir, pelo proprietário, a licença do conjunto ou a remoção dos trechos GPL.
3. Só então portar cada bloco para o GabiTama, com teste de funcionamento por capacidade.
