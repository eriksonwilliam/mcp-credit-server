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
| `simular_compra_parcelada` | `clienteId`, `valorCentavos` (1 a 10.000.000), `parcelas` (1 a 24), `taxaMensalPontosBase` (opcional, 0 a 1.500) | cronograma, total, juros e impacto no limite |
| `simular_pagamento_fatura` | `clienteId`, `valorPagamentoCentavos` (1 a 10.000.000), `taxaRotativoMensalPontosBase` (opcional, 0 a 1.500) | quitação, saldo no rotativo, juros de um ciclo e limite liberado |

Qualquer campo fora dos listados é recusado. As simulações não gravam nada:
projetam um cenário sobre a carteira e devolvem o resultado.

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

## 7. Simulações

As duas ferramentas de simulação recebem a carteira como ela está e devolvem
uma projeção. Nada é gravado: repetir a chamada dá a mesma resposta e a
carteira continua igual. Um teste confere a carteira antes e depois de todas
as chamadas.

Toda resposta de simulação traz três marcas:

- `"natureza": "SIMULACAO"`;
- um `aviso` dizendo que não é oferta, proposta nem aprovação de crédito;
- um bloco `premissas` com `"ficticias": true`, a taxa usada, se ela foi a
  padrão, o prazo, a regra de arredondamento e as regras do cálculo.

Taxas em **pontos-base** inteiros: 1 ponto-base = 0,01%, então 199 = 1,99% ao
mês. A taxa nunca passa por número de ponto flutuante.

| Taxa padrão fictícia | Pontos-base | Quando vale |
| --- | --- | --- |
| Compra parcelada | 0 (sem juros) | `taxaMensalPontosBase` omitida |
| Rotativo | 999 (9,99% ao mês) | `taxaRotativoMensalPontosBase` omitida |

### 7.1 Compra parcelada com juros

> **Pessoa:** Se o CLI-002 comprar R$ 1.200,00 em 12 vezes a 1,99% ao mês, quanto fica cada parcela?

```json
{"method": "tools/call", "params": {"name": "simular_compra_parcelada",
  "arguments": {"clienteId": "CLI-002", "valorCentavos": 120000, "parcelas": 12, "taxaMensalPontosBase": 199}}}
```

```json
{
  "natureza": "SIMULACAO",
  "aviso": "Simulação com premissas fictícias sobre dados sintéticos. Não é oferta, proposta nem aprovação de crédito, e nada foi registrado ou movimentado.",
  "clienteId": "CLI-002",
  "valorCentavos": 120000,
  "parcelas": 12,
  "cronograma": [
    {"numero": 1, "competencia": "2027-01", "vencimento": "2027-01-05", "valorCentavos": 11340},
    {"numero": 2, "competencia": "2027-02", "vencimento": "2027-02-05", "valorCentavos": 11340},
    {"numero": 12, "competencia": "2027-12", "vencimento": "2027-12-05", "valorCentavos": 11340}
  ],
  "totalCentavos": 136080,
  "jurosCentavos": 16080,
  "disponivelAntesCentavos": 201399,
  "cabeNoLimite": true,
  "disponivelDepoisCentavos": 81399,
  "excedenteCentavos": 0,
  "premissas": {
    "ficticias": true,
    "taxaMensalPontosBase": 199,
    "taxaMensalPercentual": 1.99,
    "taxaPadrao": false,
    "prazoMeses": 12,
    "arredondamento": "Valores em centavos. Parcelas da tabela Price e juros do rotativo são arredondados ao centavo mais próximo, com meio centavo para cima (HALF_UP).",
    "regras": [
      "Taxa zero: valor dividido igualmente entre as parcelas, com o resto da divisão na última; o total é igual ao valor, que precisa ser de ao menos 1 centavo por parcela.",
      "Taxa maior que zero: tabela Price, juros compostos mensais e parcelas iguais.",
      "Cada parcela vale no mínimo 1 centavo; na tabela Price, se o arredondamento deixar o total abaixo do valor, a diferença vai na última parcela.",
      "A primeira parcela cai na fatura aberta; as demais, nas competências seguintes.",
      "A compra consome do limite o valor total à vista; se não couber, o limite projetado não muda."
    ]
  }
}
```

O cronograma real tem as 12 parcelas; aqui aparecem a 1ª, a 2ª e a 12ª. A
1ª parcela cai em janeiro porque a fatura aberta do CLI-002 é a de 2027-01.

Conta: 120.000 × 0,0199 × 1,0199¹² / (1,0199¹² − 1) = 11.339,9, arredondado
para 11.340. São 12 × 11.340 = 136.080, com 16.080 de juros.

> **Agente:** Na simulação, são 12 parcelas de R$ 113,40 de janeiro a dezembro de 2027, R$ 1.360,80 no total, sendo R$ 160,80 de juros. A compra cabe no limite e deixaria R$ 813,99 disponíveis. É só uma projeção com premissas fictícias, não uma oferta de crédito.

Sem `taxaMensalPontosBase`, a mesma compra em 3 vezes usa a taxa padrão de 0
e sai em 3 × 40.000, com `"taxaPadrao": true` nas premissas.

### 7.2 Valores pequenos: piso de 1 centavo

Cada parcela vale **no mínimo 1 centavo**, com ou sem juros.

**Com juros (tabela Price).** O arredondamento pode dar parcela zero ou total
abaixo do valor da compra. Quando o total fica abaixo do valor, a diferença vai
na **última parcela**. Assim o total nunca fica abaixo do valor.

