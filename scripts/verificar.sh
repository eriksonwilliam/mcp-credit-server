#!/usr/bin/env bash
# Reproduz do zero o que a CI roda: build limpo, testes com o gate de cobertura
# de 100% (linha e branch), empacotamento e as fumaças stdio e HTTP sobre o jar.
# Requisitos: JDK 25 em JAVA_HOME, bash, curl e openssl. Uso: scripts/verificar.sh
set -euo pipefail
cd "$(dirname "$0")/.."

./mvnw -B -ntp clean verify
scripts/smoke-stdio.sh
scripts/smoke-http.sh
echo "verificação completa: ok"
