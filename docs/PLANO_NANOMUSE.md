# O que aproveitar do NanoMuse depois da 1.0.9 (análise de 03/12/2026)

Nossa base é a 1.0.9 (29/10). Eles publicaram a 1.0.10 "Bridge" (25/11) e seguem mudando.
Regra do dono: **espelhar, não copiar e colar**. Cada item é reescrito para o nosso código,
um por vez, testado no aparelho antes do próximo. Nada aqui foi alterado ainda.

## Já temos (nada a fazer)
- Trava de repetição nas Mãos: avisa na 3ª vez e para na 6ª (`hands/HandsOperator.kt`).
- Tarefa vazia ou com erro não é entregue como pronta: corrigido por nós em `GabiComputer`.
- MCP no Android: o transporte (`minis-mcp-cli/transport/http.py`) é igual ao deles hoje. Eles
  não corrigiram nada que resolva o problema do dono com o NotebookLM; precisa de teste nosso.

## Fase A — correções pequenas, com ganho certo (depois dos testes desta versão)
| # | O que | Situação no nosso código | Como fazer | Como testar |
|---|---|---|---|---|
| A1 | Habilidades: descrição inteira e todas as ligadas | Corta em 200 letras e mostra só 20 (`SkillRepository.kt`) | Subir para 1024 letras e rever o limite | Carregar uma skill longa e pedir algo que dependa do fim da descrição |
| A2 | Balões vazios entre os passos; erro que dá para copiar; rascunho mantido | Não verificado | Conferir na tela antes de mexer | Tarefa com várias ferramentas; falha de envio |
| A3 | Não puxar a tela para baixo enquanto a pessoa lê mensagens antigas | Não verificado | Parar o acompanhamento ao rolar para cima | Rolar durante uma resposta longa |

## Fase B — confiabilidade em tarefas longas (investigar antes)
| # | O que | Situação | Observação |
|---|---|---|---|
| B1 | Não esquecer o pedido depois de muitas ferramentas; "continue" com contexto | Não verificado | Comparar a compactação deles com a nossa |
| B2 | Tamanho do contexto conforme o modelo, encurtando resultados antigos | Há código de orçamento nosso; não comparado | Importa porque trocamos de modelo no meio |
| B3 | Repetir resposta interrompida no meio (provedores compatíveis com OpenAI) | Não verificado | Reduz o "erro do provedor" |

## Fase C — segurança (decidir com o dono)
| # | O que | Recomendação |
|---|---|---|
| C1 | O navegador dela só usa o endereço público que foi conferido (evita alcançar aparelhos da rede local) | Fazer, cuidando para não bloquear os endereços locais que o dono usa (FreeLLMAPI) |
| C2 | HTML escrito pelo agente deixa de rodar scripts | **Não fazer como eles**: o diário e outros sites parariam |
| C3 | Navegador recusa páginas locais e endereços próprios | **Não fazer como eles**: ela usa isso para ver o site que criou |

## Fase D — ideias para as etapas novas
- Tela em segundo plano (Android 14+, acessibilidade, janela flutuante, depuração sem fio):
  referência para a etapa 4 (computador) e a etapa 6 (miniatura). Exige configuração no aparelho.
- Feed que prepara coisas a partir de compromissos e avisa mudanças: referência para o Feed e
  para o "aprender com o uso". Eles ligaram por padrão; no nosso, decidir com o dono.
- Cor de fundo das conversas em Aparência: referência para os temas.

## Fora
Nuvem e cobrança deles, computador de mesa, iPhone, bloqueio do app por senha ou digital
(o controle dos pais fica para o final, por decisão do dono).

## Falta nosso, que apareceu na análise
As habilidades existem só no computador: **a conversa da Gabi não as enxerga**, e o dono definiu
que habilidades são da Gabi.

## Classificação (03/12, depois de conferir o código)
| Item | Esforço | Essencial? | Situação |
|---|---|---|---|
| A1 habilidades inteiras (e na conversa da Gabi) | fácil | sim | FEITO, falta compilar e testar |
| Não prometer sem fazer; insistir até terminar o site (nosso) | fácil | sim | FEITO, falta compilar e testar |
| A2 erro que dá para copiar | fácil | não | JÁ EXISTIA (ficha de detalhe do erro) |
| A3 não puxar a tela ao rolar | fácil | não | JÁ EXISTIA (userScrolledAway) |
| B3 manter o texto de resposta interrompida | fácil | sim | JÁ EXISTIA no provedor compatível com OpenAI |
| A2 balões vazios entre passos | fácil | não | não visto nos testes; conferir quando aparecer |
| C1 navegador só no endereço conferido | médio | sim, antes de dar a outra pessoa | a fazer |
| B1/B2 tarefas longas e contexto por modelo | médio | sim se o site continuar parando | a investigar |
| Feed que acompanha compromissos | demorado | não | referência para o Feed |
| Tela em segundo plano | demorado | não | referência para etapas 4 e 6 |

