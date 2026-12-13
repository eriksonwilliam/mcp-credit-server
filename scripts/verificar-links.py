#!/usr/bin/env python3
"""Confere os links internos de todos os .md do repositório: o arquivo ou a
pasta precisa existir e a âncora precisa bater com um título, pela mesma regra
de âncoras do GitHub. Links externos (http, https, mailto) ficam de fora.
Uso: python3 scripts/verificar-links.py [raiz]  (sai com 1 se houver link quebrado)
"""
import re
import subprocess
import sys
from pathlib import Path

RAIZ = Path(sys.argv[1] if len(sys.argv) > 1 else Path(__file__).parent.parent).resolve()
LINK = re.compile(r"(?<!!)\[[^\]]*\]\(([^)\s]+)\)")
TITULO = re.compile(r"^(#{1,6})\s+(.*?)\s*#*\s*$")
CERCA = re.compile(r"^\s*(```|~~~)")


def arquivos_markdown():
    versionados = subprocess.run(["git", "ls-files", "*.md"], cwd=RAIZ, check=True,
                                 capture_output=True, text=True).stdout.split()
    return [RAIZ / caminho for caminho in versionados]


def linhas_fora_de_codigo(texto):
    dentro = False
    for numero, linha in enumerate(texto.splitlines(), start=1):
        if CERCA.match(linha):
            dentro = not dentro
            continue
        if not dentro:
            yield numero, linha


def ancora(titulo):
    titulo = re.sub(r"`|\*\*|__", "", titulo)
    titulo = re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", titulo)
    titulo = titulo.strip().lower()
    titulo = re.sub(r"[^\w\- ]", "", titulo)
    return titulo.replace(" ", "-")


def ancoras(caminho, cache={}):
    if caminho not in cache:
        vistas, resultado = {}, set()
        for _, linha in linhas_fora_de_codigo(caminho.read_text(encoding="utf-8")):
            casamento = TITULO.match(linha)
            if casamento:
                base = ancora(casamento.group(2))
                repeticoes = vistas.get(base, 0)
                resultado.add(base if repeticoes == 0 else f"{base}-{repeticoes}")
                vistas[base] = repeticoes + 1
        cache[caminho] = resultado
    return cache[caminho]


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    quebrados = []
    for arquivo in arquivos_markdown():
        for numero, linha in linhas_fora_de_codigo(arquivo.read_text(encoding="utf-8")):
            for alvo in LINK.findall(linha):
                if re.match(r"^(https?:|mailto:)", alvo):
                    continue
                caminho, _, fragmento = alvo.partition("#")
                destino = (arquivo.parent / caminho).resolve() if caminho else arquivo
                local = f"{arquivo.relative_to(RAIZ)}:{numero}"
                if not destino.exists():
                    quebrados.append(f"{local}: {alvo} (não existe)")
                elif fragmento and destino.suffix == ".md" and fragmento not in ancoras(destino):
                    quebrados.append(f"{local}: {alvo} (âncora não encontrada)")
    for quebrado in quebrados:
        print(f"FALHA {quebrado}", file=sys.stderr)
    print(f"links internos: {'ok' if not quebrados else str(len(quebrados)) + ' quebrado(s)'}")
    return 1 if quebrados else 0


if __name__ == "__main__":
    sys.exit(main())
