#!/usr/bin/env bash
# Escreve em Markdown os totais de cobertura do relatório CSV do JaCoCo.
# Uso: scripts/resumo-cobertura.sh [target/site/jacoco/jacoco.csv]
set -euo pipefail

csv="${1:-target/site/jacoco/jacoco.csv}"
awk -F, 'NR > 1 { lm += $8; lc += $9; bm += $6; bc += $7 }
END {
    printf "| Contador | Cobertos | Total | %% |\n| --- | --- | --- | --- |\n"
    printf "| Linhas | %d | %d | %.2f |\n", lc, lc + lm, (lc + lm) ? 100 * lc / (lc + lm) : 100
    printf "| Branches | %d | %d | %.2f |\n", bc, bc + bm, (bc + bm) ? 100 * bc / (bc + bm) : 100
}' "$csv"
