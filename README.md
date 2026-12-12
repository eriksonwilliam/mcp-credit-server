# mcp-credit-server

Servidor [MCP](https://modelcontextprotocol.io) em Java (Spring Boot + Spring AI) que expõe um domínio de **crédito fictício** para agentes de IA — somente leitura e simulação, sem nenhuma movimentação real.

> **Status:** em construção. Este repositório começa pelo roteiro (issues das fases 0–6); o código entra fase a fase.

## Por que existe

Demonstrar, de forma reproduzível, como expor capacidades de um domínio financeiro a agentes de IA com contenção: o agente consulta e simula; qualquer ação sensível exige aprovação humana explícita e, mesmo aprovada, nunca movimenta dinheiro de verdade — todos os dados são fictícios e gerados localmente.

## Princípios

- **Somente leitura e simulação.** Nenhuma ferramenta cria, altera ou liquida crédito real.
- **Dados fictícios.** Clientes, limites e faturas são sintéticos, sem dado pessoal ou de empregador.
- **Aprovação humana.** Ações sensíveis param e pedem confirmação fora do agente.
- **Contenção por padrão.** Allowlist de ferramentas, validação de entrada, limites e trilha de auditoria.
- **Evidência reproduzível.** Testes e observabilidade desde o início, não como enfeite final.

## Stack planejada

- Java 21, Spring Boot, Spring AI (MCP server)
- Transporte MCP stdio (e HTTP/SSE avaliado na fase 0)
- Testes com JUnit e Testcontainers onde fizer sentido
- Observabilidade com OpenTelemetry

A decisão final de stack e transporte fica registrada no ADR-000 (fase 0).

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

Cada fase é uma issue com objetivo, critérios de aceite e fora de escopo.

## Fora de escopo

- Integração com banco, bureau, adquirente ou qualquer sistema real de crédito/pagamentos.
- Dados pessoais reais, de clientes ou de empregador.
- Escrita em sistemas externos, cobrança, concessão ou liquidação.

## Licença

MIT — veja [LICENSE](LICENSE).
