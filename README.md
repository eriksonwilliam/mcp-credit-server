# mcp-credit-server

Servidor [MCP](https://modelcontextprotocol.io) em Java (Spring Boot + Spring AI) que expõe um domínio de **crédito fictício** para agentes de IA — somente leitura e simulação, sem nenhuma movimentação real.

> **Status:** fase 3 — consultas, simulações (compra parcelada e pagamento com rotativo), resources e prompts sobre o domínio fictício, sem gravar nada. Sem banco e sem dado real.

## Por que existe

Demonstrar, de forma reproduzível, como expor capacidades de um domínio financeiro a agentes de IA com contenção: o agente consulta e simula; qualquer ação sensível exige aprovação humana explícita e, mesmo aprovada, nunca movimenta dinheiro de verdade — todos os dados são fictícios e gerados localmente.

## Princípios

- **Somente leitura e simulação.** Nenhuma ferramenta cria, altera ou liquida crédito real.
- **Dados fictícios.** Clientes, limites e faturas são sintéticos, sem dado pessoal ou de empregador.
- **Aprovação humana.** Ações sensíveis param e pedem confirmação fora do agente.
- **Contenção por padrão.** Allowlist de ferramentas, validação de entrada, limites e trilha de auditoria.
- **Evidência reproduzível.** Testes e observabilidade desde o início, não como enfeite final.

## Stack

| Componente | Versão |
| --- | --- |
| Java | 25 (Temurin LTS) |
| Spring Boot | 4.2.0 |
| Spring AI (MCP server) | 2.1.0 |
| MCP Java SDK | 2.2.0 |
| Build | Maven 3.9.16 via wrapper |

Transporte principal **Streamable HTTP** em `http://127.0.0.1:8080/mcp`; **stdio** como perfil alternativo. Testes com JUnit e gate de cobertura de 100% (linha e branch) via JaCoCo. Decisões, alternativas e fontes no [ADR-000](docs/adr/000-stack-e-transporte.md), no [ADR-001](docs/adr/001-borda-mcp-e-erros.md) e no [ADR-002](docs/adr/002-resources-e-prompts.md); visão C4 em [docs/arquitetura.md](docs/arquitetura.md).

## Como rodar

Requisito: JDK 25 com `JAVA_HOME` apontando para ele. O Maven vem pelo wrapper.

```bash
./mvnw verify            # compila, roda os testes e aplica o gate de cobertura
./mvnw spring-boot:run   # sobe o servidor MCP em http://127.0.0.1:8080/mcp
```

No Windows, use `mvnw.cmd` no lugar de `./mvnw`.

### Conectar um cliente MCP

- **HTTP (Streamable):** aponte o cliente para `http://127.0.0.1:8080/mcp`.
- **stdio:** depois de `./mvnw package`, configure o cliente para iniciar o processo:

  ```bash
  java -jar target/mcp-credit-server-0.1.0-SNAPSHOT.jar --spring.profiles.active=stdio
  ```

O servidor anuncia as capacidades `tools`, `resources` e `prompts`; o catálogo completo está logo abaixo.

## Catálogo MCP

Tudo é somente leitura ou simulação. Chamadas e respostas reais de cada item em [docs/exemplos-de-uso.md](docs/exemplos-de-uso.md).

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

### Massa fictícia

20 clientes ("Cliente Sintético 001" a "020", IDs `CLI-001` a `CLI-020`), gerados com seed fixa e ancorados numa data de referência fixa (`2026-11-30`): a mesma configuração produz sempre a mesma carteira, em qualquer máquina e em qualquer dia. Ajustável em `mcp-credit.carteira` no `application.yaml`. As regras do ciclo (fechamento 7 dias antes do vencimento, pagamento integral no vencimento) são **convenções fictícias** deste projeto, descritas em [docs/exemplos-de-uso.md](docs/exemplos-de-uso.md#convenções-fictícias-do-domínio).

### Segurança do endpoint HTTP

O endpoint escuta só em `127.0.0.1` e valida os cabeçalhos com o validador oficial do SDK MCP: `Host` fora de `mcp-credit.http.hosts-permitidos` recebe 421 (proteção contra DNS rebinding) e `Origin` presente e fora de `mcp-credit.http.origens-permitidas` recebe 403. Não há autenticação até a fase 4; não exponha em rede.

### Fumaça do stdio

```bash
scripts/smoke-stdio.sh   # sobe o jar via stdio: handshake, listas, ferramentas, resources e prompts
```

## Roteiro

| Fase | Entrega | Milestone |
| --- | --- | --- |
| 0 | Esqueleto do projeto e ADR-000 (stack e transporte) | v0.1 |
| 1 | Domínio fictício e ferramentas somente leitura | v0.1 |
| 2 | Ferramentas de simulação | v0.5 |
| 3 | Recursos (resources) e prompts MCP | v0.5 |
| 4 | Segurança, contenção e aprovação humana | v0.5 |
| 5 | Observabilidade e testes | v1.0 |
| 6 | README completo e release | v1.0 |

Cada fase é uma issue com objetivo, critérios de aceite e fora de escopo. Convenções de branch e commit em [CONTRIBUTING.md](CONTRIBUTING.md).

## Fora de escopo

- Integração com banco, bureau, adquirente ou qualquer sistema real de crédito/pagamentos.
- Dados pessoais reais, de clientes ou de empregador.
- Escrita em sistemas externos, cobrança, concessão ou liquidação.

## Licença

MIT — veja [LICENSE](LICENSE).
