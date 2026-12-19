# shared-schema

Flyway migration artifact for the shared monitoring MySQL database. Packages only `db/migration/V*.sql` into a resource JAR that `monitoring-admin` pulls onto its classpath; Spring Boot's Flyway auto-config then runs the migrations on admin startup.

Not a runnable module — no main class, no Spring context.

---

## Folder structure

```
src/main/resources/db/migration/
├── V1__core_tables.sql                 clients, projects, servers, users, roles, …
├── V2__permissions.sql                 permissions + role_permission
├── V3__rename_to_bt_prefix.sql         table prefix standardization → bt_*
├── V4__audit_timestamps.sql            created_at / updated_at columns
├── V5__token_version_and_audit.sql     JWT version cache + audit log
├── V6__multi_project_and_groups.sql    projects per client, escalation groups
├── V7__server_roles_no_creds.sql       bt_server role + agent_secret_hash; removes legacy creds columns
├── V8__notification_subscriptions.sql  per-user subscriptions for FCM fan-out
└── V9__alert_rule_server_role.sql      alert_rule.server_role (NULL = any role)
```

---

## Main tables (post-V9)

| Domain | Tables |
|---|---|
| Tenancy | `bt_client`, `bt_project`, `bt_app_module` (SFA/DMS/RNA toggles) |
| Infra | `bt_server` (role, agent_id, agent_secret_hash) |
| Identity | `bt_app_user`, `bt_role`, `bt_permission`, `bt_user_role`, `bt_user_client_access`, `bt_user_screen_access` |
| Auth | `bt_refresh_token`, `bt_token_version`, `bt_fcm_device` |
| Escalation | `bt_escalation_group`, `bt_escalation_member` |
| Channels + rules | `bt_alert_channel_config`, `bt_alert_rule` |
| Telemetry | `bt_metric_sample`, `bt_usage_stat`, `bt_alert_event`, `bt_alert_delivery` |
| Fan-out | `bt_notification_subscription` |
| Audit | `bt_audit_log` |

Table prefix is `bt_` throughout (see `V3`). The agent resolves it via `config/TableNames.java`; admin resolves it via its own prefix property.

---

## Build

```bash
./gradlew :shared-schema:build   # tests + jar
./gradlew :shared-schema:jar     # → build/libs/shared-schema-<ver>.jar
```

Jar contents are just the `db/migration/` folder — no classes.

---

## How consumers depend on it

`monitoring-admin/build.gradle`:

```gradle
runtimeOnly project(':shared-schema')
```

On admin startup, Spring Boot Flyway auto-config discovers `classpath:db/migration/` and runs any pending `V*__*.sql` against the configured datasource. Agents do **not** depend on this module — they only read config tables and write metrics/alerts; they never migrate the schema.

---

## Cheat sheet for new developers

- **Adding a column / table:** new file `V<next>__<short_description>.sql` — never edit an existing migration. Flyway refuses to re-apply or diverge on a checksum change.
- **Naming:** `V<n>__snake_case.sql`. Keep the SQL dialect MySQL-flavored.
- **Testing migrations locally:** run `./gradlew :monitoring-admin:bootRun` against an empty DB; Flyway logs each version it applies.
- **Agent reads these tables** — if you add columns the agent cares about (e.g. new `bt_alert_rule` flag), remember to update `monitoring-agent/src/main/java/com/botree/agent/configsync/ConfigSyncService.java` to select the new column.
- **Never put data-only seeds here.** Seeds belong in `docs/dml.sql` (commented examples) or in admin's `bootstrap/` runner.

## When to partition `bt_alert_event`

The alert table will dominate storage. We deliberately keep the live table unpartitioned for now (it's simpler and existing queries work fine up to the low tens of millions of rows). When volume grows, add MySQL RANGE partitioning on `created_at` with monthly partitions:

```sql
ALTER TABLE bt_alert_event
  PARTITION BY RANGE (YEAR(created_at) * 100 + MONTH(created_at)) (
    PARTITION p202601 VALUES LESS THAN (202602),
    PARTITION p202602 VALUES LESS THAN (202603),
    ...
    PARTITION pMAX    VALUES LESS THAN MAXVALUE
  );
```

**All existing queries still work** — the mobile feed (`findFeed`), search (`searchFulltext`), dashboard aggregations and retention jobs all filter on `created_at` or `id`, so MySQL does partition pruning automatically. Users who ask for "last month's alerts" or "all alerts for project X from Q3" hit only the relevant partitions.

Workflow when you adopt partitioning:
1. Add a monthly scheduled job that runs `ALTER TABLE ... REORGANIZE PARTITION pMAX INTO (p<nextMonth>, pMAX)` to pre-create next month's partition.
2. The existing `RetentionScheduler` archive-then-delete flow still works but becomes much cheaper: dropping an old partition is O(1) vs row-by-row delete. Later you can swap the DELETE for `ALTER TABLE ... DROP PARTITION`.
3. The archive table `bt_alert_event_archive` is also a natural candidate for the same monthly partitioning.

The FULLTEXT index on `(title, message)` is partition-compatible (InnoDB FULLTEXT indexes live inside each partition and MySQL merges results).
