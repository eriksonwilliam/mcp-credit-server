# ADR-003 — Autenticação, limites e auditoria no transporte HTTP

- **Status:** aceito
- **Data:** 2026-12-13
- **Issue:** #5 (fase 4)

## Contexto

Até a fase 3, o endpoint `/mcp` só validava `Origin` e `Host` e escutava em
`127.0.0.1`. Qualquer processo da máquina podia chamar ferramentas, sem
identidade, sem limite de volume e sem registro. A fase 4 pede:

- autenticação no transporte HTTP, com a recusa vindo antes de qualquer
  ferramenta, resource ou prompt;
- segredo só por variável de ambiente;
- rate limit por cliente;
- limites de tamanho e de tempo;
- uma trilha de auditoria sem segredo e sem argumento completo.

O stdio continua sendo um processo filho local do host MCP. Quem o inicia já
controla a máquina, então ele não usa token.

## Decisão

**Um filtro de servlet próprio (`FiltroDeSegurancaMcp`) na frente de `/mcp`,
sem dependência nova.** Ele roda quatro passos nesta ordem, e o primeiro que
falha responde em `text/plain`, sem chegar ao SDK MCP:

| Passo | Falha | Resposta |
| --- | --- | --- |
| 1. `Origin` e `Host` (validador oficial do SDK) | origem ou host fora da lista | 403 / 421 |
| 2. Token bearer | ausente, esquema errado ou desconhecido | 401 com `WWW-Authenticate: Bearer realm="mcp-credit-server"` |
| 3. Rate limit do cliente autenticado | sem ficha no balde | 429 com `Retry-After` em segundos |
| 4. Tamanho do corpo (POST) | sem `Content-Length` / acima do limite | 411 / 413 |

O validador de `Origin` e `Host` continua também dentro do transporte do SDK,
como na fase 0. Isso é redundante de propósito, para o caso de o filtro sair
por engano.

### Tokens

- Os tokens vêm só de `MCP_CREDIT_HTTP_TOKENS`, no formato
  `nome=token,nome=token`. O nome identifica o cliente na auditoria e no rate
  limit.
- Cada token tem de 32 a 512 caracteres. Nome ou token repetido impede a
  subida.
- Sem a variável, o servidor HTTP **não sobe** (fail closed). A mensagem de
  erro cita a variável e nunca o valor.
- A memória guarda só o SHA-256 de cada token. A comparação percorre todos os
  resumos com `MessageDigest.isEqual`, em tempo constante, e não para no
  primeiro acerto.
- O token não aparece em log, auditoria, mensagem de erro nem resposta. O
  teste de sabotagem e a fumaça da CI procuram o valor no log e falham se o
  acharem.

### Limites (todos em `application.yaml`)

| Propriedade | Padrão | Efeito |
| --- | --- | --- |
| `mcp-credit.limites.requisicoes-por-minuto` | 120 | reposição do balde de cada cliente |
| `mcp-credit.limites.rajada` | 20 | capacidade do balde |
| `mcp-credit.http.tamanho-maximo-da-requisicao-bytes` | 65536 | corpo de POST maior recebe 413 |
| `mcp-credit.http.sessao-ociosa` | 30m | sessão MCP sem uso é descartada pelo transporte |
| `mcp-credit.ferramentas.tamanho-maximo-da-resposta-bytes` | 262144 | resposta de ferramenta maior vira `isError` sem enviar o conteúdo |
| `mcp-credit.ferramentas.permitidas` | as 7 ferramentas | allowlist; um nome que não existe impede a subida |

O balde de fichas usa aritmética inteira e o relógio injetado (`Clock`), então
o teste de rajada avança o tempo sem dormir. Uma requisição recusada não gasta
ficha. Os campos de texto têm `maxLength: 64` no schema e a mesma checagem em
`Argumentos`, mantendo a dupla barreira.

### Auditoria

- A porta é `TrilhaDeAuditoria`, na camada de aplicação. Cada chamada gera um
  `RegistroDeAuditoria`, gravado como uma linha JSON.
- No HTTP, a linha vai para o logger `mcp-credit.auditoria`. No stdio, vai
  para o stderr, porque o stdout é só protocolo.
- Campos registrados:
  - `momento` (UTC);
  - `cliente` (nome do token, `anonimo` antes da autenticação ou `stdio-local`);
  - `canal` (`http` ou `stdio`);
  - `tipo`: `ferramenta`, `resource`, `prompt` ou `http`;
  - `alvo`;
  - `argumentos`: só os **nomes** aceitos, mais a contagem dos não
    reconhecidos;
  - `resultado` e `duracaoMs`.
- Valores de argumento, URI crua e corpo nunca entram na linha. O alvo de um
  resource é o nome do recurso (`resumo-do-cliente`), não a URI com o ID.
- Uma ferramenta inexistente é auditada pelo filtro como
  `FERRAMENTA_INEXISTENTE`. O nome entra na linha só se tiver formato de nome
  de ferramenta; caso contrário, vira `<nome-invalido>`.

## Alternativas consideradas

- **Spring Security.** Resolveria o bearer com `oauth2-resource-server`, mas
  traz a cadeia inteira de segurança, um JWT que o projeto não emite e
  configuração que o leitor precisa conhecer para auditar. O filtro tem uma
  classe, quatro passos lidos de cima para baixo e 100% de cobertura. Para
  tokens estáticos em loopback, o ganho não paga a dependência.
- **Um único token sem nome.** É mais simples, mas o rate limit e a auditoria
  passariam a ser globais e não diriam quem fez a chamada.
- **Rate limit por IP.** Em loopback, todo mundo é `127.0.0.1`. Limitar por
  cliente autenticado é o que separa um agente de outro.
- **Bucket4j ou Resilience4j.** Um balde de fichas cabe em 60 linhas com
  `ConcurrentHashMap.compute`. Não justifica dependência.
- **Timeout por handler.** Exigiria um executor próprio em volta do SDK
  síncrono e cancelamento de threads. Os handlers aqui só leem memória e
  terminam em milissegundos. Fica `sessao-ociosa` como limite de tempo, e a
  falta de timeout por chamada entra como risco aceito no
  [threat model](../threat-model.md).

## Consequências

- `./mvnw spring-boot:run` e `java -jar` no perfil HTTP exigem
  `MCP_CREDIT_HTTP_TOKENS`. O perfil stdio não exige.
- Quem pede antes de autenticar (401, 403, 421) não é limitado: o rate limit
  só tem por que contar quem já tem identidade. Em loopback, isso fica como
  risco aceito.
- Tokens estáticos não são autenticação de produção: não há expiração,
  rotação sem reinício nem escopo por ferramenta. Isso está fora do escopo da
  issue #5, e o caminho de produção (OAuth 2.1, conforme a especificação MCP)
  fica registrado no threat model.
