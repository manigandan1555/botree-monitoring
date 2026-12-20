# Monitoring Platform — Technical Document

Central reference for engineers working on or operating this platform. Pair
with:

- Visual overview → [`architecture.md`](architecture.md)
- Runtime sequences → [`flow-diagrams.md`](flow-diagrams.md)
- Schema → [`ddl.sql`](ddl.sql) · Seeds → [`dml.sql`](dml.sql) · Sample tenant → [`sample-data-haleon.sql`](sample-data-haleon.sql)
- Ops / install → [`../deploy/README.md`](../deploy/README.md)

---

## 1. Purpose

A centralised monitoring + notification platform that can be deployed per
client server (as a lightweight agent) and aggregated into a single admin
service. It watches client DB slowness/locks, SFA/DMS/RNA-specific
job/procedure failures, usage, and server heartbeat; then notifies responsible
people over Teams / Email / FCM / WhatsApp with per-user filtering and
multi-level escalation.

## 2. Stack

| Concern | Choice |
|---|---|
| Language / build | Java 17, Gradle (multi-module) |
| Framework | Spring Boot 3.3.9 |
| DB | MySQL 8 (shared `bt_*` schema), Flyway migrations |
| Auth | JWT (15m access) + refresh (14d) + per-user `token_version` revoke |
| Security | Spring Security, BCrypt, Bucket4j (login rate limit), per-permission `@PreAuthorize` |
| Notifications | Office365 Teams webhooks, SMTP (jakarta.mail), FCM (Firebase Admin SDK), Twilio WhatsApp |
| Metrics | Micrometer + Prometheus registry on admin |
| API docs | springdoc-openapi |
| Testing | Spring Boot Test + Testcontainers MySQL |
| Deploy | plain **systemd** units, shell installers — no containers |

## 3. Module layout

```
Monitoring/
├── settings.gradle                multi-module root
├── build.gradle                    shared Java 17 toolchain
├── monitoring-common/              shared enums + XML query loader
├── shared-schema/                  Flyway migrations V1..V8 (consumed by admin)
├── monitoring-agent/               per-host Spring Boot process
├── monitoring-admin/               central Spring Boot process
├── config/                         GLOBAL externalised config
│   ├── admin/queries/
│   │   ├── queries.xml             base admin reports
│   │   └── overrides/h001/...      per-company overrides (folder-per-company)
│   └── agent/queries/
│       ├── queries.xml             base agent probe SQL
│       └── overrides/h001/...
├── deploy/
│   ├── systemd/                    .service unit templates
│   ├── env/*.env.sample            env-file templates (/etc/botree/*)
│   └── scripts/                    build / install / service / rotate
└── docs/
    ├── architecture.md
    ├── flow-diagrams.md
    ├── tech-document.md            (this file)
    ├── ddl.sql
    ├── dml.sql
    ├── sample-data-haleon.sql
    └── build-pdfs.sh
```

## 4. Services, roles, responsibilities

### 4.1 `monitoring-agent`
- One process per client server. `agent.server-role` says what the host IS
  (`DB_MASTER`, `SFA_DB`, `DMS_APP`, `INTEGRATION`, …).
- Owns **local** target-DB credentials (`sfa.datasource`, `dms.datasource`,
  `rna.datasource`) via its env file. Admin never sees them.
- Pulls channel configs + alert rules from admin DB every 60s.
- Sends **Teams / Email / WhatsApp** locally using admin-held configs.
- POSTs every alert to admin for persistence / dedup / fan-out / FCM /
  escalation. Direct-DB write is a fallback only.
- Writes metrics + usage either via ingest HTTP (`AdminIngestClient`) or
  directly to the shared DB (legacy path).

### 4.2 `monitoring-admin`
- One instance per environment. Central, holds shared `bt_*` database.
- Owns FCM device tokens; sends FCM (never Teams/Email).
- Deduplicates + correlates alerts (`AlertEventService.accept`).
- Fan-out to per-user subscriptions (`NotificationFanOut`).
- Escalation ladder (`EscalationScheduler`, every 60s).
- REST API for mobile/admin console (JWT + per-permission).
- Flyway runs V1..V8 on startup.

