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
scripts/verificar.sh                # build limpo, testes, gate de cobertura e fumaças stdio e HTTP
python3 scripts/verificar-links.py  # links internos dos .md
```

Se o PR mudar uma ferramenta, um resource ou um prompt, atualize o contrato
(`./mvnw test -Dtest=ContratoMcpTest -Dcontrato.atualizar=true`) e o catálogo
do README, e revise o diff dos JSON.

## Release

A release é publicada pela CI quando uma tag `vX.Y.Z` é enviada, depois do
merge na `main`:

1. a versão do `pom.xml` e a do `serverInfo` em `application.yaml` batem com a tag;
2. o `CHANGELOG.md` tem a seção `## [X.Y.Z]`;
3. `git tag vX.Y.Z && git push origin vX.Y.Z`.

O workflow `release.yml` roda o `verify` e as fumaças, gera o `SHA256SUMS` e
publica a release com as notas da seção do CHANGELOG.

## Dados

Nenhum dado real, pessoal ou de empregador entra no repositório. Todo dado de
crédito é fictício e gerado localmente. Segredos nunca são versionados.
