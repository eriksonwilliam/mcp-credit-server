# ADR-005 — Observabilidade sem vazamento: traces, métricas e logs

- **Status:** aceito
- **Data:** 2026-12-13
- **Issue:** #6 (fase 5)

## Contexto

A fase 5 pede logs estruturados, métricas e traces das chamadas MCP com
OpenTelemetry, health e readiness, e uma visualização local. O servidor recebe
entrada não confiável de agentes de IA, e a fase 4 já garantiu que token e
valores de argumento não aparecem em log, auditoria nem resposta. A
observabilidade não pode abrir um canal novo de vazamento.

As regras desta fase:

- ID só como atributo de span;
- métrica só com `outcome` e `reason`, ambas de um enum;
- `domain` e `application` sem Micrometer;
- log sem token e sem valor de argumento;
- auditoria da fase 4 mantida.

O Spring AI 2.1 não instrumenta o servidor MCP: não há observação para
`tools/call`, `resources/read` ou `prompts/get`.

## Decisão

**Instrumentação própria em `infrastructure.observabilidade`, com Micrometer
Tracing sobre OpenTelemetry e Micrometer para as métricas, a partir dos
starters do próprio Spring Boot.**

- `Instrumentacao` é o ponto único de cada chamada. Os mesmos lugares que já
  auditavam passam a chamá-la: `TradutorDeFerramentas`, `ErrosDoProtocolo` e
  `FiltroDeSegurancaMcp`. Ela abre o span, mede a duração e, ao encerrar, grava
  a linha de auditoria, a métrica e os atributos finais do span.
- Cada destino recebe uma parte diferente, de propósito:

| Destino | O que leva | O que nunca leva |
| --- | --- | --- |
| Métrica `mcp.chamadas` (timer com histograma) | tags `outcome` (`sucesso`, `recusado`, `erro`) e `reason` (enum `Motivo`) | ferramenta, cliente, ID, qualquer texto do cliente |
| Span `<tipo> <alvo>` | `mcp.tipo`, `mcp.alvo`, `mcp.cliente`, `mcp.canal`, `outcome`, `reason` e `credit.cliente_id` | valor de argumento, URI crua, token |
| Linha de auditoria | campos da fase 4 mais `traceId` | valor de argumento, ID do cliente, token |

- `credit.cliente_id` só entra no span depois de passar por
  `ClienteId.ehValido`. Um texto de injeção no lugar do ID não vira atributo.
- `Motivo` é um enum fechado e determina o desfecho e o `Resultado` da
  auditoria. Uma tag nova na métrica exige mudar o enum, e os testes cobrem
  isso.
- A métrica automática `http.server.requests` fica desligada
  (`management.metrics.enable`). Ela traria `uri`, `status`, `method` e
  `exception`, fora da regra das duas tags. As recusas da borda HTTP (401, 403,
  413, 429) já entram em `mcp.chamadas`. As métricas da JVM continuam.
- O span de cada chamada é filho do span HTTP do Spring. O handler do SDK roda
  na thread da requisição, então o contexto se propaga sem configuração extra.
- `management.tracing.sampling.probability: 1.0`. O padrão do Boot (10%)
  esconderia a maior parte das chamadas na demonstração.

### Logs

- A linha de auditoria continua sendo o log estruturado por chamada, com
  ferramenta, duração e resultado, e ganha `traceId`.
- O padrão de console do Boot já inclui `[traceId-spanId]` em toda linha.
- Para JSON completo no console há o formato ECS do próprio Boot, sem
  dependência nova: `--logging.structured.format.console=ecs`. Ele fica opcional
  para não mudar a leitura local nem as fumaças.

### Health e readiness

- Só no HTTP: `/actuator/health/liveness` e `/actuator/health/readiness`
  respondem `{"status":"UP"}`, sem componentes nem detalhes, e ficam fora do
  token. Probe não envia credencial, a resposta não traz dado nenhum e o
  servidor só escuta em loopback.
- Nenhum outro endpoint do actuator é exposto.
- O stdio não tem health, porque esse transporte não tem como servir um
  endpoint.

### Exportação e visualização local

- O OTLP fica **desligado por padrão**: sem endpoint de trace e com
  `management.otlp.metrics.export.enabled: false`. Sem coletor, o servidor não
  tenta enviar nada nem enche o log de erro de conexão.
- O perfil `otel` liga a exportação para `OTEL_EXPORTER_OTLP_ENDPOINT` (padrão
  `http://localhost:4318`), com passo de 5 s nas métricas e de 1 s nos traces.
- O `docker-compose.yml`, no perfil `observabilidade`, sobe
  `grafana/otel-lgtm:0.43.0` em loopback. O painel do projeto é provisionado do
  repositório (`observabilidade/grafana/`) e os datasources vêm provisionados
  pela imagem.

## Dependências

- `spring-boot-starter-actuator`: health, probes e o `MeterRegistry`.
- `spring-boot-starter-opentelemetry`: Micrometer Tracing com a ponte OTel, o
  SDK OpenTelemetry e os exporters OTLP de trace e de métrica.
- `opentelemetry-exporter-sender-jdk` no lugar do sender OkHttp, que fica
  excluído. O envio usa o `HttpClient` do JDK, e saem do classpath OkHttp, Okio
  e a stdlib do Kotlin.
- Nenhuma dependência de teste nova. Os testes usam o `SimpleMeterRegistry`,
  a ponte OTel com um `SpanExporter` em memória e o próprio contexto do Spring.

A alternativa sem dependência seria escrever à mão um exporter OTLP/JSON sobre
`HttpClient` e um endpoint de health, umas 300 linhas reimplementando um
protocolo que o critério pede pelo nome. O peso dos starters é o custo de usar
OpenTelemetry de verdade.

## Alternativas consideradas

- **Observation API para tudo.** Uma observação já gera span e timer, mas o
  handler de métrica do Micrometer acrescenta a tag `error` e transforma toda
  chave de baixa cardinalidade em tag. Com o `Tracer` e o `Timer` separados,
  cada destino recebe exatamente o que foi decidido.
- **Tag `operacao` com os nomes da allowlist.** Daria latência por ferramenta
  direto na métrica, mas sai da regra das duas tags. O detalhe por ferramenta
  fica no trace (decisão 2A da fase).
- **Health também atrás do token.** Probe de orquestrador não envia bearer, e
  a resposta não expõe dado (decisão 3A da fase).
- **Logs ECS como padrão.** O console fica ilegível no uso local e as fumaças
  passam a ler JSON escapado. A linha de auditoria já é JSON.

## Consequências

- Os testes de privacidade sobem o servidor real com valores-sentinela e
  falham se algum aparecer em log, métrica ou span. Uma mutação proposital
  (ID do cliente no log e numa tag de métrica) derrubou dois deles antes do
  commit.
- `CamadasSemObservabilidadeTest` lê o código-fonte de `domain` e
  `application` e falha com um import de `io.micrometer` ou de
  `io.opentelemetry`.
- Os atributos do span carregam o ID do cliente sintético. Em dado real, esse
  ID seria dado pessoal, e o caminho seria um ID opaco ou um hash com sal. Isso
  está registrado no threat model.
- O Grafana da imagem LGTM é de desenvolvimento: sem autenticação forte e
  publicado só em `127.0.0.1`.
