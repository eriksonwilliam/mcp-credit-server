# Exemplos de uso das ferramentas

Respostas reais do servidor com a massa padrão (`seed: 42`, 20 clientes,
data de referência `2026-11-30`), capturadas pelo transporte stdio. Como a
massa é determinística, quem rodar o servidor com a mesma configuração recebe
exatamente estes valores.

Todo dado é fictício: clientes, estabelecimentos e valores são gerados
localmente. Valores monetários vêm sempre em **centavos** (inteiro); quem
converte para reais é o agente, na hora de responder.

Cada exemplo mostra a pergunta de uma pessoa ao agente, a chamada MCP que o
agente faz e o `structuredContent` devolvido. A resposta também traz o mesmo
JSON em `content[0].text`, para clientes que ainda não leem conteúdo
estruturado; ele foi omitido aqui para não repetir.

## Ferramentas

| Ferramenta | Entrada | O que devolve |
| --- | --- | --- |
| `listar_clientes` | nenhuma | ID, nome sintético, limite total e dia de vencimento de cada cliente |
| `consultar_limite` | `clienteId` | limite total, utilizado, disponível e percentual utilizado |
| `consultar_fatura` | `clienteId`, `competencia` (opcional, `AAAA-MM`) | status, fechamento, vencimento, total e compras do ciclo |
| `extrato_recente` | `clienteId`, `quantidade` (opcional, 1 a 50, padrão 10) | lançamentos do mais novo para o mais antigo |
| `resumo_carteira` | nenhuma | consolidado da carteira e faturas por status |

Todas são somente leitura e se anunciam assim no `tools/list`
(`readOnlyHint: true`, `destructiveHint: false`, `idempotentHint: true`).

## Convenções fictícias do domínio

Estas regras foram escolhidas para este projeto. Não reproduzem regra de
nenhuma instituição real.

- A fatura **fecha 7 dias antes do vencimento**.
- O ciclo de uma fatura vai do dia seguinte ao fechamento anterior até o seu fechamento.
- Status: `ABERTA` (ciclo em curso), `FECHADA` (fechou e ainda não venceu), `PAGA` (venceu).
- Toda fatura vencida foi paga integralmente no vencimento e aparece no extrato como `PAGAMENTO`.
- **Utilizado** é a soma das faturas ainda não pagas (`ABERTA` e `FECHADA`).
- `consultar_fatura` sem `competencia` devolve a fatura mais recente já fechada.

## 1. Descobrir os clientes

> **Pessoa:** Quais clientes existem na carteira?

```json
{"method": "tools/call", "params": {"name": "listar_clientes", "arguments": {}}}
```

```json
{
  "quantidade": 20,
  "clientes": [
    {"clienteId": "CLI-001", "nome": "Cliente Sintético 001", "limiteTotalCentavos": 100000, "diaVencimento": 20},
    {"clienteId": "CLI-002", "nome": "Cliente Sintético 002", "limiteTotalCentavos": 250000, "diaVencimento": 5},
    {"clienteId": "CLI-003", "nome": "Cliente Sintético 003", "limiteTotalCentavos": 2000000, "diaVencimento": 25}
  ]
}
```

A lista real tem os 20 clientes; aqui aparecem só os três primeiros.

> **Agente:** A carteira tem 20 clientes sintéticos, de CLI-001 a CLI-020. O CLI-002, por exemplo, tem limite de R$ 2.500,00 e vencimento no dia 5.

## 2. Fatura a pagar

> **Pessoa:** Quanto o CLI-002 tem para pagar e quando vence?

```json
{"method": "tools/call", "params": {"name": "consultar_fatura", "arguments": {"clienteId": "CLI-002"}}}
```

```json
{
  "clienteId": "CLI-002",
  "competencia": "2026-12",
  "status": "FECHADA",
  "fechamento": "2026-11-28",
  "vencimento": "2026-12-05",
  "totalCentavos": 10203,
  "compras": [
    {"data": "2026-11-01", "tipo": "COMPRA", "descricao": "Livraria Sintética", "valorCentavos": 555},
    {"data": "2026-11-02", "tipo": "COMPRA", "descricao": "Livraria Sintética", "valorCentavos": 6626},
    {"data": "2026-11-07", "tipo": "COMPRA", "descricao": "Loja de Teste", "valorCentavos": 3022}
  ]
}
```