### 4.3 `monitoring-common`
- `ModuleType`, `AlertType`, `AlertCategories` enums/constants.
- `QueriesDTO`, `QueryDTO` JAXB models.
- `XmlQueryLoader.load(folder, clientCode)` — shared loader with
  `overrides/<code>/` resolution.

### 4.4 `shared-schema`
- JAR of Flyway SQL under `db/migration/V*.sql`. Admin's Flyway reads these.

## 5. Security

### 5.1 Chain
```
LoginRateLimitFilter → AgentKeyFilter → JwtAuthFilter → SecurityConfig(authorizeHttpRequests)
```

- **LoginRateLimitFilter** — per-IP Bucket4j; 5/min default (`security.login.rate-per-minute`).
- **AgentKeyFilter** — path-matched (`security.agent-paths: /api/internal/**`).
  Verifies `X-Agent-Key` against `bt_server.agent_secret_hash` (bcrypt) for the
  corresponding `X-Agent-Id`. Also accepts a global `security.agent-key` as a
  bootstrap fallback. Assigns `ROLE_AGENT`.
- **JwtAuthFilter** — parses `Bearer <jwt>`, reads `tv` claim, compares with
  `TokenVersionCache.current(userId)` (30s TTL). Populates `ROLE_<code>` and
  `PERM_<code>` authorities on the SecurityContext.
- **SecurityConfig** — deny-by-default; explicit allowlist in
  `security.public-paths` (login, refresh, health, prometheus, swagger,
  `/api/webhooks/**`).

### 5.2 Permissions (not roles) gate endpoints

```java
@PreAuthorize("@perm.has('CLIENT_MANAGE')")
```

- `@perm` is `PermissionEvaluatorBean`. Reads `PERM_*` authorities — no DB
  lookup per request.
- Role → permission mapping lives in `bt_role_permission`, editable at
  runtime via `/api/roles/{id}/permissions`.
- Adding a new feature permission = one row in `bt_permission` + one in
  `bt_role_permission` + `@PreAuthorize("@perm.has('NEW_CODE')")` in the
  controller. Zero config/code change for existing roles.

### 5.3 Instant revoke
- Bump `bt_app_user.token_version`; `TokenVersionCache` evicts within 30s;
  outstanding JWTs 401 on next request.

### 5.4 Encryption at rest
- `CryptoService` (Spring `TextEncryptor.delux`) available for field-level
  encryption. Master key from env (`CRYPTO_MASTER_KEY` + `CRYPTO_SALT`).
- Currently unused for client-DB credentials because admin **doesn't hold
  them** — agent owns them locally. CryptoService stays for future secrets.

## 6. Data scope

`AccessScopeService.currentScope()` returns:
```java
{
  userId, roles,
  seeAllClients,
  canViewDetailedAlerts,
  clientIds   : List<Long>,
  projectIds  : List<Long>
}
```

Resolution (per user, bottom-up):

1. Role with `see_all_clients=1` → all clients + all projects.
2. Else gather from `bt_user_client_access` (blanket) and
   `bt_user_project_access` (specific). Projects may cross clients without a
   blanket client row — the owner client is auto-added.

`filterScope(scope, clientId?, projectId?)` safely narrows. Rules:

| `clientId` | `projectId` | Returned |
|---|---|---|
| null | null | full scope |
| X | null | client X + its accessible projects |
| null | Y | project Y + its owner client |
| X | Y | validates Y belongs to X; mismatch → empty |

Unknown ids collapse to empty — filters can **never widen** access.

## 7. Server roles

A project owns many servers. Each server has a `server_role` from
`bt_server_role`:

```
DB_MASTER, DB_SLAVE, SFA_DB, DMS_DB, RNA_DB,
APP, SFA_APP, DMS_APP, RNA_APP, INTEGRATION, OTHER
```

