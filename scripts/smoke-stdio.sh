#!/usr/bin/env bash
# Fumaça do perfil stdio: sobe o jar empacotado como processo filho, faz o
# handshake MCP pelo stdin/stdout, confere as listagens das três capacidades,
# chama ferramentas, lê resources e renderiza um prompt de verdade. Uso: scripts/smoke-stdio.sh [caminho-do-jar]
set -euo pipefail

jar="${1:-$(ls target/mcp-credit-server-*.jar | grep -v '\.original$' | head -n 1)}"
timeout_seconds="${SMOKE_TIMEOUT_SECONDS:-60}"

coproc SERVER { exec java -jar "$jar" --spring.profiles.active=stdio; }
trap 'kill "$SERVER_PID" 2>/dev/null || true' EXIT

send() { printf '%s\n' "$1" >&"${SERVER[1]}"; }

# Lê linhas do stdout do servidor até achar a resposta do id pedido.
# Qualquer linha que não seja JSON-RPC é falha: no stdio o stdout é só protocolo.
await_response() {
    local id="$1" line
    while IFS= read -r -t "$timeout_seconds" line <&"${SERVER[0]}"; do
        if [[ "$line" != \{*\"jsonrpc\":\"2.0\"* ]]; then
            echo "FALHA: saída que não é JSON-RPC no stdout: $line" >&2
            exit 1
        fi
        if [[ "$line" == *\"id\":$id[,\}]* ]]; then
            printf '%s\n' "$line"
            return 0
        fi
    done
    echo "FALHA: sem resposta para id $id em ${timeout_seconds}s" >&2
    exit 1
}

expect() {
    local description="$1" response="$2" pattern="$3"
    if [[ "$response" == *"$pattern"* ]]; then
        echo "ok   $description"
    else
        echo "FALHA $description: esperado '$pattern' em $response" >&2
        exit 1
    fi
}

send '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-11-25","capabilities":{},"clientInfo":{"name":"smoke-stdio","version":"0.0.0"}}}'
initialize="$(await_response 1)"
expect "initialize identifica o servidor" "$initialize" '"name":"mcp-credit-server"'
expect "initialize anuncia tools" "$initialize" '"tools":{'
expect "initialize anuncia resources" "$initialize" '"resources":{'
expect "initialize anuncia prompts" "$initialize" '"prompts":{'

send '{"jsonrpc":"2.0","method":"notifications/initialized"}'

send '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'
tools="$(await_response 2)"
for tool in listar_clientes consultar_limite consultar_fatura extrato_recente resumo_carteira \
    simular_compra_parcelada simular_pagamento_fatura; do
    expect "tools/list traz $tool" "$tools" "\"name\":\"$tool\""
done

send '{"jsonrpc":"2.0","id":3,"method":"resources/list"}'
resources="$(await_response 3)"
expect "resources/list traz credit://clientes" "$resources" '"uri":"credit://clientes"'
expect "resources/list traz credit://politicas/limites" "$resources" '"uri":"credit://politicas/limites"'

send '{"jsonrpc":"2.0","id":4,"method":"prompts/list"}'
prompts="$(await_response 4)"
for prompt in analisar-fatura explicar-simulacao; do
    expect "prompts/list traz $prompt" "$prompts" "\"name\":\"$prompt\""
done

send '{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"consultar_limite","arguments":{"clienteId":"CLI-001"}}}'
limite="$(await_response 5)"
expect "consultar_limite responde sem erro" "$limite" '"isError":false'
expect "consultar_limite traz o cliente pedido" "$limite" '"clienteId":"CLI-001"'

send '{"jsonrpc":"2.0","id":6,"method":"tools/call","params":{"name":"consultar_limite","arguments":{"clienteId":"CLI-999"}}}'
expect "cliente inexistente vira erro de ferramenta" "$(await_response 6)" '"isError":true'

send '{"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"simular_compra_parcelada","arguments":{"clienteId":"CLI-002","valorCentavos":120000,"parcelas":3}}}'
simulacao="$(await_response 7)"
expect "simulação responde sem erro" "$simulacao" '"isError":false'
expect "simulação se declara simulação" "$simulacao" '"natureza":"SIMULACAO"'
expect "simulação traz premissas fictícias" "$simulacao" '"ficticias":true'

send '{"jsonrpc":"2.0","id":8,"method":"resources/templates/list"}'
expect "resources/templates/list traz o resumo do cliente" "$(await_response 8)" \
    '"uriTemplate":"credit://clientes/{clienteId}/resumo"'

send '{"jsonrpc":"2.0","id":9,"method":"resources/read","params":{"uri":"credit://clientes/CLI-001/resumo"}}'
resumo="$(await_response 9)"
expect "resources/read devolve JSON" "$resumo" '"mimeType":"application/json"'
expect "resumo marcado como fictício" "$resumo" '\"ficticio\":true'

send '{"jsonrpc":"2.0","id":10,"method":"resources/read","params":{"uri":"credit://clientes/CLI-999/resumo"}}'
expect "resource inexistente vira erro -32002" "$(await_response 10)" '"code":-32002'

send '{"jsonrpc":"2.0","id":11,"method":"prompts/get","params":{"name":"analisar-fatura","arguments":{"clienteId":"CLI-001"}}}'
prompt="$(await_response 11)"
expect "prompts/get renderiza o pedido" "$prompt" 'Analise a fatura'
expect "prompt reforça aprovação humana" "$prompt" 'aprovação humana explícita'

send '{"jsonrpc":"2.0","id":12,"method":"prompts/get","params":{"name":"analisar-fatura","arguments":{}}}'
expect "prompt sem argumento obrigatório vira erro -32602" "$(await_response 12)" '"code":-32602'

echo "fumaça stdio: ok"
