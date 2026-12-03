# Gabi V4 — APIs e provedores: como deve funcionar e como repetir o Tama V2 Test

Registrado em 02/12/2026. Fonte: o Tama V2 Test instalado no aparelho do dono (teste.8-poco),
onde a criação de imagem funciona, e o código desta base. Sem chaves aqui.

## Regra do dono (atualizada em 03/12; substitui o que havia antes)
1. A única coisa que a pessoa configura são **os provedores**: escolhe na lista e põe a chave.
2. **Uma única trava**, no cadastro: o teste da chave faz um pedido a cada modelo no próprio
   provedor e mostra "funciona", "cobra" ou "não liberado"; "Usar somente gratuitos" oculta os
   outros. **Nenhuma lista de preços guardada no app decide.** Modelo novo é testado quando chega.
   Código: `ai/tama/providers/GabiModelTest.kt`.
   As contas do dono no Groq, no Gemini e na NVIDIA não têm cartão nem cobrança: nelas,
   "funciona" quer dizer gratuito, e o fim da cota é um erro que passa para o próximo modelo.
   O que o teste não consegue ver consulta a lista do app (`assets/models-dev-api.json`), que
   deve ser **atualizada a cada atualização do aplicativo**: antes de compilar uma versão nova,
   baixar `https://models.dev/api.json` por cima desse arquivo (feito em 03/12). Anthropic, OpenAI e xAI contam como
   pagos; imagem não é pedida no teste.
3. No uso não há trava nenhuma: sem autorização por modelo, sem configuração de modelo de
   imagem/voz/visão, sem aviso de custo, sem provedor na conversa. No máximo escolher o modelo
   (opcional) e o nível de esforço, pelo menu.
4. **O app decide sozinho** e passa ao próximo se falhar. Imagem: Agnes primeiro, depois os
   outros cadastrados; no máximo uma pergunta "usar uma vez".
5. O padrão de autorização é o da Gabi: confirmar antes de agir no mundo (ligar, mandar
   mensagem, alarme); o resto é a permissão do próprio Android.
6. Nada é acrescentado ao app sem o dono pedir. A imagem é pedida **na conversa da Gabi** e
   aparece nela (decisão de 03/12, substitui "só no computador"); o computador é para o pesado.
   Regra de 03/12: **o computador e o código vão para a NVIDIA**; o Gemini é para conversar,
   escrever e falar (no trabalho com ferramentas ele fica por último). A escolha é automática,
   sem configuração por uso.
7. As ferramentas continuam escolhidas por palavra-chave (não mandar todas sempre).
8. O modelo de voz da Gabi (`gemini-3.8-live`) é reservado: o computador não o usa.
9. Computador: `nvidia/nemotron-3-ultra-550b-a55b` primeiro (testado em 03/12 pela API: respondeu
   e usou ferramenta). LangGraph para a Gabi: interesse do dono, a avaliar. NVIDIA: o dono é
   desenvolvedor e tem skills e blueprints para trazer depois.

## Como o Tama V2 Test está configurado hoje

### Provedores (5)
| Nome | Tipo | Endereço |
|---|---|---|
| OpenRouter | openRouter | padrão |
| Groq | openAI | https://api.groq.com/openai |
| NVIDIA NIM | openAI | https://integrate.api.nvidia.com |
| Google Gemini | gemini | padrão |
| Agnes Imagem | openAI | https://apihub.agnes-ai.com/v1 |

180 modelos (OpenRouter 115, NVIDIA 30, Agnes 13, Groq 11, Gemini 11).

### Grupos (revezamento, estratégia "fallback")
| Grupo | Modelos |
|---|---|
| OpenRouter | inclusionai/ling-3.2-flash:free |
| Agnes Imagem (reserva "always") | agnes-image-2.1-flash |
| Groq | openai/gpt-oss-120b, qwen/qwen3.8-27b, openai/gpt-oss-20b |
| Google Gemini | gemma-4-31b-it |
| NVIDIA NIM | google/gemma-3-12b-it, bigcode/starcoder2-15b, poolside/laguna-xs-2.1 |
| Voice Input / Voice Output | membros sem modelo de texto |

### Onde fica no aparelho
| Arquivo | Conteúdo | Pode copiar entre apps? |
|---|---|---|
| `databases/provider.db` | provedores, modelos, grupos | sim, não tem chaves |
| `shared_prefs/tama_auto_models.xml` | escolha automática ligada, autorizações por rota (`approved`, `image_approved`), capacidades | sim, vale com o mesmo `provider.db` |
| `shared_prefs/provider_secrets.xml` | chaves | não conferido; cadastrar de novo |

Cópia local de `provider.db` e `tama_auto_models.xml`:
`C:\CRiando coisa nova\Backup-celular\config-tama-v2-test-02-12` (fora do repositório).

## O "mini cérebro" que já existe no código (`ai/tama`)
Decisões prontas, sem perguntar a um modelo:

| Peça | O que faz |
|---|---|
| `router/TurnRouter` | olha o pedido e define o que ele precisa: conversa, ferramentas, visão ou criar imagem |
| `router/ShortcutParser`, `ImageShortcutEligibility`, `media/ImageShortcutRunner` | pedido claro de imagem vai direto ao gerador, sem passar por modelo de conversa |
| `media/AutoImageSelection`, `router/AutoImageRouter` | escolhe o modelo de imagem autorizado |
| `router/ModelRouter`, `GroupFallback`, `AutoModelFailure` | escolhe o modelo e troca quando há falha recuperável |
| `router/ModelHealth` | respeita o limite por minuto e a espera de cada provedor |
| `router/ImageRetryOffer` | depois de uma imagem que falhou, "sim" ou "tenta de novo" (até 5 min) repete o último pedido |
| `router/ImageConversationQuestion` | responde sozinho sobre a última imagem (ler, editar, custo) |
| `router/GabiPreference` | ordem de preferência dos modelos de conversa |

## Onde o mini cérebro entra
- **Computador (TAMA V2):** antes de chamar qualquer modelo, `TurnRouter` define o que o pedido
  precisa; "gera uma imagem de..." vai direto ao gerador (`ShortcutParser`); "tenta de novo"
  repete (`ImageRetryOffer`); falhas e limites trocam de provedor (`ModelRouter`, `ModelHealth`).
  Só funciona com a escolha automática ligada, que agora é o padrão.
- **Quem manda é a Gabi** (decisão de 03/12): ela recebe o pedido e aciona o mini cérebro ou o
  computador. O que é demorado vai por `use_computer` (`com/gabi/assistant/computer`), com
  todas as ferramentas, em segundo plano. O que é simples ela faz com as ferramentas dela.
- **Voz:** Gemini Live; não há reserva de voz.
