#!/usr/bin/env bash
# Monta em target/release/ o que a release publica: o jar, o SHA256SUMS, as
# notas tiradas da seção da versão no CHANGELOG.md e o título (v1.0 para
# 1.0.0, v1.2.3 para 1.2.3). Uso: scripts/preparar-release.sh <versão>
set -euo pipefail

versao="${1:?informe a versão, por exemplo 1.0.0}"
jar="target/mcp-credit-server-$versao.jar"
saida="target/release"
[[ -f "$jar" ]] || { echo "FALHA: $jar não existe; rode o verify antes" >&2; exit 1; }

mkdir -p "$saida"
cp "$jar" "$saida/"
(cd "$saida" && sha256sum "mcp-credit-server-$versao.jar" > SHA256SUMS)

awk -v cabecalho="## [$versao]" '
    index($0, cabecalho) == 1 { dentro = 1; next }
    dentro && /^## \[/ { exit }
    dentro && /^\[[0-9.]+\]: / { next }
    dentro { print }
' CHANGELOG.md > "$saida/notas.md"
[[ -s "$saida/notas.md" ]] || { echo "FALHA: CHANGELOG.md sem a seção ## [$versao]" >&2; exit 1; }

echo "v${versao%.0}" > "$saida/titulo.txt"
echo "release $versao: $(cat "$saida/titulo.txt"), $(cut -d' ' -f1 "$saida/SHA256SUMS")"
