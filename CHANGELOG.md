# Changelog

Versões do `mcp-credit-server`. O formato segue [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/) e a numeração, [SemVer](https://semver.org/lang/pt-BR/).

## [1.0.0] - 2026-12-13

Primeira versão estável: um servidor MCP sobre crédito fictício que só consulta e simula, com contenção, auditoria e observabilidade testadas.

### Adicionado

- **Fase 0** (#8): esqueleto em Java 25, Spring Boot 4.2 e Spring AI 2.1, transportes Streamable HTTP e stdio, CI com gate de cobertura e [ADR-000](docs/adr/000-stack-e-transporte.md).
- **Fase 1** (#9):
  - carteira fictícia determinística (seed fixa, 20 clientes) e dinheiro em centavos;
  - ferramentas somente leitura `listar_clientes`, `consultar_limite`, `consultar_fatura`, `extrato_recente` e `resumo_carteira`;
  - erros sem vazamento ([ADR-001](docs/adr/001-borda-mcp-e-erros.md)).
- **Fase 2** (#10): `simular_compra_parcelada` (Price, com piso de 1 centavo) e `simular_pagamento_fatura` (rotativo). As duas devolvem `natureza: SIMULACAO`, premissas fictícias e aviso.
- **Fase 3** (#11): resources `credit://clientes`, `credit://clientes/{clienteId}/resumo` e `credit://politicas/limites`, e prompts `analisar-fatura` e `explicar-simulacao` ([ADR-002](docs/adr/002-resources-e-prompts.md)).
- **Fase 4** (#12):
  - token bearer no HTTP, só por variável de ambiente;
  - rate limit por cliente, allowlist e limites de tamanho;
  - trilha de auditoria sem valores;
  - testes de sabotagem;
  - [ADR-003](docs/adr/003-autenticacao-limites-auditoria.md), [ADR-004](docs/adr/004-aprovacao-humana.md) e [threat model](docs/threat-model.md).
- **Fase 5** (#13):
  - traces e métricas com OpenTelemetry sem vazar dado;
  - health e readiness;
  - stack local com Grafana;
  - testes de privacidade e de contrato;
  - relatório de cobertura na CI;
  - comando único `scripts/verificar.sh` ([ADR-005](docs/adr/005-observabilidade-sem-vazamento.md)).
- **Fase 6** (#7):
  - README final;
  - catálogo do README conferido por teste;
  - verificação de links internos na CI;
  - build reproduzível;
  - release publicada pela CI a partir da tag.

### Limitações conhecidas

- Antecipação de parcelas e simulação de aumento de limite não foram implementadas e seguem na issue #3.
- Os tokens estáticos servem para loopback e demonstração, não para produção.
- O servidor não tem integração real nem dado pessoal, por definição. Lista completa no [threat model](docs/threat-model.md#riscos-aceitos).

### Como reproduzir

A release traz o jar e o `SHA256SUMS`, gerados pela CI a partir da tag com o gate aplicado. O build é reproduzível: as entradas do jar usam a data fixa de `project.build.outputTimestamp`, e o Maven roda em UTC (`.mvn/jvm.config`). Sem isso, o Windows gravava a data com o fuso local. O mesmo commit gerou o mesmo SHA-256 no Windows, em contêineres Linux com Temurin 25.0.5 e 25.0.5.1 e na CI.

```bash
git clone https://github.com/eriksonwilliam/mcp-credit-server.git
cd mcp-credit-server
git checkout v1.0.0
scripts/verificar.sh                      # build limpo, testes, gate e fumaças
gh release download v1.0.0 -p SHA256SUMS -D target   # ou baixe pela página da release
(cd target && sha256sum -c SHA256SUMS)                # o jar local tem de bater com o da release
```

Requisitos: JDK 25 (Temurin), bash, `curl` e `openssl`. O mesmo `sha256sum -c` confere um jar baixado da release antes de rodar.

[1.0.0]: https://github.com/eriksonwilliam/mcp-credit-server/releases/tag/v1.0.0
