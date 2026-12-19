# docs/

Reference documentation for the Monitoring Platform.

## Reading order

1. [`architecture.md`](architecture.md) — topology, module layout, component
   diagrams, ER overview, notification routing.
2. [`flow-diagrams.md`](flow-diagrams.md) — 12 runtime sequences
   (bootstrap, alert-fire, login, escalation, subscription fan-out, …).
3. [`tech-document.md`](tech-document.md) — consolidated reference: stack,
   services, security model, data scope, API catalogue, config reference,
   Flyway history, limitations.

## Schema + data

- [`ddl.sql`](ddl.sql) — final state DDL (all 26 `bt_*` tables). Mirrors
  `shared-schema/src/main/resources/db/migration/V1..V8.sql`.
- [`dml.sql`](dml.sql) — seed data: 8 roles, 23 permissions, role→perm
  bundles, 12 screens, 11 server roles, bootstrap `admin` user.
- [`sample-data-haleon.sql`](sample-data-haleon.sql) — complete example
  tenant (Haleon / H001): 2 projects, 7 servers, 6 employees, user groups,
  3-level escalation ladder, 2 alert rules, 4 subscriptions, metrics,
  usage, one OPEN critical alert + deliveries.

## Generating PDFs

Both `architecture.md` and `flow-diagrams.md` use Mermaid diagrams
rendered inline on GitHub / VS Code / IntelliJ. For PDF export:

```bash
# one-time setup
sudo apt install pandoc texlive-xetex texlive-fonts-recommended
npm install -g @mermaid-js/mermaid-cli mermaid-filter

# build all three PDFs
./docs/build-pdfs.sh

# or just one
./docs/build-pdfs.sh tech-document
```

Output lands next to the MD files as `docs/architecture.pdf`,
`docs/flow-diagrams.pdf`, `docs/tech-document.pdf`.

Without `mermaid-filter` installed the script still runs but diagrams
appear as raw Mermaid code — install it for proper rendering.

## Quick visual overview

Open [`presentation.html`](presentation.html) in any browser — single
self-contained page with embedded Mermaid diagrams. Best way to orient
someone new to the project in ~10 minutes.

## File map

```
docs/
├── README.md                 this index
├── presentation.html         ★ project overview — open in a browser
├── architecture.md           ★ start here (markdown)
├── flow-diagrams.md          ★ runtime sequences
├── tech-document.md          ★ full reference
├── ddl.sql
├── dml.sql
├── sample-data-haleon.sql
└── build-pdfs.sh             pandoc wrapper
```

## See also

- [`../deploy/README.md`](../deploy/README.md) — operations, systemd units,
  install / rotate scripts, env-file templates.
- [`../config/README.md`](../config/README.md) — query override layout
  (folder-per-company convention).
- [`../README.md`](../README.md) — top-level project overview.
