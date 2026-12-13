# Arquitetura

Visão C4 do `mcp-credit-server` nos dois primeiros níveis: contexto e
contêineres. Os diagramas são Mermaid, desenhados pelo próprio GitHub, sem
imagem exportada para envelhecer. As decisões que explicam cada escolha estão
nos ADRs, em [docs/adr/](adr/).

## Nível 1 — Contexto

```mermaid
C4Context
    title Contexto do mcp-credit-server

    Person(pessoa, "Pessoa", "Conversa com um agente de IA sobre crédito fictício")
    System_Ext(agente, "Agente de IA", "Cliente MCP: Claude, IDE ou outro host compatível")
    System(servidor, "mcp-credit-server", "Expõe consulta e simulação de crédito fictício por MCP")
    Person(aprovador, "Aprovador humano", "Decide fora do agente qualquer ação sensível")

    Rel(pessoa, agente, "Pergunta e pede simulações")
    Rel(agente, servidor, "tools, resources e prompts", "MCP: Streamable HTTP ou stdio")
    Rel(agente, aprovador, "Encaminha ação sensível", "fora do servidor")
```

- Não há sistema externo de crédito, banco, bureau ou pagamento: a carteira é
  gerada localmente a partir de uma seed fixa.
- O servidor não executa ação financeira. A aprovação humana fica fora dele,
  e não existe ação sensível para aprovar ([ADR-004](adr/004-aprovacao-humana.md)).

## Nível 2 — Contêineres

```mermaid
C4Container
    title Contêineres do mcp-credit-server

    System_Ext(agente, "Agente de IA", "Cliente MCP")

    System_Boundary(servidor, "mcp-credit-server (um processo JVM)") {
        Container(filtro, "Filtro de segurança", "Servlet filter", "Origin/Host, token bearer, rate limit por cliente, tamanho do corpo")
        Container(borda, "Borda MCP", "Spring AI 2.1 + MCP Java SDK 2.2", "Transporte, allowlist, especificações de tools, resources e prompts, tradução de erros")
        Container(auditoria, "Trilha de auditoria", "Java 25", "Uma linha JSON por chamada, sem valores de argumento nem segredo")
        Container(observabilidade, "Instrumentação", "Micrometer + OpenTelemetry", "Span por chamada, métrica mcp.chamadas só com outcome e reason, health/readiness")
        Container(aplicacao, "Casos de uso", "Java 25", "Consultas, simulações, resumo do cliente e políticas fictícias")
        Container(dominio, "Domínio", "Java 25, sem framework", "Cliente, fatura, limite, simulador; dinheiro em centavos")
        ContainerDb(carteira, "Carteira em memória", "Java 25", "Massa fictícia determinística, somente leitura")
    }

    System_Boundary(local, "Visualização local (opcional)") {
        Container_Ext(lgtm, "grafana/otel-lgtm", "Docker", "Coletor OTLP, Prometheus, Tempo e Grafana com o painel do projeto")
    }

    Rel(agente, filtro, "JSON-RPC + Bearer", "Streamable HTTP em 127.0.0.1:8080/mcp")
    Rel(filtro, borda, "Requisição autenticada")
    Rel(agente, borda, "JSON-RPC", "stdio, sem token")
    Rel(borda, observabilidade, "Cada chamada")
    Rel(filtro, observabilidade, "Recusas")
    Rel(observabilidade, auditoria, "Linha com traceId")
    Rel(observabilidade, lgtm, "OTLP", "perfil otel, 127.0.0.1:4318")
    Rel(borda, aplicacao, "Chama")
    Rel(aplicacao, dominio, "Usa")
    Rel(aplicacao, carteira, "Lê pela porta CarteiraConsulta")
```

| Contêiner | Pacote | Responsabilidade |
| --- | --- | --- |
| Filtro de segurança | `infrastructure.http` | recusa antes do SDK quem não tem token, origem válida, ficha ou tamanho aceitável ([ADR-003](adr/003-autenticacao-limites-auditoria.md)) |
| Borda MCP | `infrastructure.mcp` | traduz MCP para casos de uso e devolve erros sem vazamento ([ADR-001](adr/001-borda-mcp-e-erros.md), [ADR-002](adr/002-resources-e-prompts.md)) |
| Trilha de auditoria | `application` (porta), `infrastructure.auditoria` | registra quem, o quê, quando e resultado ([ADR-003](adr/003-autenticacao-limites-auditoria.md)) |
| Instrumentação | `infrastructure.observabilidade` | span, métrica e auditoria de cada chamada, sem dado sensível ([ADR-005](adr/005-observabilidade-sem-vazamento.md)) |
| Casos de uso | `application` | orquestra consultas e simulações; define a porta `CarteiraConsulta` |
| Domínio | `domain` | regras puras, sem I/O nem anotação |
| Carteira em memória | `infrastructure.carteira` | adapter da porta, gerado pela seed configurada |

A porta `CarteiraConsulta` só tem métodos de leitura, e um teste falha se
alguém acrescentar uma operação de escrita. Os contêineres são camadas de um
mesmo processo (monólito modular), não serviços separados.

## Catálogo MCP

O catálogo de tools, resources e prompts está no [README](../README.md#catálogo-mcp),
com chamadas e respostas reais em [exemplos-de-uso.md](exemplos-de-uso.md).