- Carried verbatim on every `AlertEvent` (`server_role`, `server_name`).
- Alert title is rendered as `<original> [<role> @ <host>]` so FCM / Teams
  / email messages are immediately actionable.
- Agents self-declare via `SERVER_ROLE` + `MODULE_TYPE` env vars;
  `ServerRegistrar` upserts on bootstrap (COALESCE — never overwrites an
  operator-set value).

## 8. Alert lifecycle

```
Monitor detects → AlertDispatcher (agent)
   ├─ local Teams/Email/WhatsApp
   └─ POST admin ingest
         → AlertEventService.accept
              ├─ dedup (status=OPEN & dedup_key= inside window)
              ├─ correlation (recovery event resolves prior OPEN)
              ├─ persist bt_alert_event
              └─ @Async NotificationFanOut.send → FCM to matching subs

EscalationScheduler (every 60s)
   → for each OPEN alert:
       find next level whose delay elapsed
       expand user groups
       skip quiet-hour members
       FCM to all members at that level
       record bt_alert_delivery with escalation_level
```

### 8.1 Dedup
`dedup_key = <clientId>|<module>|<serverRole>|<category>`. Any OPEN alert
with the same key inside `alerts.dedup-window-minutes` (default 15) is
returned instead of a new row.

### 8.2 Correlation + auto-resolve
An incoming event with `alertType=INFO`, non-null `correlation_key`, and
title containing "recovered" closes every OPEN alert with the same
`correlation_key`.

### 8.3 Idempotency
Every delivery row has a UUID `idempotency_key` so retries don't double-send.

## 9. Notifications — the four channels

| Channel | Who sends | Config source |
|---|---|---|
| TEAMS | **agent** (`TeamsChannel`) | `bt_alert_channel_config.config_json.webhookUrl` |
| EMAIL | **agent** (`EmailChannel`) | `bt_alert_channel_config.config_json.smtp.*` + `from/to/cc` |
| WHATSAPP | **agent** (`WhatsAppChannel`) | `bt_alert_channel_config.config_json.{accountSid,authToken,from,to[]}` |
| FCM | **admin** (`FcmService`) | `bt_fcm_device` tokens + firebase-service-account.json |

Agents pull all three agent-side configs from admin every 60s — secrets rotate
centrally.

## 10. Per-user notification subscriptions

Ad-hoc fan-out, independent from the escalation ladder. Any employee can have
N `bt_notification_subscription` rows; each is a filter over the alert:

```
user_id   client_id  project_id  server_id  server_role  module_type  category  alert_type  channels
NULL on any filter column = wildcard.
```

Examples:

| Who | Row |
|---|---|
| VP | `alert_type=CRITICAL` (everything critical) |
| DBA | `server_role=DB_MASTER, category=DB_LOCK` |
| Dev | `project_id=42, server_role=SFA_APP` + quiet hours 22:00–06:00 |
| Oncall | `server_id=19` (everything on one box) |

Only `TECH_HEAD`, `PROJECT_HEAD`, `ADMIN` (perm `SUBSCRIPTION_MANAGE`) can
create/edit for anyone. Every employee sees + toggles their own via
`/api/subscriptions/mine`.

