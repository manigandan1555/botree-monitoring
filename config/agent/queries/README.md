# Agent queries

Loaded by `com.botree.agent.query.QueryService` at startup. Runs against the
client's **SFA / DMS / RNA** databases (whichever datasources the agent has
wired locally). Never against the admin DB.

- `queries.xml` — base, applies to every client.
- `overrides/<company-code>/*.xml` — per-company overrides. Any `<name>` here
  replaces the base entry for that company; new names are added.

The company code is resolved from `agent.client-code` (lower-cased). See
`../../README.md` for the full override story.

**Don't put admin/reporting queries here** — they belong in
`config/admin/queries/`.
