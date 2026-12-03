# Gabi V4 — APIs e provedores: como deve funcionar e como repetir o Tama V2 Test

Registrado em 02/12/2026. Fonte: o Tama V2 Test instalado no aparelho do dono (teste.8-poco),
onde a criação de imagem funciona, e o código desta base. Sem chaves aqui.

## Regra do dono
1. A única coisa que a pessoa configura são **os provedores**: escolhe numa lista e põe a chave.
2. **O app decide sozinho** qual provedor, chave e modelo usar para cada pedido da conversa
   (texto, ferramentas, ler imagem, criar imagem, voz), e passa ao próximo se falhar.
3. Nada de telas pedindo "modelo que enxerga", "modelo de imagem" etc.
4. Não repetir no app da Gabi as muitas formas de configurar que o Tama tem.
5. Tudo gratuito. A chave do Agnes cadastrada não cobra (só limita imagens por minuto).
6. A Gabi é uma criança e o app é usado em casa: recusar nudez e conteúdo sexual.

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
| `router/AutomaticCostGuard` | no app de teste, escolha automática exige autorização separada |

## Como levar para a Gabi V4 (etapa 2)
1. Copiar `provider.db` e `tama_auto_models.xml` para a área do Tama dentro da Gabi V4.
2. Cadastrar as chaves dos 5 provedores.
3. Nos Ajustes da Gabi: uma lista de provedores e o botão "Adicionar provedor". Mais nada.
4. Ao adicionar um provedor gratuito, já marcar as autorizações de uso automático, para
   não pedir confirmação a cada imagem. Modelo pago nunca entra sozinho.
5. Ligar a conversa e a voz da Gabi ao mesmo roteador (`TurnRouter` e `ModelRouter`), para
   "cria uma imagem de…" funcionar também falando com ela.
6. Acrescentar o bloqueio de nudez e conteúdo sexual antes de qualquer geração.
7. Testar no aparelho: imagem, ler uma imagem anexada, "tenta de novo" e troca de provedor.
