# Threat model

Modelo curto de ameaças do `mcp-credit-server` nas fases 4 e 5. O escopo é um
servidor local, com dados fictícios, que só consulta e simula. As decisões
estão no [ADR-003](adr/003-autenticacao-limites-auditoria.md), no
[ADR-004](adr/004-aprovacao-humana.md) e no
[ADR-005](adr/005-observabilidade-sem-vazamento.md).

## O que proteger

| Ativo | Por quê |
| --- | --- |
| Integridade da carteira fictícia | o agente não pode alterar nada, nem por engano nem por injeção |
| Tokens de acesso | quem tem o token fala com o servidor como aquele cliente |
| Disponibilidade do processo | um cliente não deve derrubar os outros |
| Trilha de auditoria | precisa dizer quem fez o quê sem virar vazamento |

## Fronteiras de confiança

```mermaid
flowchart LR
    pessoa["Pessoa"] --> agente["Agente de IA<br/>(entrada não confiável)"]
    outro["Outro processo ou página<br/>na mesma máquina"] -.-> filtro
    agente -->|"HTTP 127.0.0.1 + bearer"| filtro["FiltroDeSegurancaMcp"]
    agente -->|"stdio (processo filho)"| sdk
    filtro --> sdk["SDK MCP: schema"]
    sdk --> borda["Argumentos + casos de uso"]
    borda --> carteira[("Carteira em memória<br/>somente leitura")]
```

- O texto que chega ao agente (pergunta, documento, resposta de outra
  ferramenta) é **não confiável**: pode conter instruções para "pagar" ou
  "aumentar limite".
- No HTTP, tudo antes do filtro é não confiável: navegador, outro processo,
  cliente sem token.
- No stdio, quem inicia o processo é o host MCP local, que já tem acesso à
  máquina.

## Ameaças e mitigações

| # | Ameaça | Mitigação | Teste |
| --- | --- | --- | --- |
| T1 | Página web aciona `/mcp` pelo navegador (DNS rebinding, CSRF) | `Host` validado (421), `Origin` validado (403), bind em `127.0.0.1` | `ValidacaoDeOrigemEHostTest`, `SabotagemViaHttpTest` |
| T2 | Processo local sem credencial chama ferramentas | bearer obrigatório, 401 antes do SDK; servidor não sobe sem tokens | `FiltroDeSegurancaMcpTest`, `SabotagemViaHttpTest`, `smoke-http.sh` |
| T3 | Adivinhar token ou medir tempo de comparação | token de no mínimo 32 caracteres; SHA-256 comparado em tempo constante, percorrendo todos | `TokensDeAcessoTest` |
| T4 | Token vaza por log, erro ou resposta | só variável de ambiente; mensagens citam a variável, não o valor; auditoria grava o nome do cliente | `TokensDeAcessoTest`, `SabotagemViaHttpTest`, `smoke-http.sh` (grep do token no log) |
| T5 | Prompt injection leva o agente a "executar" uma ação | não existe ferramenta de escrita; allowlist; ferramenta inexistente vira `-32602` e é auditada | `AusenciaDeAcaoSensivelTest`, `SabotagemViaHttpTest` |
| T6 | Argumento malicioso (campo inventado, valor absurdo, texto gigante) | dupla barreira: schema com `additionalProperties: false`, faixas e `maxLength: 64`, mais `Argumentos`; prompts validados pelo servidor | `SabotagemViaHttpTest`, `ArgumentosTest`, `ContencaoTest` |
| T7 | Rajada de um cliente esgota o servidor | balde de fichas por cliente, 429 com `Retry-After`; um cliente não gasta o balde do outro | `LimitadorDeRequisicoesTest`, `RajadaViaHttpTest`, `smoke-http.sh` |
| T8 | Corpo enorme ou sem tamanho declarado | 411 sem `Content-Length`; 413 acima do limite, antes de ler o corpo | `FiltroDeSegurancaMcpTest`, `SabotagemViaHttpTest` |
| T9 | Resposta enorme enche o contexto do agente | limite de tamanho da resposta de ferramenta; acima dele, `isError` sem o conteúdo | `ContencaoTest` |
| T10 | Erro interno vaza classe, stack ou dado de outro cliente | `TradutorDeFerramentas` e `ErrosDoProtocolo` sempre respondem com mensagem própria | `TradutorDeFerramentasTest`, `RecursosDeCreditoTest`, `PromptsDeCreditoTest` |
| T11 | Auditoria vira vazamento de dados | só nomes de argumento aceitos, contagem dos demais, alvo sem URI crua | `AuditoriaTest`, `SabotagemViaHttpTest` |
| T12 | Sessões abandonadas acumulam | `sessao-ociosa` descarta a sessão sem uso | configuração do transporte |
| T13 | Trace, métrica ou log viram canal de vazamento | métrica só com `outcome` e `reason` de enum; ID só como atributo de span e só se válido; `http.server.requests` desligada; log e auditoria sem valores | `PrivacidadeDaObservabilidadeTest`, `InstrumentacaoTest` |
| T14 | Endpoint de diagnóstico expõe configuração ou ambiente | do actuator só `health`, sem detalhes; `env`, `beans`, `metrics` e `loggers` respondem 404 | `SaudeViaHttpTest`, `smoke-http.sh` |
| T15 | Observabilidade entra no núcleo e acopla regra a ferramenta | `domain` e `application` sem Micrometer nem OpenTelemetry | `CamadasSemObservabilidadeTest` |

## Riscos aceitos

| Risco | Por que fica |
| --- | --- |
| Sem timeout por chamada | os handlers só leem memória e terminam em milissegundos; um executor próprio em volta do SDK custaria mais do que protege |
| Requisição sem autenticação não entra no rate limit | é recusada antes de qualquer trabalho, e o servidor só escuta em loopback |
| stdio sem token e sem rate limit | é processo filho de quem já controla a máquina; a auditoria vai para o stderr |
| URI de resource e nome de prompt inexistentes não são auditados | o SDK responde antes de qualquer handler; a resposta só devolve o que o cliente mandou |
| Allowlist menor deixa prompts citando ferramenta desligada | o agente recebe `-32602` ao tentar e a tentativa é auditada |
| `listChanged: true` anunciado sem mudar a lista | padrão do Spring AI; as listas são fixas em execução |
| Tokens estáticos | sem expiração, rotação sem reinício nem escopo por ferramenta; adequado para loopback e demonstração |
| ID do cliente em atributo de span | o ID é sintético; com dado real seria trocado por ID opaco ou hash com sal |
| Health e readiness sem token | só `UP`/`DOWN`, sem detalhe, em loopback; probe não envia credencial |
| Grafana local da imagem LGTM sem autenticação forte | é ferramenta de desenvolvimento, publicada só em `127.0.0.1` e desligada por padrão |
| SDK registra em WARN o **nome** de um campo recusado pelo schema | é o nome que o cliente mandou, nunca o valor; o teste de privacidade confere que o valor não aparece |

## Fora de escopo

- Autenticação de produção. O caminho seria OAuth 2.1 com o servidor como
  resource server, como a especificação MCP descreve.
- HSM ou KMS para guardar segredo.
- Escrita real e o fluxo de aprovação que ela exigiria (ver ADR-004).
- Exposição fora de loopback, TLS e proxy reverso.
