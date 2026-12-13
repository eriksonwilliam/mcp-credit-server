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
- O servidor não executa ação financeira. A aprovação humana fica fora dele e
  ganha controle próprio na fase 4.

## Nível 2 — Contêineres

```mermaid
C4Container
    title Contêineres do mcp-credit-server

    System_Ext(agente, "Agente de IA", "Cliente MCP")

    System_Boundary(servidor, "mcp-credit-server (um processo JVM)") {
        Container(borda, "Borda MCP", "Spring AI 2.1 + MCP Java SDK 2.2", "Transporte, validação de Origin/Host, especificações de tools, resources e prompts, tradução de erros")
        Container(aplicacao, "Casos de uso", "Java 25", "Consultas, simulações, resumo do cliente e políticas fictícias")
        Container(dominio, "Domínio", "Java 25, sem framework", "Cliente, fatura, limite, simulador; dinheiro em centavos")
        ContainerDb(carteira, "Carteira em memória", "Java 25", "Massa fictícia determinística, somente leitura")
    }

    Rel(agente, borda, "JSON-RPC", "Streamable HTTP em 127.0.0.1:8080/mcp ou stdio")
    Rel(borda, aplicacao, "Chama")
    Rel(aplicacao, dominio, "Usa")
    Rel(aplicacao, carteira, "Lê pela porta CarteiraConsulta")
```

| Contêiner | Pacote | Responsabilidade |
| --- | --- | --- |
| Borda MCP | `infrastructure.mcp`, `infrastructure.http` | traduz MCP para casos de uso e devolve erros sem vazamento ([ADR-001](adr/001-borda-mcp-e-erros.md), [ADR-002](adr/002-resources-e-prompts.md)) |
| Casos de uso | `application` | orquestra consultas e simulações; define a porta `CarteiraConsulta` |
| Domínio | `domain` | regras puras, sem I/O nem anotação |
| Carteira em memória | `infrastructure.carteira` | adapter da porta, gerado pela seed configurada |

A porta `CarteiraConsulta` só tem métodos de leitura, e um teste falha se
alguém acrescentar uma operação de escrita. Os contêineres são camadas de um
mesmo processo (monólito modular), não serviços separados.

## Catálogo MCP

O catálogo de tools, resources e prompts está no [README](../README.md#catálogo-mcp),
com chamadas e respostas reais em [exemplos-de-uso.md](exemplos-de-uso.md).
