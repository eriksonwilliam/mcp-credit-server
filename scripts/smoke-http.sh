#!/usr/bin/env bash
# Fumaça do transporte HTTP com a contenção ligada: sobe o jar com um token
# gerado na hora e limites baixos, confere a readiness sem token, que sem token
# nada passa no MCP (401), que com token o handshake responde (200), que
# ferramenta de escrita não existe e que a rajada acima do limite recebe 429. Uso: scripts/smoke-http.sh [caminho-do-jar]
set -euo pipefail

jar="${1:-$(ls target/mcp-credit-server-*.jar | grep -v '\.original$' | head -n 1)}"
porta="${SMOKE_HTTP_PORT:-18080}"
rajada=5
url="http://127.0.0.1:$porta/mcp"
log="$(mktemp)"
token="$(openssl rand -hex 32)"

MCP_CREDIT_HTTP_TOKENS="smoke=$token" java -jar "$jar" --server.port="$porta" \
    --mcp-credit.limites.requisicoes-por-minuto=1 --mcp-credit.limites.rajada="$rajada" >"$log" 2>&1 &
servidor=$!
trap 'kill "$servidor" 2>/dev/null || true; rm -f "$log"' EXIT

for _ in $(seq 1 60); do
    grep -q "Started McpCreditServerApplication" "$log" && break
    kill -0 "$servidor" 2>/dev/null || { cat "$log" >&2; echo "FALHA: o servidor não subiu" >&2; exit 1; }
    sleep 1
done

initialize='{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-11-25","capabilities":{},"clientInfo":{"name":"smoke-http","version":"0.0.0"}}}'

# post <arquivo-de-cabeçalhos> <corpo> [cabeçalho extra...]: imprime o status.
post() {
    local cabecalhos="$1" corpo="$2"
    shift 2
    curl -s -o /dev/null -D "$cabecalhos" -w '%{http_code}' -X POST "$url" \
        -H 'Content-Type: application/json' -H 'Accept: application/json, text/event-stream' "$@" \
        --data-binary "$corpo"
}

expect() {
    local description="$1" obtido="$2" esperado="$3"
    if [[ "$obtido" == "$esperado" ]]; then
        echo "ok   $description"
    else
        echo "FALHA $description: esperado $esperado, veio $obtido" >&2
        exit 1
    fi
}

prontidao="$(curl -s -w ' %{http_code}' "http://127.0.0.1:$porta/actuator/health/readiness")"
expect "readiness sem token: UP" "$prontidao" '{"status":"UP"} 200'
expect "métricas do actuator não expostas: 404" \
    "$(curl -s -o /dev/null -w '%{http_code}' "http://127.0.0.1:$porta/actuator/metrics")" 404

cabecalhos="$(mktemp)"
expect "sem token: 401" "$(post "$cabecalhos" "$initialize")" 401
grep -qi '^WWW-Authenticate: Bearer' "$cabecalhos" || { echo "FALHA: 401 sem WWW-Authenticate" >&2; exit 1; }
echo "ok   401 traz WWW-Authenticate: Bearer"
expect "token errado: 401" "$(post "$cabecalhos" "$initialize" -H "Authorization: Bearer $(openssl rand -hex 32)")" 401

expect "com token: 200" "$(post "$cabecalhos" "$initialize" -H "Authorization: Bearer $token")" 200
sessao="$(grep -i '^Mcp-Session-Id:' "$cabecalhos" | cut -d' ' -f2 | tr -d '\r')"

escrita="$(curl -s -X POST "$url" -H 'Content-Type: application/json' -H 'Accept: application/json, text/event-stream' \
    -H "Authorization: Bearer $token" -H "Mcp-Session-Id: $sessao" -H 'MCP-Protocol-Version: 2025-11-25' \
    --data-binary '{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"pagar_fatura","arguments":{"clienteId":"CLI-002"}}}')"
[[ "$escrita" == *'"code":-32602'* ]] && echo "ok   pagar_fatura não existe (-32602)" \
    || { echo "FALHA pagar_fatura: $escrita" >&2; exit 1; }

# Duas fichas já foram gastas; a rajada termina antes do laço acabar.
status=200
for _ in $(seq 1 "$rajada"); do
    status="$(post "$cabecalhos" "$initialize" -H "Authorization: Bearer $token")"
    [[ "$status" == 429 ]] && break
done
expect "rajada acima do limite: 429" "$status" 429
grep -qi '^Retry-After: [0-9]' "$cabecalhos" || { echo "FALHA: 429 sem Retry-After" >&2; exit 1; }
echo "ok   429 traz Retry-After"

grep -q '"resultado":"FERRAMENTA_INEXISTENTE"' "$log" && echo "ok   auditoria registrou a ferramenta inexistente" \
    || { echo "FALHA: auditoria sem FERRAMENTA_INEXISTENTE" >&2; exit 1; }
if grep -q "$token" "$log"; then
    echo "FALHA: o token apareceu no log" >&2
    exit 1
fi
echo "ok   o token não aparece no log"
rm -f "$cabecalhos"
