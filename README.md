# mcp-credit-server

Servidor [MCP](https://modelcontextprotocol.io) em Java (Spring Boot + Spring AI) que expõe um domínio de **crédito fictício** para agentes de IA — somente leitura e simulação, sem nenhuma movimentação real.

> **Status:** fase 0 — esqueleto executável, handshake MCP testado e ADR-000. Ainda não há ferramentas de negócio, banco nem dados; elas entram a partir da fase 1.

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

Transporte principal **Streamable HTTP** em `http://127.0.0.1:8080/mcp`; **stdio** como perfil alternativo. Testes com JUnit e gate de cobertura de 100% (linha e branch) via JaCoCo. Decisões, alternativas e fontes no [ADR-000](docs/adr/000-stack-e-transporte.md).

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

Nesta fase o servidor responde ao `initialize` e anuncia as capacidades `tools`, `resources` e `prompts`, com as três listas vazias. O endpoint HTTP não tem autenticação e escuta só em `127.0.0.1`; não exponha em rede.

### Fumaça do stdio

```bash
scripts/smoke-stdio.sh   # sobe o jar via stdio e confere handshake e listas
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
