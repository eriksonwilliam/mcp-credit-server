# ADR-001 — Borda MCP: registro das ferramentas, erros e Origin/Host

- **Status:** aceito
- **Data:** 2026-12-12
- **Issue:** #2 (fase 1)

## Contexto

A fase 1 expõe as primeiras ferramentas. Dois requisitos moldam a borda MCP:

1. erros de entrada devem chegar ao agente como mensagem útil, sem stack trace
   e sem dado interno além do ID que o próprio chamador informou;
2. antes da primeira ferramenta, o endpoint HTTP precisa validar `Origin` e `Host`.

O caminho natural no Spring AI 2.1.0 é anotar métodos com `@McpTool`. Lendo o
código do callback síncrono (`AbstractSyncMcpToolMethodCallback`), qualquer
`RuntimeException` vira um resultado de erro com
`e.getMessage() + rootCause.getMessage()`. Uma falha de conversão de argumento
ou um erro inesperado devolveriam ao agente mensagens de biblioteca, com nomes
de classe e valores internos.

## Decisão

**Ferramentas registradas como `SyncToolSpecification` explícitas**, num bean
`List<SyncToolSpecification>` que a autoconfiguração do Spring AI já recolhe.
O scanner de `@McpTool` fica desligado (`annotation-scanner.enabled: false`).

- `FerramentasDeConsulta` define nome, descrição e **schema de entrada escrito
  à mão** (com `pattern`, `minimum`, `maximum` e `additionalProperties: false`).
- O **schema de saída é gerado** a partir do record de resposta pelo mesmo
  gerador do Spring AI (`McpJsonSchemaGenerator`), então não diverge do código.
- `TradutorDeFerramentas` é o único handler. Um `ErroDeDominio` sai com a
  mensagem do domínio, escrita para o chamador. Qualquer outra falha sai como
  mensagem genérica e o detalhe vai para o log.
- O SDK valida a entrada contra o schema antes do handler
  (`validateToolInputs`, ligado por padrão), e `Argumentos` repete a checagem
  de tipo como segunda barreira.

**Origin/Host com o validador oficial do SDK**: `DefaultServerTransportSecurityValidator`
(MCP Java SDK 2.2.0), ligado ao transporte Streamable HTTP por um
`McpServerCustomizer<WebMvcStreamableServerTransportProvider.Builder>`. Hosts e
origens permitidos ficam em `mcp-credit.http`. Lista de hosts vazia impede o
servidor de subir, porque o validador trataria a lista vazia como "não checar".

## Alternativas consideradas

- **`@McpTool` com `try/catch` em cada método.** Não resolve: falhas de
  conversão de argumento acontecem antes do método e continuam vazando. Além
  disso, o callback concatena mensagem e causa raiz, duplicando o texto.
- **Filtro servlet próprio para Origin/Host.** Duplicaria o que o SDK já faz no
  ponto certo do transporte, para GET, POST e DELETE.
- **Schema de saída escrito à mão.** É mais verboso e pode divergir do record
  sem nenhum teste perceber. O SDK também valida `structuredContent` contra o
  schema, então um schema gerado garante coerência.

## Consequências

- Uma ferramenta nova é uma entrada em `FerramentasDeConsulta`, não um método
  anotado. Quem conhece o idioma `@McpTool` precisa ler este ADR.
- Mensagens de validação produzidas pelo SDK saem no idioma do locale da JVM
  e citam a regra do schema, não o valor enviado. Os testes não dependem do idioma.
- Requisição sem `Origin` (cliente que não é navegador) é aceita, desde que o
  `Host` seja permitido. Esse é o comportamento do validador do SDK.
- O stdio não passa por essa validação. Ele não é acessível pela rede.