> **Agente:** A fatura de dezembro do CLI-002 fechou em 28/11 com R$ 102,03 em três compras e vence em 05/12/2026.

## 3. Limite disponível

> **Pessoa:** E quanto de limite ele ainda tem?

```json
{"method": "tools/call", "params": {"name": "consultar_limite", "arguments": {"clienteId": "CLI-002"}}}
```

```json
{
  "clienteId": "CLI-002",
  "dataReferencia": "2026-11-30",
  "limiteTotalCentavos": 250000,
  "utilizadoCentavos": 48601,
  "disponivelCentavos": 201399,
  "utilizacaoPercentual": 19.44
}
```

O utilizado soma a fatura fechada (10.203) e a aberta de janeiro de 2027
(38.398): 48.601 centavos. Para ver a aberta:
`consultar_fatura` com `{"clienteId": "CLI-002", "competencia": "2027-01"}`.

> **Agente:** O CLI-002 tem R$ 2.013,99 disponíveis de um limite de R$ 2.500,00, ou seja, 19,44% utilizado, somando a fatura fechada e a que ainda está aberta.

## 4. Últimos lançamentos

> **Pessoa:** Mostre os três últimos lançamentos do CLI-002.

```json
{"method": "tools/call", "params": {"name": "extrato_recente", "arguments": {"clienteId": "CLI-002", "quantidade": 3}}}
```

```json
{
  "clienteId": "CLI-002",
  "quantidade": 3,
  "transacoes": [
    {"data": "2026-11-29", "tipo": "COMPRA", "descricao": "Mercado Fictício", "valorCentavos": 12100},
    {"data": "2026-11-29", "tipo": "COMPRA", "descricao": "Livraria Sintética", "valorCentavos": 2430},
    {"data": "2026-11-29", "tipo": "COMPRA", "descricao": "Padaria Imaginária", "valorCentavos": 8773}
  ]
}
```

> **Agente:** Os três últimos lançamentos são compras de 29/11: R$ 121,00 no Mercado Fictício, R$ 24,30 na Livraria Sintética e R$ 87,73 na Padaria Imaginária.

## 5. Visão da carteira

> **Pessoa:** Como está a carteira como um todo?

```json
{"method": "tools/call", "params": {"name": "resumo_carteira", "arguments": {}}}
```

```json
{
  "dataReferencia": "2026-11-30",
  "quantidadeClientes": 20,
  "limiteTotalCentavos": 22450000,
  "utilizadoCentavos": 2623088,
  "disponivelCentavos": 19826912,
  "utilizacaoPercentual": 11.68,
  "faturasAbertas": 20,
  "faturasFechadas": 4,
  "faturasPagas": 56
}
```

> **Agente:** Em 30/11/2026 os 20 clientes somam R$ 224.500,00 de limite, com 11,68% utilizado. Há 4 faturas fechadas aguardando vencimento.

## 6. Erros

Os erros voltam como resultado de ferramenta com `isError: true` e uma
mensagem para o agente corrigir a chamada. A mensagem nunca traz stack trace,
nome de classe ou dado de outro cliente. No máximo repete o ID que o próprio
agente informou.

> **Pessoa:** Qual o limite do CLI-999?

```json
{"method": "tools/call", "params": {"name": "consultar_limite", "arguments": {"clienteId": "CLI-999"}}}
```

```json
{
  "content": [{"type": "text", "text": "Cliente CLI-999 não encontrado. Use listar_clientes para ver os clientes disponíveis."}],
  "isError": true
}
```

Uma entrada fora do schema é barrada pelo SDK MCP antes de chegar ao domínio,
por exemplo `"quantidade": 100` no `extrato_recente`. A mensagem cita a regra
do schema (máximo de 50), sem repetir o valor enviado. O texto vem no idioma
do locale da JVM.

Uma falha inesperada no servidor devolve só
`Não foi possível concluir a consulta por um erro interno. Tente novamente mais tarde.`
O detalhe fica no log do servidor.
