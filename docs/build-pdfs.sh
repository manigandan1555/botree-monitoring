#!/usr/bin/env bash
# Convert the docs/*.md files to PDF using pandoc + mermaid-filter.
#
# One-time setup on the machine doing the build:
#   # pandoc + a LaTeX engine:
#   sudo apt install pandoc texlive-xetex texlive-fonts-recommended
#   # mermaid filter (renders ```mermaid blocks into images):
#   npm install -g @mermaid-js/mermaid-cli mermaid-filter
#
# Usage:
#   ./docs/build-pdfs.sh              # builds all 3 docs
#   ./docs/build-pdfs.sh architecture # builds a single one

set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
cd "$HERE"

DOCS=(architecture flow-diagrams tech-document)

have() { command -v "$1" >/dev/null 2>&1; }

if ! have pandoc; then
    echo "pandoc not found — install with: sudo apt install pandoc texlive-xetex" >&2
    exit 1
fi

# mermaid-filter is optional — docs still build, diagrams just won't render
FILTER_ARGS=()
if have mermaid-filter; then
    FILTER_ARGS+=(--filter mermaid-filter)
else
    echo "warning: mermaid-filter not installed — diagram code blocks will appear as text" >&2
    echo "         install with: npm install -g @mermaid-js/mermaid-cli mermaid-filter" >&2
fi

build_one() {
    local name=$1
    local src="$HERE/${name}.md"
    local out="$HERE/${name}.pdf"
    if [[ ! -f "$src" ]]; then echo "no such doc: $src" >&2; return 1; fi

    echo ">>> building $out"
    pandoc "$src" \
        --from gfm \
        --pdf-engine=xelatex \
        --toc --toc-depth=3 \
        --metadata title="$(head -1 "$src" | sed 's/^#\s*//')" \
        --metadata date="$(date +%Y-%m-%d)" \
        -V geometry:margin=1in \
        -V linkcolor:blue \
        -V fontsize=10pt \
        "${FILTER_ARGS[@]}" \
        -o "$out"
}

if [[ $# -gt 0 ]]; then
    build_one "$1"
else
    for d in "${DOCS[@]}"; do build_one "$d"; done
fi

ls -lh "$HERE"/*.pdf 2>/dev/null || true
