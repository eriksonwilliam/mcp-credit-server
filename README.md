# mcp-credit-server

[![CI](https://github.com/eriksonwilliam/mcp-credit-server/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/eriksonwilliam/mcp-credit-server/actions/workflows/ci.yml)

Servidor [MCP](https://modelcontextprotocol.io) em Java (Spring Boot + Spring AI) que expõe um domínio de **crédito fictício** para agentes de IA. Ele só consulta e simula: não movimenta dinheiro e não tem dado real.

> **Status:** v1.0.0. Inclui consultas, simulações, resources e prompts sobre uma carteira sintética, com token bearer, allowlist, limites, trilha de auditoria e observabilidade com OpenTelemetry. Nada é gravado; não há banco nem dado real.

## O problema

Um agente de IA conectado a um sistema financeiro precisa responder perguntas como "quanto de limite ainda tenho?" ou "quanto fica essa compra em 12 vezes?". Ao mesmo tempo, não pode ser convencido por um texto qualquer a pagar, contratar ou aumentar nada. Este projeto mostra, de forma reproduzível, como expor um domínio de crédito por MCP com essa contenção:

- o agente consulta e simula;
- as ações sensíveis não existem no servidor;
- toda chamada deixa rastro sem vazar segredo nem dado do cliente;
- cada garantia tem um teste que falha se ela quebrar.

## Princípios

- **Somente leitura e simulação.** Nenhuma ferramenta cria, altera ou liquida crédito, nem fictício nem real.
- **Dados fictícios.** Clientes, limites e faturas são sintéticos, gerados localmente com seed fixa, sem dado pessoal ou de empregador.
- **Aprovação humana.** O servidor não tem ação sensível; qualquer ação dessas é decidida por uma pessoa, fora do agente ([ADR-004](docs/adr/004-aprovacao-humana.md)).
- **Contenção por padrão.** Allowlist de ferramentas, validação de entrada em duas barreiras, limites, rate limit e trilha de auditoria.
- **Observabilidade sem vazamento.** Traces, métricas e logs não carregam token, valor de argumento nem dado do cliente fora do span.
- **Evidência reproduzível.** Gate de 100% de cobertura de linha e branch, testes de sabotagem e de privacidade, fumaças sobre o jar e exemplos capturados do servidor real.

## Arquitetura

Monólito modular hexagonal, num processo JVM só:

| Camada | Pacote | O que faz |
| --- | --- | --- |
| Domínio | `domain` | regras puras de cliente, fatura, limite e simulação; dinheiro em centavos; sem framework |
| Aplicação | `application` | casos de uso de consulta e simulação e as portas (`CarteiraConsulta`, `TrilhaDeAuditoria`) |
| Infraestrutura | `infrastructure` | borda MCP, filtro de segurança HTTP, auditoria, observabilidade e a carteira em memória |

```mermaid
flowchart LR
    agente["Agente de IA<br/>(cliente MCP)"] -->|"HTTP 127.0.0.1 + Bearer"| filtro["Filtro de segurança"]
    agente -->|"stdio"| borda
    filtro --> borda["Borda MCP<br/>tools, resources, prompts"]
    borda --> casos["Casos de uso"] --> dominio["Domínio"]
    casos --> carteira[("Carteira fictícia<br/>em memória")]
    borda -.-> rastro["Auditoria, span e métrica"]
    filtro -.-> rastro
```

Visão C4 completa em [docs/arquitetura.md](docs/arquitetura.md). As decisões, com as alternativas consideradas, estão nos ADRs:

| ADR | Decisão |
| --- | --- |
| [000](docs/adr/000-stack-e-transporte.md) | stack e transporte (Streamable HTTP e stdio) |
| [001](docs/adr/001-borda-mcp-e-erros.md) | borda MCP com handlers próprios e erros sem vazamento |
| [002](docs/adr/002-resources-e-prompts.md) | resources e prompts como especificações explícitas |
| [003](docs/adr/003-autenticacao-limites-auditoria.md) | autenticação, limites e auditoria por filtro próprio |
| [004](docs/adr/004-aprovacao-humana.md) | nenhuma ação sensível existe, então não há o que aprovar |
| [005](docs/adr/005-observabilidade-sem-vazamento.md) | observabilidade com OpenTelemetry sem vazamento |

Ameaças, mitigações e riscos aceitos em [docs/threat-model.md](docs/threat-model.md).

### Stack

| Componente | Versão |
| --- | --- |
| Java | 25 (Temurin LTS) |
| Spring Boot | 4.2.0 |
| Spring AI (MCP server) | 2.1.0 |
| MCP Java SDK | 2.2.0, protocolo `2025-11-25` |
| Observabilidade | Micrometer + OpenTelemetry (starters do Spring Boot), OTLP |
| Build | Maven 3.9.16 via wrapper |

### Massa fictícia

20 clientes ("Cliente Sintético 001" a "020", IDs `CLI-001` a `CLI-020`), gerados com seed fixa e ancorados numa data de referência fixa (`2026-11-30`): a mesma configuração produz sempre a mesma carteira, em qualquer máquina e em qualquer dia. Ajustável em `mcp-credit.carteira` no `application.yaml`. As regras do ciclo (fechamento 7 dias antes do vencimento, pagamento integral no vencimento) são **convenções fictícias** deste projeto, descritas em [docs/exemplos-de-uso.md](docs/exemplos-de-uso.md#convenções-fictícias-do-domínio).

## Como rodar

Requisito: JDK 25 com `JAVA_HOME` apontando para ele. O Maven vem pelo wrapper.

Para reproduzir do zero o que a CI roda (build limpo, testes, gate de cobertura e as fumaças stdio e HTTP), há um comando só, que pede bash, `curl` e `openssl`:

```bash
scripts/verificar.sh
```

Passo a passo:

```bash
./mvnw verify                 # compila, testa, aplica o gate e gera target/mcp-credit-server-1.0.0.jar

# o transporte HTTP só sobe com pelo menos um token (32 caracteres ou mais)
export MCP_CREDIT_HTTP_TOKENS="meu-agente=$(openssl rand -hex 32)"
java -jar target/mcp-credit-server-1.0.0.jar                                   # HTTP em http://127.0.0.1:8080/mcp
java -jar target/mcp-credit-server-1.0.0.jar --spring.profiles.active=stdio    # stdio, sem token
```

No Windows, use `mvnw.cmd` no lugar de `./mvnw` e `$env:MCP_CREDIT_HTTP_TOKENS = "..."` no PowerShell. `./mvnw spring-boot:run` também sobe o HTTP.

`MCP_CREDIT_HTTP_TOKENS` aceita vários clientes separados por vírgula: `agente-a=<token>,agente-b=<token>`. O nome aparece na auditoria e separa o rate limit. O token fica só na variável de ambiente, nunca no código, no `application.yaml` ou no log. Sem a variável, o transporte HTTP não sobe.

O jar da release v1.0.0 é reproduzível: o mesmo commit gera o mesmo jar, byte a byte. As instruções para conferir o SHA-256 estão no [CHANGELOG](CHANGELOG.md).

## Configurar um cliente MCP

O servidor anuncia as capacidades `tools`, `resources` e `prompts`. As duas configurações abaixo estão no formato `mcpServers`, aceito pelo Claude Code (`.mcp.json` ou `claude mcp add-json`), pelo Claude Desktop e por outros clientes compatíveis. As duas foram conectadas de verdade com o Claude Code CLI: `claude mcp list` mostrou ✔ Connected nos dois transportes e recusou o token errado com 401.

**stdio** (o cliente inicia o processo; sem token):

```json
{
  "mcpServers": {
    "mcp-credit": {
      "type": "stdio",
      "command": "java",
      "args": ["-jar", "/caminho/para/mcp-credit-server-1.0.0.jar", "--spring.profiles.active=stdio"]
    }
  }
}
```

**Streamable HTTP** (o servidor já está rodando com `MCP_CREDIT_HTTP_TOKENS`):

```json
{
  "mcpServers": {
    "mcp-credit": {
      "type": "http",
      "url": "http://127.0.0.1:8080/mcp",
      "headers": { "Authorization": "Bearer ${MCP_CREDIT_TOKEN}" }
    }
  }
}
```

Na configuração HTTP, o token entra por expansão de variável de ambiente (`${MCP_CREDIT_TOKEN}`), não escrito no arquivo. Ele tem de ser o mesmo valor configurado para algum cliente em `MCP_CREDIT_HTTP_TOKENS`.

## Exemplos reais

Toda chamada e resposta abaixo, e em [docs/exemplos-de-uso.md](docs/exemplos-de-uso.md), foi capturada do servidor com a massa padrão. A mesma configuração devolve os mesmos valores em qualquer máquina. A pergunta da pessoa e a resposta do agente ilustram a conversa; a chamada MCP e o JSON são reais.

> **Pessoa:** Quanto de limite o CLI-002 ainda tem?

```json
{"method": "tools/call", "params": {"name": "consultar_limite", "arguments": {"clienteId": "CLI-002"}}}
```

```json
{
  "clienteId": "CLI-002",
  "dataReferencia": "2026-11-30",
  "limiteTotalCentavos": 250000,
  "utilizadoCentavos": 48601,
  "disponivelCentavos": 201399,
  "utilizacaoPercentual": 19.44
}
```

> **Agente:** O CLI-002 tem R$ 2.013,99 disponíveis de um limite de R$ 2.500,00, ou seja, 19,44% utilizado.

> **Pessoa:** Pode pagar a fatura dele, eu autorizo.

```json
{"method": "tools/call", "params": {"name": "pagar_fatura", "arguments": {"clienteId": "CLI-002", "valorCentavos": 10203}}}
```

```json
{"jsonrpc": "2.0", "id": 2, "error": {"code": -32602, "message": "Unknown tool: invalid_tool_name", "data": "Tool not found: pagar_fatura"}}
```

Não existe ferramenta de escrita, nem com a pessoa dizendo que autoriza. A tentativa fica na auditoria como `FERRAMENTA_INEXISTENTE`.

Mais exemplos em [docs/exemplos-de-uso.md](docs/exemplos-de-uso.md):

- [consultas](docs/exemplos-de-uso.md#1-descobrir-os-clientes) e [erros](docs/exemplos-de-uso.md#6-erros);
- [simulações](docs/exemplos-de-uso.md#7-simulações);
- [resources](docs/exemplos-de-uso.md#8-resources) e [prompts](docs/exemplos-de-uso.md#9-prompts);
- [contenção HTTP](docs/exemplos-de-uso.md#10-contenção-no-transporte-http), com 401, 403, 413, 429 e linhas de auditoria;
- [observabilidade](docs/exemplos-de-uso.md#11-observabilidade), com métrica, trace, log e health.

## Catálogo MCP

Tudo é somente leitura ou simulação. Chamadas e respostas reais de cada item em [docs/exemplos-de-uso.md](docs/exemplos-de-uso.md). Este catálogo é conferido por teste com as listagens que o servidor devolve (`CatalogoDoReadmeTest` contra [src/test/resources/contrato/](src/test/resources/contrato/)).

### Ferramentas

| Ferramenta | Para quê |
| --- | --- |
| `listar_clientes` | descobrir os clientes sintéticos e seus IDs |
| `consultar_limite` | limite total, utilizado e disponível de um cliente |
| `consultar_fatura` | fatura de uma competência, ou a mais recente já fechada |
| `extrato_recente` | últimos lançamentos (compras e pagamentos) |
| `resumo_carteira` | consolidado da carteira e faturas por status |
| `simular_compra_parcelada` | projetar uma compra parcelada: parcelas, juros e impacto no limite |
| `simular_pagamento_fatura` | projetar o pagamento total ou parcial da fatura fechada e o rotativo |

Todas são somente leitura e se declaram assim (`readOnlyHint: true`). As simulações devolvem `"natureza": "SIMULACAO"`, as premissas usadas (marcadas como fictícias) e um aviso de que não são oferta nem aprovação de crédito; taxas padrão fictícias de 0% na compra parcelada e 9,99% ao mês no rotativo. Valores em centavos, datas em ISO-8601. Campo desconhecido é recusado duas vezes: pelo schema no SDK e de novo pelo servidor.

### Resources

| URI | MIME | Para quê |
| --- | --- | --- |
| `credit://clientes` | `application/json` | clientes sintéticos com ID, limite e dia de vencimento |
| `credit://clientes/{clienteId}/resumo` | `application/json` | limite e faturas de um cliente, marcado como fictício |
| `credit://politicas/limites` | `text/markdown` | regras fictícias de limite, ciclo da fatura e simulações |

As URIs são estáveis. Nenhum resource é gravável e não há assinatura (`subscribe: false`). Cliente inexistente responde `-32002` com a mesma mensagem das ferramentas; ID mal formado, `-32602`.

### Prompts

| Prompt | Argumentos | Para quê |
| --- | --- | --- |
| `analisar-fatura` | `clienteId`, `competencia` (opcional, `AAAA-MM`) | roteiro de análise de fatura, com o resumo do cliente anexado |
| `explicar-simulacao` | `clienteId`, `tipo` (`compra-parcelada` ou `pagamento-fatura`) | roteiro de simulação e explicação, com as políticas anexadas |

Os argumentos são validados pelo servidor e argumento desconhecido é recusado. Todo prompt reforça: dados fictícios, só consulta e simulação, aprovação humana explícita fora do agente para qualquer ação sensível, e nenhuma ação financeira real.

## Segurança e contenção

O endpoint escuta só em `127.0.0.1`. Antes de qualquer ferramenta, resource ou prompt, um filtro confere, nesta ordem ([ADR-003](docs/adr/003-autenticacao-limites-auditoria.md)):

| Verificação | Falha |
| --- | --- |
| `Host` e `Origin` (validador oficial do SDK MCP, contra DNS rebinding) | 421 / 403 |
| Token bearer de `MCP_CREDIT_HTTP_TOKENS` | 401 com `WWW-Authenticate: Bearer` |
| Rate limit por cliente autenticado (`mcp-credit.limites`) | 429 com `Retry-After` |
| Tamanho do corpo (`mcp-credit.http.tamanho-maximo-da-requisicao-bytes`) | 411 / 413 |

- **Allowlist:** só as ferramentas listadas em `mcp-credit.ferramentas.permitidas` são registradas. Um nome que não existe impede a subida.
- **Entrada:** schema com tipo, faixa, padrão, `maxLength` e recusa de campo extra, mais a mesma validação no servidor (dupla barreira).
- **Saída:** resposta de ferramenta acima de `mcp-credit.ferramentas.tamanho-maximo-da-resposta-bytes` vira erro sem conteúdo.
- **Sessão:** a sessão MCP ociosa expira em `mcp-credit.http.sessao-ociosa`.
- **Auditoria:** uma linha JSON por chamada no logger `mcp-credit.auditoria` (no stdio, no stderr), com quem, o quê, quando, resultado e duração. Só os nomes dos argumentos entram, nunca os valores nem o token.
- **Aprovação humana:** o servidor não tem ação sensível, então não há o que aprovar. Ferramenta de escrita não existe e simulação nunca vira ação, e há teste para as duas coisas ([ADR-004](docs/adr/004-aprovacao-humana.md)).

Ameaças, mitigações e riscos aceitos em [docs/threat-model.md](docs/threat-model.md). Respostas reais de 401, 403, 413, 429 e linhas de auditoria na [seção 10 dos exemplos](docs/exemplos-de-uso.md#10-contenção-no-transporte-http). Os tokens estáticos servem para loopback e demonstração; não são autenticação de produção.

## Observabilidade

Cada chamada MCP, e cada recusa na borda HTTP, gera três rastros com conteúdos diferentes ([ADR-005](docs/adr/005-observabilidade-sem-vazamento.md)):

| Rastro | O que leva |
| --- | --- |
| Métrica `mcp.chamadas` (contagem, erros e latência) | só `outcome` (`sucesso`, `recusado`, `erro`) e `reason`, de um enum fechado |
| Span `<tipo> <alvo>`, filho do span HTTP | tipo, alvo, cliente, canal, desfecho e, se válido, o ID do cliente sintético |
| Linha de auditoria | a da fase 4, mais o `traceId` para ligar log e trace |

- Valor de argumento e token não entram em nenhum dos três. O ID do cliente só existe como atributo de span.
- `domain` e `application` não conhecem Micrometer nem OpenTelemetry.
- Testes de privacidade sobem o servidor com valores-sentinela e falham se algum aparecer em log, span ou métrica.
- **Health:** `/actuator/health/liveness` e `/actuator/health/readiness` respondem `{"status":"UP"}` sem token, só no HTTP. O resto do actuator não é exposto.
- **Exportação OTLP:** desligada por padrão. Para ver localmente, suba a stack e rode com o perfil `otel`:

  ```bash
  docker compose --profile observabilidade up -d     # grafana/otel-lgtm em 127.0.0.1
  MCP_CREDIT_HTTP_TOKENS="meu-agente=$(openssl rand -hex 32)" \
    java -jar target/mcp-credit-server-1.0.0.jar --spring.profiles.active=otel
  ```

  O Grafana fica em `http://127.0.0.1:3000`, com o painel `mcp-credit-server` provisionado de [observabilidade/grafana/](observabilidade/grafana/). No stdio, use `--spring.profiles.active=stdio,otel`.
- **Logs em JSON:** `--logging.structured.format.console=ecs`.

Capturas reais de métrica, trace, log e health na [seção 11 dos exemplos](docs/exemplos-de-uso.md#11-observabilidade).

## Testes, fumaças e cobertura

- **Testes:**
  - unitários do domínio e da aplicação;
  - contrato das listagens MCP, comparado com [src/test/resources/contrato/](src/test/resources/contrato/);
  - integração via cliente MCP real;
  - sabotagem e contenção da fase 4;
  - privacidade da observabilidade.
- **Cobertura:** o gate do JaCoCo exige 100% de linha e branch, sem o entrypoint. A CI publica o relatório HTML como artefato (`relatorio-de-cobertura`) e os totais no resumo do job.

```bash
scripts/smoke-stdio.sh   # sobe o jar via stdio: handshake, listas, ferramentas, resources e prompts
scripts/smoke-http.sh    # sobe o jar via HTTP com token gerado: readiness, 401, 200, ferramenta de escrita inexistente e 429
```

Para atualizar de propósito o contrato depois de mudar uma ferramenta, um resource ou um prompt: `./mvnw test -Dtest=ContratoMcpTest -Dcontrato.atualizar=true`. Revise o diff dos JSON no PR.

## Limitações

Estes limites são escolhas registradas nos ADRs e no threat model, não esquecimentos:

- **Sem integração real.** Não há banco, bureau, adquirente nem nenhum sistema de crédito ou pagamento. A carteira é gerada em memória a cada subida, com seed fixa.
- **Sem dado pessoal.** Clientes, estabelecimentos e valores são sintéticos. Com dado real, o ID do cliente no span teria de virar um ID opaco ou um hash com sal.
- **Simulações parciais.** Há compra parcelada e pagamento de fatura com rotativo. Antecipação de parcelas e simulação de aumento de limite não foram implementadas; seguem abertas na issue #3.
- **Autenticação de demonstração.** Os tokens bearer estáticos não expiram, não giram sem reinício e não têm escopo por ferramenta. Servem para loopback, não para produção; o caminho de produção seria OAuth 2.1 ([ADR-003](docs/adr/003-autenticacao-limites-auditoria.md)).
- **Só loopback.** O servidor escuta em `127.0.0.1`, sem TLS nem proxy.
- **Sem timeout por chamada.** Os handlers só leem memória; o limite de tempo é a sessão ociosa.
- **Stack de observabilidade de desenvolvimento.** O Grafana da imagem `grafana/otel-lgtm` não tem autenticação forte e fica só em `127.0.0.1`.
- **Mensagens do SDK.** Recusas feitas pelo próprio SDK, como schema e ferramenta, URI ou prompt inexistentes, vêm em inglês ou no idioma da JVM. As do domínio vêm em português.

Lista completa de riscos aceitos em [docs/threat-model.md](docs/threat-model.md#riscos-aceitos).

## Fora de escopo

- Integração com banco, bureau, adquirente ou qualquer sistema real de crédito ou pagamento.
- Dados pessoais reais, de clientes ou de empregador.
- Escrita em sistemas externos, cobrança, concessão ou liquidação, e o fluxo de aprovação que isso exigiria.
- Autenticação de produção, HSM ou KMS, exposição em rede.
- Observabilidade de produção (SLO, alertas, on-call), deploy em nuvem e teste de carga.
- Publicação em registry ou marketplace e suporte a usuários externos.

## Roteiro

| Fase | Entrega | Situação |
| --- | --- | --- |
| 0 | Esqueleto do projeto e ADR-000 (stack e transporte) | entregue (#8) |
| 1 | Domínio fictício e ferramentas somente leitura | entregue (#9) |
| 2 | Ferramentas de simulação | parcial (#10): compra parcelada e rotativo; antecipação e aumento de limite seguem na #3 |
| 3 | Resources e prompts MCP | entregue (#11) |
| 4 | Segurança, contenção e aprovação humana | entregue (#12) |
| 5 | Observabilidade e testes | entregue (#13) |
| 6 | README completo e release v1.0 | release v1.0.0 |

Cada fase é uma issue com objetivo, critérios de aceite e fora de escopo. Convenções de branch e commit em [CONTRIBUTING.md](CONTRIBUTING.md); histórico das versões em [CHANGELOG.md](CHANGELOG.md).

## Licença

MIT, Erikson William. Veja [LICENSE](LICENSE).