Delivery: admin sends FCM only; Teams/Email already happen at the agent based
on `alert_rule.channels`. If a sub asks for Teams/Email they're ignored
(the rule's channels cover that).

## 11. REST API — key endpoints

### 11.1 Public (no token)
- `POST /api/auth/login` — `{username, password}` → access + refresh tokens
- `POST /api/auth/refresh` — `{refreshToken}` → new pair
- `POST /api/auth/logout` — `{refreshToken}` → revokes
- `POST /api/webhooks/{clientCode}` — HMAC-signed third-party alerts
- `GET /actuator/health`, `/actuator/info`, `/actuator/prometheus`

### 11.2 Agent-only (X-Agent-Id + X-Agent-Key)
- `POST /api/internal/ingest/metrics` — batch of metrics
- `POST /api/internal/ingest/usage` — batch of usage windows
- `POST /api/internal/ingest/alerts` — single alert (dedup + fan-out + FCM happens here)
- `POST /api/internal/ingest/heartbeat?agentId=` — liveness
- `POST /api/internal/fcm/dispatch` — legacy FCM relay (now internal only)

### 11.3 Authenticated (JWT + permission)

| Area | Endpoints |
|---|---|
| Me / Bootstrap | `GET /api/me`, `GET /api/bootstrap` |
| Clients | `GET/POST/PUT/DELETE /api/clients` (`CLIENT_MANAGE`) |
| Projects | `GET /api/projects[?clientId=]`, `GET /api/projects/by-client`, `POST/PUT /api/projects`, `.../modules` |
| Servers | `GET /api/servers[?projectId=&role=]`, `GET /api/servers/by-role`, `POST/PUT /api/servers`, `POST /api/servers/{id}/agent-secret` |
| Users | `GET /api/users`, `POST /api/users`, `PUT .../client-access`, `PUT .../project-access`, `PUT .../screen-access` |
| Roles | `GET /api/roles`, `GET /api/roles/permissions`, `POST/PUT /api/roles`, `PUT /api/roles/{id}/permissions` |
| Screens | `GET /api/screens`, `POST /api/screens` |
| Escalations | `GET/POST /api/escalations/groups`, `.../members`, `DELETE /api/escalations/members/{id}` |
| User groups | `GET/POST/DELETE /api/user-groups`, `GET/PUT .../members` |
| Alert config | `GET/POST /api/alert-config/channels`, `.../rules` |
| Alerts | `GET /api/alerts[?clientId=&projectId=]`, `GET /api/alerts/summary`, `POST /api/alerts/{id}/ack`, `POST /api/alerts/{id}/resolve` |
| Metrics | `GET /api/metrics?clientId=&projectId=&from=&to=` |
| Subscriptions | `GET /api/subscriptions[?userId=]`, `GET /api/subscriptions/mine`, `POST /api/subscriptions`, `POST /api/subscriptions/bulk`, `PUT /{id}`, `DELETE /{id}`, `PUT /mine/{id}/toggle` |
| FCM | `POST /api/fcm/register`, `DELETE /api/fcm/register` |
| Audit | `GET /api/audit-log`, `GET /api/audit-log/user/{id}` |
| Agent health | `GET /api/health/agents` (traffic-light by heartbeat age) |

Full OpenAPI at `/swagger-ui.html` once admin is running.

## 12. Query files (admin vs agent)

Admin and agent each have their own queries directory. Overrides are
**folders per company** (not file-name suffixes):

```
config/<service>/queries/
├── queries.xml                       base
├── <any-other>.xml                   also base, concatenated
└── overrides/
    ├── h001/                         company code (lower-case)
    │   ├── queries.xml
    │   └── extras.xml
    └── zydus/
        └── queries.xml
```

Resolution:
1. Load every `*.xml` in the base folder (skip `overrides/`).
2. If `agent.client-code` / `admin.default-client-code` is non-blank, load
   every `*.xml` inside `overrides/<code>/`. Each `<query><name>` replaces
   the base entry of the same name; new names are additive.

Loader: `com.botree.common.query.XmlQueryLoader`. Consumers:
`com.botree.agent.query.QueryService` (agent) and
`com.botree.admin.query.AdminQueryService` (admin).

## 13. Flyway migrations

| Version | Scope |
|---|---|
| V1 | Core 16 tables (clients, projects, servers, users, roles, …) |
| V2 | Permissions catalogue + role bundles |
| V3 | Guarded rename of legacy un-prefixed tables → `bt_*` |
| V4 | Audit `created_at` / `updated_at` columns on config tables |
| V5 | `token_version`, `agent_secret_hash`, dedup/correlation keys, idempotency, rule versioning, quiet hours, screen catalogue, per-client roles |
| V6 | `bt_user_project_access`, `bt_user_group`, `bt_user_group_member`, `bt_escalation_member.user_group_id` |
| V7 | Drop DB creds from `bt_app_module`; add `server_role` + `module_type` to `bt_server`; `bt_server_role` catalogue; `server_role` + `server_name` on `bt_alert_event` |
| V8 | `bt_notification_subscription`, `PROJECT_HEAD` role, `SUBSCRIPTION_*` permissions |

All migrations are idempotent where possible (V3 + V4 use guarded stored
procedures) — safe to re-apply.

## 14. Config reference (admin)

Location: `config/admin/application.yml` (externalised — loaded via
`spring.config.location` locally and
`spring.config.additional-location=file:/etc/botree/monitoring-admin/` in
prod). Every value has an env-var override.

| Property | Env | Default |
|---|---|---|
| `server.port` | `ADMIN_PORT` | 8081 |
| `spring.datasource.url` | `DB_HOST`, `DB_NAME` | `jdbc:mysql://localhost:3306/monitoring` |
| `security.jwt.secret` | `JWT_SECRET` | *must override* |
| `security.jwt.access-ttl-seconds` | `JWT_ACCESS_TTL` | 900 |
| `security.jwt.refresh-ttl-seconds` | `JWT_REFRESH_TTL` | 1209600 |
| `security.agent-key` | `AGENT_KEY` | *must override (bootstrap)* |
| `security.public-paths` | — | login, refresh, health, prometheus, swagger, webhooks |
| `security.cors.allowed-origins` | — | localhost + yourdomain.com |
| `security.login.rate-per-minute` | `LOGIN_RATE_PER_MIN` | 5 |
| `security.bootstrap.admin.*` | `SEED_ADMIN*` | enabled on first boot |
| `crypto.master-key` | `CRYPTO_MASTER_KEY` | *must override* |
| `crypto.salt` | `CRYPTO_SALT` | *must override* |
| `alerts.dedup-window-minutes` | — | 15 |
| `retention.*` | — | 30d metrics, 90d usage, 180d alerts, 365d audit |
| `escalation.scheduler.interval-ms` | — | 60000 |
| `health.agent.warn-minutes` / `down-minutes` | — | 3 / 10 |
| `admin.query.location` | `ADMIN_QUERY_LOCATION` | `config/admin/queries` |
| `admin.default-client-code` | `ADMIN_DEFAULT_CLIENT` | blank |
| `fcm.credentials-path` | `FCM_CREDENTIALS_PATH` | classpath |
| `webhook.secret` | `WEBHOOK_SECRET` | blank (webhooks rejected if unset) |
| `app.i18n.basename` | `APP_I18N_BASENAME` | `classpath:i18n/messages` (prod points at `file:/etc/botree/monitoring-admin/i18n/messages`) |

## 15. Config reference (agent)

Location: `monitoring-agent/src/main/resources/application-agent.yml`.

| Property | Env | Example |
|---|---|---|
| `agent.agent-id` | `AGENT_ID` | `h001-sfa-db-01` |
| `agent.client-code` | `CLIENT_CODE` | `H001` |
| `agent.project-code` | `PROJECT_CODE` | `H001_SFA` |
| `agent.server-role` | `SERVER_ROLE` | `SFA_DB` |
| `agent.module-type` | `MODULE_TYPE` | `SFA` |
| `agent.hostname` | `HOSTNAME` | `h001-sfa-db-01.haleon.local` |
| `agent.query.location` | `AGENT_QUERY_LOCATION` | `config/agent/queries` |
| `monitoring.datasource.url` | `MON_DB_HOST` | shared monitoring DB |
| `admin.base-url` | `ADMIN_BASE_URL` | `https://admin.monitoring.internal` |
| `admin.agent-key` | `ADMIN_AGENT_KEY` | per-agent secret (rotate via admin) |
| `sfa.datasource.*` | `SFA_DB_*` | local, agent-owned |
| `dms.datasource.*` | `DMS_DB_*` | local, agent-owned |
| `rna.datasource.*` | `RNA_DB_*` | local, agent-owned |
| `dispatcher.default-channels` | — | `[EMAIL, TEAMS]` (fallback when rule has no channels) |
| `monitor.{db.health,sfa,dms,rna}.interval-ms` | — | 60000 / 120000 |

## 16. Deployment reference

See [`../deploy/README.md`](../deploy/README.md) — summarised:

- **Admin**: `./deploy/scripts/install-admin.sh` installs
  `/opt/botree/monitoring-admin/monitoring-admin.jar`,
  `/etc/botree/monitoring-admin.env`,
  `monitoring-admin.service`. `systemctl enable --now monitoring-admin`.
- **Agent** (per host, per client): `./deploy/scripts/install-agent.sh h001`.
  Uses the templated unit `monitoring-agent@h001.service`. Spring profile
  auto-becomes `agent,client-h001`.
- **Rotate agent key**: `./deploy/scripts/rotate-agent-key.sh h001 <server_id>`
  (calls admin API, updates env, restarts unit).
- **Service wrapper**: `./deploy/scripts/service.sh {admin|agent <i>} {start|stop|restart|status|logs}`.

## 17. Observability

- `/actuator/health` on both services (systemd probe + LB).
- `/actuator/prometheus` on admin — scrape with your Prometheus.
- Agent heartbeat age surfaced via `GET /api/health/agents`
  (`UP` < 3m, `WARN` < 10m, `DOWN` beyond).
- `bt_audit_log` for every state-change via `@Audited`.
- Journalctl logs under the systemd units + file logs under
  `/var/log/botree/`.

## 18. Testing

- `monitoring-admin/src/test/java/.../AdminSmokeIT.java` spins a Testcontainers
  MySQL, lets Flyway run, boots admin, hits `/actuator/health` + a protected
  endpoint. Run with `./gradlew :monitoring-admin:test`.
- No agent tests yet; recommended first addition: Testcontainers MySQL +
  an embedded agent that pulls config, probes a mocked DB, and asserts a
  `bt_alert_event` row appears.

## 19. Known limitations / flags

1. Only FCM is actually sent from admin's fan-out. Teams/Email there would
   require the agent-side channel beans to live in admin too (or a port).
2. `PROJECT_HEAD` has `SUBSCRIPTION_MANAGE` globally; not yet scoped to
   "only my projects" — easy add via `scope.filterScope(...)` in the write
   endpoints.
3. Server-to-many-projects is **not** modelled; one `bt_server` = one project.
   Add a `bt_server_project` join if a single host monitors multiple projects.
4. WhatsApp uses `Twilio.init()` (process-global). Safe for one-client-per-agent
   deployments; otherwise one client's creds win.
5. Email send is synchronous on the monitor thread. Wrap in `@Async` if SMTP
   latency bites.
6. No unit tests beyond the smoke IT.

## 20. Glossary

| Term | Meaning |
|---|---|
| client | A customer we monitor (e.g. Haleon, code `H001`). `bt_client`. |
| project | A deployment within a client (e.g. `H001_SFA`). `bt_project`. |
| module | SFA / DMS / RNA — a functional sub-system. Toggled per project in `bt_app_module`. |
| server | A host running a monitoring agent. `bt_server`. Has a role (`SFA_DB`, …). |
| escalation group | Ordered list of people to notify over time. Different from… |
| user group | A notify-all bucket (e.g. "DBAs") that an escalation level can reference. |
| subscription | A per-user filter (`bt_notification_subscription`) that fans an alert out immediately — no ladder. |
| scope | Resolved `(clientIds, projectIds)` a caller can see. Permission-free data gate. |
| permission | Feature code (`CLIENT_MANAGE`, `ALERT_ACK`, …). Endpoints gate on these; roles are bundles. |
