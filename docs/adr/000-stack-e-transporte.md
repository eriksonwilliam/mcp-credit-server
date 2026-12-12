# ADR-000 — Stack e transporte MCP

- **Status:** aceito
- **Data:** 2026-12-12
- **Issue:** #1 (fase 0)

## Contexto

O `mcp-credit-server` expõe um domínio de crédito fictício a agentes de IA via
[Model Context Protocol](https://modelcontextprotocol.io). As ferramentas são
somente leitura e simulação; ações sensíveis exigem aprovação humana fora do
agente (fase 4) e o comportamento precisa ser observável (fase 5).

Antes de escrever código de domínio, a fase 0 fixa:

1. versões de Java, Spring Boot e Spring AI que comprovadamente funcionam juntas;
2. o transporte MCP;
3. build, estrutura de pacotes e como um cliente MCP se conecta para demonstração.

O README inicial citava Java 21; o escopo da fase 0 pede avaliar Java 25.

## Decisão

### Versões

| Componente | Versão | Evidência |
| --- | --- | --- |
| Java | **25** (Temurin 25.0.5 LTS, local e CI) | Boot 4.2.0 "requires at least Java 17 and is compatible with versions up to and including Java 27" [1] |
| Spring Boot | **4.2.0** | GA no Maven Central [2]; exige Spring Framework 7.1.0+ [1] |
| Spring AI | **2.1.0** | GA no Maven Central [3]; o POM de `spring-ai-starter-mcp-server:2.1.0` declara `spring-boot-starter:4.2.0` [4] |
| MCP Java SDK | **2.2.0** (transitivo) | Declarado no POM de `spring-ai-mcp:2.1.0` [5] |
| Protocolo MCP | **2025-11-25** | Versão negociada no handshake do teste de fumaça |
| Maven | **3.9.16** via Maven Wrapper | Boot 4.2.0 exige Maven 3.6.3+ [1] |
| JaCoCo | **0.8.16** | Gate de 100% de linha e branch na fase `verify` |

A compatibilidade não foi assumida só pela documentação: `./mvnw verify` roda
em JDK 25 com o servidor real no ar e o cliente oficial do SDK fazendo
`initialize`, `tools/list`, `resources/list` e `prompts/list`.

### Transporte

- **Principal: Streamable HTTP** (`spring-ai-starter-mcp-server-webmvc`,
  `spring.ai.mcp.server.protocol=STREAMABLE`, endpoint `/mcp`) [6][7].
  Servidor síncrono (`type: SYNC`), ligado só em `127.0.0.1`.
- **Alternativo: stdio**, ativado pelo perfil `stdio`
  (`spring.ai.mcp.server.stdio=true`, sem servidor web, sem banner e sem log
  no console, porque o stdout passa a ser o canal JSON-RPC).

As três capacidades do protocolo (`tools`, `resources`, `prompts`) são
anunciadas desde a fase 0, mesmo vazias, para que o contrato com o cliente
não mude quando entrarem as fases 1 e 3.

### Build e pacotes

Maven com wrapper, `spring-boot-starter-parent` 4.2.0 e `spring-ai-bom` 2.1.0.
Pacote base `dev.eriksonwilliam.mcpcredit`, em arquitetura hexagonal:

```
dev.eriksonwilliam.mcpcredit
├── domain/          regras de crédito fictício, sem framework e sem I/O
├── application/     casos de uso e portas
└── infrastructure/  adapters: borda MCP (tools, resources, prompts) e dados fictícios
```

### Conexão de um cliente para demonstração

- **HTTP:** `./mvnw spring-boot:run` e apontar o cliente MCP para
  `http://127.0.0.1:8080/mcp`.
- **stdio:** `./mvnw package` e configurar o cliente para iniciar
  `java -jar target/mcp-credit-server-0.1.0-SNAPSHOT.jar --spring.profiles.active=stdio`.

## Por que stdio sozinho foi rejeitado

O stdio é o transporte mais simples e o mais comum em clientes desktop, por
isso continua disponível. Mas como único transporte ele atrapalha justamente
as duas fases que dão sentido ao projeto:

**Fase 4 — aprovação humana e contenção.**

- No stdio o servidor é processo filho do cliente, e o único canal que ele tem
  é o pipe desse cliente, que é o próprio agente. A aprovação precisa
  acontecer *fora* do agente; com stdio puro não existe um segundo canal para
  o aprovador sem abrir um servidor de rede de qualquer forma.
- O ciclo de vida é do cliente: reiniciou o cliente, morre o processo e somem
  as aprovações pendentes. Um servidor HTTP de vida longa mantém esse estado
  independente da sessão do agente.
- Autenticação, validação de `Origin`, limites por sessão e allowlist por
  chamador se apoiam em cabeçalhos e sessões HTTP. A especificação de
  autorização do MCP é definida para transportes HTTP [8]; no stdio as credenciais
  vêm do ambiente do processo e não há identidade por requisição.

**Fase 5 — observabilidade e testes.**

- No stdio o stdout é exclusivo do protocolo: qualquer log no console corrompe
  o canal. Com HTTP o log segue o caminho normal.
- Tracing distribuído depende de propagar contexto (`traceparent`) por
  requisição e de spans de servidor por chamada, que a instrumentação HTTP do
  Spring e do OpenTelemetry já entregam. No stdio não há cabeçalhos por
  mensagem nem instrumentação pronta.
- Métricas e health (`/actuator`) exigem um servidor web.
- O teste de fumaça HTTP roda dentro do processo do teste (`@SpringBootTest`
  com porta aleatória e o cliente oficial do SDK), sem gerenciar subprocesso.
  O stdio é validado por um script que sobe o jar como processo filho.

## Alternativas consideradas

- **Java 21 com Spring Boot 3.x e Spring AI 1.x.** Base mais conhecida, mas
  nasceria uma geração atrás: o Spring AI 2.x é o que acompanha o Boot 4 e o
  SDK MCP 2.x. Java 25 é LTS e o Boot 4.2 o suporta oficialmente [1].
- **Só stdio.** Rejeitado; ver seção acima.
- **SSE.** Depreciado no Spring AI desde 2.0.0 em favor de STREAMABLE [6].
- **STATELESS.** Mais simples de escalar horizontalmente, mas sem sessão:
  dificulta correlacionar a aprovação humana da fase 4 com a conversa que a
  pediu. Reavaliar se houver necessidade de escala.
- **WebFlux.** O servidor é síncrono e sem requisito de alta concorrência;
  WebMVC é mais simples de ler e testar.
- **SDK MCP Java puro, sem Spring AI.** Menos dependências, mas sem
  autoconfiguração, anotações de ferramentas e integração com o ecossistema
  Spring (Actuator, Micrometer, Security), que as fases 4 e 5 usam.
- **Gradle.** Equivalente técnico; Maven por convenção do autor.
- **Quarkus (extensão MCP server).** Menor uso de memória e startup mais
  rápido, mas a stack planejada do projeto é Spring e a densidade de
  container não é requisito aqui.

## Consequências

- O endpoint HTTP do Spring AI não tem autenticação por padrão [6]. Até a
  fase 4, o servidor escuta só em `127.0.0.1`; não deve ser exposto em rede.
- O perfil `stdio` precisa continuar sem nenhuma escrita no stdout além do
  protocolo. O script `scripts/smoke-stdio.sh`, executado na CI, falha se
  aparecer qualquer linha que não seja JSON-RPC.
- O gate de cobertura (100% de linha e branch, exceto o entrypoint) já está
  ativo; na fase 0 não há código além do entrypoint, então ele passa sem
  esforço, mas vale integralmente a partir da fase 1.
- Atualizar Boot ou Spring AI exige conferir o par: o Spring AI declara a
  versão do Boot com que foi construído [4].

## Fontes

Consultadas em 2026-12-12.

1. Spring Boot 4.2.0 — System Requirements: <https://docs.spring.io/spring-boot/system-requirements.html>
2. Maven Central — `spring-boot-starter-parent`: <https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-starter-parent/maven-metadata.xml>
3. Maven Central — `spring-ai-bom`: <https://repo1.maven.org/maven2/org/springframework/ai/spring-ai-bom/maven-metadata.xml>
4. POM de `spring-ai-starter-mcp-server` 2.1.0: <https://repo1.maven.org/maven2/org/springframework/ai/spring-ai-starter-mcp-server/2.1.0/spring-ai-starter-mcp-server-2.1.0.pom>
5. POM de `spring-ai-mcp` 2.1.0: <https://repo1.maven.org/maven2/org/springframework/ai/spring-ai-mcp/2.1.0/spring-ai-mcp-2.1.0.pom>
6. Spring AI 2.1.0 — MCP Server Boot Starter: <https://docs.spring.io/spring-ai/reference/api/mcp/mcp-server-boot-starter-docs.html>
7. Spring AI 2.1.0 — Streamable-HTTP MCP Servers: <https://docs.spring.io/spring-ai/reference/api/mcp/mcp-streamable-http-server-boot-starter-docs.html>
8. MCP 2025-11-25 — Authorization: <https://modelcontextprotocol.io/specification/2025-11-25/basic/authorization>
