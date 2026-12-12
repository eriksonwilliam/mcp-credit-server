# Como contribuir

## Fluxo

- Uma issue por vez. Cada fase do roteiro é uma issue com critérios de aceite.
- Branch a partir da `main` atualizada, no formato `issue-<número>-<resumo>`.
- PR referenciando a issue (`Refs #<número>`). O merge é feito após revisão.

## Commits

Seguimos [Conventional Commits](https://www.conventionalcommits.org/pt-br/v1.0.0/):

```
<tipo>(<escopo opcional>): <descrição no imperativo>
```

Tipos usados: `feat`, `fix`, `docs`, `test`, `build`, `ci`, `refactor`, `chore`.

Exemplos:

```
build: esqueleto Maven com Spring Boot 4.2 e Spring AI 2.1
ci: workflow de build, testes e fumaça stdio
docs(adr): ADR-000 com stack e transporte MCP
```

## Antes de abrir o PR

```bash
./mvnw verify              # compila, testa e aplica o gate de cobertura
scripts/smoke-stdio.sh     # fumaça do transporte stdio (requer o jar do verify)
```

## Dados

Nenhum dado real, pessoal ou de empregador entra no repositório. Todo dado de
crédito é fictício e gerado localmente. Segredos nunca são versionados.
