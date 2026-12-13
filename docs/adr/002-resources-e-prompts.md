# ADR-002 — Resources e prompts: especificações explícitas e erros de protocolo

- **Status:** aceito
- **Data:** 2026-12-13
- **Issue:** #4 (fase 3)

## Contexto

A fase 3 expõe o contexto do domínio fictício também como **resources**
(leitura endereçável por URI) e **prompts** reutilizáveis. As garantias das
fases 1 e 2 continuam valendo: somente leitura, recusa de argumentos
desconhecidos e erros sem vazamento.

O caminho natural no Spring AI 2.1.0 seria anotar métodos com `@McpResource`
e `@McpPrompt`. Lendo o código do MCP Java SDK 2.2.0, três pontos pedem outro caminho:

1. **Falha no handler vaza a mensagem.** Resources e prompts não têm
   `isError` como as ferramentas: falham com erro JSON-RPC. Quando o handler
   lança algo que não é `McpError`, `McpServerSession.toJsonRpcError` envia ao
   cliente `error.getMessage()` com código `-32603`. Uma exceção de biblioteca
   levaria nome de classe ou valor interno ao agente, a mesma classe de
   problema do ADR-001.
2. **Argumentos de prompt não são validados pelo SDK.**
   `McpAsyncServer.promptsGetRequestHandler` confere só se o nome existe e
   entrega o mapa de argumentos como veio: sem checar obrigatórios, tipo ou
   campos desconhecidos. Nas ferramentas há duas barreiras (schema no SDK e
   `Argumentos`); nos prompts, sem a nossa, não haveria nenhuma.
3. **URI fora de todo recurso** é respondida pelo próprio SDK, antes de
   qualquer handler: `-32002 "Resource not found"`, com `data: {"uri": ...}`,
   que só devolve a URI que o cliente mandou.

## Decisão

**Resources e prompts registrados como especificações explícitas**, nos beans
`List<SyncResourceSpecification>`, `List<SyncResourceTemplateSpecification>` e
`List<SyncPromptSpecification>`, que a autoconfiguração do Spring AI já
recolhe. O scanner de anotações continua desligado.

- `RecursosDeCredito` define os resources, com URI, nome, título, descrição e
  MIME type, montados sobre os mesmos casos de uso das ferramentas. Nenhum é
  gravável e o servidor não anuncia assinatura (`subscribe: false`).
- `PromptsDeCredito` define os prompts e valida os argumentos: obrigatórios,
  tipo texto, valores aceitos e **recusa de argumento desconhecido**,
  reaproveitando `Argumentos` com os nomes declarados no próprio prompt. É a
  única barreira, e está documentada aqui por isso.
- `ErrosDoProtocolo` envolve todo handler de resource e de prompt e sempre
  responde com `McpError`:

| Situação | Código | Mensagem |
| --- | --- | --- |
| cliente inexistente num resource (`NaoEncontradoException`) | `-32002` | a do domínio, igual à das ferramentas |
| entrada inválida (`ValidacaoException`) e qualquer erro de domínio em prompt | `-32602` | a do domínio |
| qualquer outra falha | `-32603` | mensagem genérica; o detalhe fica no log |

- Para URI fora de todo recurso fica a **resposta padrão do SDK**. Ela é clara,
  usa o código do protocolo e não expõe nada além do que o cliente enviou.
- O texto dos prompts reforça sempre as mesmas regras de contenção: dados
  fictícios, só consulta e simulação, aprovação humana explícita fora do agente
  para ação sensível. Os prompts só citam ferramentas de consulta e simulação,
  e há teste para isso.
- O ID do cliente só entra no texto do prompt e na URI devolvida depois de
  validado pela consulta, então argumento não vira injeção no texto.

## Alternativas consideradas

- **`@McpResource` e `@McpPrompt`.** Herdariam o envio de `getMessage()` em
  falha inesperada e não validariam argumentos de prompt. Também
  misturariam dois estilos de registro no mesmo servidor.
- **Mensagem em português também para URI fora de todo recurso.** Exigiria
  templates "pega-tudo" que apareceriam em `resources/templates/list` como se
  fossem recursos de verdade. O ganho não paga a confusão na listagem.
- **Prompt só com texto, sem anexo.** O agente teria de buscar o contexto
  numa segunda chamada. Com `EmbeddedResource`, o prompt já chega com o resumo
  do cliente ou as políticas, e a ligação entre prompt e resource fica provada.

## Consequências

- Um resource ou prompt novo é uma entrada em `RecursosDeCredito` ou
  `PromptsDeCredito`, não um método anotado.
- O servidor anuncia `resources.listChanged` e `prompts.listChanged` como
  `true`, que é o padrão do Spring AI, mas as listas nunca mudam em execução.
- O texto das políticas (`credit://politicas/limites`) sai das mesmas
  constantes do cálculo e das premissas das simulações, então não diverge do
  comportamento.
- Mensagens do SDK para URI ou prompt inexistente ficam em inglês
  (`Resource not found`, `Invalid prompt name`). As do domínio, em português.