| Chamada | Parcela pela Price | Cronograma devolvido | Total | Juros |
| --- | --- | --- | --- | --- |
| 1 centavo em 24× a 1.500 pb | 0,155, arredondada para 0 | 24 × 1 | 24 | 23 |
| 100 centavos em 3× a 1 pb | 33,34, arredondada para 33 | 33 + 33 + 34 | 100 | 0 |

**Sem juros.** O valor é dividido igualmente e o resto da divisão vai na
**última parcela**. O total é sempre igual ao valor. Por isso o valor precisa
ser de ao menos 1 centavo por parcela; abaixo disso, a simulação é recusada.

| Chamada | Cronograma devolvido | Total | Juros |
| --- | --- | --- | --- |
| 100 centavos em 3× | 33 + 33 + 34 | 100 | 0 |
| 24 centavos em 24× | 24 × 1 | 24 | 0 |
| 25 centavos em 24× | 23 × 1 + 2 | 25 | 0 |
| 1 centavo em 24× | recusada com `isError: true` | — | — |

A recusa de 1 centavo em 24× responde:
`Sem juros, cada parcela vale no mínimo 1 centavo: em 24 parcelas, o valor deve ser de pelo menos 24 centavos.`

### 7.3 Limite exato e acima do limite

O CLI-002 tem 201.399 centavos disponíveis.

| `valorCentavos` | `cabeNoLimite` | `disponivelDepoisCentavos` | `excedenteCentavos` |
| --- | --- | --- | --- |
| 201399 | `true` | 0 | 0 |
| 201400 | `false` | 201399 | 1 |

Quando a compra não cabe, o limite projetado não muda e o excedente diz quanto
falta.

### 7.4 Pagamento parcial e rotativo

> **Pessoa:** E se o CLI-002 pagar só R$ 50,00 da fatura?

```json
{"method": "tools/call", "params": {"name": "simular_pagamento_fatura",
  "arguments": {"clienteId": "CLI-002", "valorPagamentoCentavos": 5000}}}
```

```json
{
  "natureza": "SIMULACAO",
  "aviso": "Simulação com premissas fictícias sobre dados sintéticos. Não é oferta, proposta nem aprovação de crédito, e nada foi registrado ou movimentado.",
  "clienteId": "CLI-002",
  "competencia": "2026-12",
  "vencimento": "2026-12-05",
  "totalFaturaCentavos": 10203,
  "valorPagamentoCentavos": 5000,
  "quitada": false,
  "saldoRotativoCentavos": 5203,
  "jurosRotativoCentavos": 520,
  "saldoProximaFaturaCentavos": 5723,
  "disponivelAntesCentavos": 201399,
  "disponivelDepoisCentavos": 206399,
  "premissas": {
    "ficticias": true,
    "taxaMensalPontosBase": 999,
    "taxaMensalPercentual": 9.99,
    "taxaPadrao": true,
    "prazoMeses": 1,
    "arredondamento": "Valores em centavos. Parcelas da tabela Price e juros do rotativo são arredondados ao centavo mais próximo, com meio centavo para cima (HALF_UP).",
    "regras": [
      "O pagamento é aplicado à fatura fechada que ainda não venceu.",
      "O valor pago libera limite na mesma quantia.",
      "O saldo não pago vai para o rotativo e paga juros de um ciclo pela taxa informada.",
      "Nenhum outro encargo é considerado: sem multa, mora ou tributos."
    ]
  }
}
```

Conta: 10.203 − 5.000 = 5.203 no rotativo; 5.203 × 9,99% = 519,78, arredondado
para 520 de juros; 5.723 na próxima fatura.

> **Agente:** Pagando R$ 50,00 da fatura de R$ 102,03, R$ 52,03 iriam para o rotativo. Com a taxa fictícia padrão de 9,99% ao mês, isso vira R$ 57,23 na próxima fatura. O limite disponível subiria R$ 50,00. É uma simulação com premissas fictícias, sem nenhum encargo além dessa taxa.

Pagando o total (`"valorPagamentoCentavos": 10203`), a fatura fica
`"quitada": true`, sem rotativo nem juros, e o disponível vai para 211.602.

Na massa padrão, os clientes com fatura fechada a pagar são o CLI-002, o
CLI-007 e o CLI-015.

### 7.5 Erros das simulações

| Chamada | Resposta (`isError: true`) |
| --- | --- |
| `simular_pagamento_fatura` com 10204 no CLI-002 | `O valor do pagamento não pode ser maior que o total da fatura fechada.` |
| `simular_pagamento_fatura` no CLI-001 | `Não há fatura fechada a pagar para o cliente CLI-001.` |
| `simular_pagamento_fatura` no CLI-014 | `A fatura fechada do cliente CLI-014 não tem valor a pagar.` |
| `simular_compra_parcelada` com `"valorCentavos": 0` | o SDK barra pelo schema (mínimo 1) |
| `simular_compra_parcelada` sem juros com 1 centavo em 24 parcelas | `Sem juros, cada parcela vale no mínimo 1 centavo: em 24 parcelas, o valor deve ser de pelo menos 24 centavos.` |
| `simular_compra_parcelada` com um campo `"cupom"` | o SDK barra pelo schema (campo não permitido) |

Se a validação do SDK não estiver ativa, o servidor recusa o campo desconhecido
por conta própria, com
`Há argumentos não reconhecidos. Aceitos: clienteId, parcelas, taxaMensalPontosBase, valorCentavos.`,
sem repetir o nome enviado.

