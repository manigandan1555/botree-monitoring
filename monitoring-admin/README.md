# monitoring-admin

Central REST API + mobile backend for the monitoring platform. One instance per environment. Runs on the central host alongside the shared monitoring MySQL. Holds config, metrics, alerts, users, FCM devices, escalations — **never** holds client-DB credentials.

---

## Folder structure

```
src/main/java/com/botree/admin/
├── AdminApplication.java        @SpringBootApplication (+ @EnableAsync, @EnableScheduling)
├── controller/                  22 REST controllers (auth / clients / projects / users / alerts / metrics / fcm / internal)
├── entity/                      ~25 JPA entities mapping bt_* tables
├── repository/                  Spring Data JPA repos
├── service/                     business logic — AuthService, AccessScopeService, AlertRuleService, FcmService, ...
├── security/                    SecurityConfig, JwtService, JwtAuthFilter, AgentKeyFilter, LoginRateLimitFilter, @PreAuthorize permission helpers
├── config/                      CORS, OpenAPI/Swagger, i18n, security properties
├── bootstrap/                   SeedAdminRunner — creates the first ADMIN user on empty DB
├── audit/                       @Audited aspect → writes bt_audit_log rows
├── query/                       AdminQueryService — loads XML from config/admin/queries/
├── notify/                      subscription fan-out + channel dispatch for incoming alerts
├── escalation/                  @Scheduled escalation ladder walker
├── retention/                   @Scheduled purge of old metrics / events
├── fcm/                         Firebase Admin SDK init + FcmService
└── crypto/                      field-level encryption (agent secrets, SMTP passwords, …)
```

```
src/main/resources/              (empty — all config is externalised)
```

Runtime config lives outside the module so ops can edit without a rebuild:

```
config/admin/
├── application.yml              server port, datasource, JWT, agent-key, FCM, crypto, rate limits
├── application-local.yml        per-dev overrides (DB_URL, SEED_ADMIN_PASS, …)
├── i18n/
│   ├── messages.properties
│   └── messages_hi.properties
└── queries/                     XML queries + per-company overrides
```

Spring is pointed at this folder via run-config VM args (local) or
`JAVA_OPTS` (prod) — see `.run/Admin (local).run.xml` and
`deploy/env/monitoring-admin.env.sample`.

---

## Public endpoints (grouped)

| Group | Base path | Notes |
|---|---|---|
| Auth | `/api/auth/{login,refresh,logout}` | JWT 15m access + 14d refresh |
| Clients | `/api/clients` | CRUD, role-scoped |
| Projects | `/api/projects` | CRUD, grouped-by-client view |
| Users | `/api/users` | CRUD, client/project/screen access assignment |
| Escalations | `/api/escalations/{groups,members}` | ladder config |
| Alert config | `/api/alert-config/{channels,rules}` | channels (SMTP, Teams, Twilio, FCM); rules per module+category+server-role |
| Alerts | `/api/alerts`, `/api/alerts/summary`, `/api/alerts/{id}/ack|resolve` | full + summary views |
| Metrics | `/api/metrics?clientId=&from=&to=` | time-range query |
| FCM | `/api/fcm/register` | mobile device registration |
| Internal | `/api/internal/ingest/{alerts,metrics,usage,heartbeat}`, `/api/internal/fcm/dispatch` | agent-only — X-Agent-Id + X-Agent-Key gated |

Swagger UI: `http://localhost:8081/swagger-ui.html`.

---

## Security model

| Boundary | Mechanism |
|---|---|
| Mobile + admin UI | JWT (`Authorization: Bearer <access>`) + refresh tokens with version-cache revocation |
| Agents | `X-Agent-Id` + `X-Agent-Key` header validated by `AgentKeyFilter` — matches `bt_server.agent_secret_hash` (bcrypted); legacy single `AGENT_KEY` env fallback |
| Roles | `TECH_HEAD` / `ARCHITECT` / `VP` / `ADMIN` → all clients + detailed alerts; `DEV` / `MANAGER` → assigned clients; `VIEWER` → summary-only |
| Login brute-force | `LoginRateLimitFilter` (Bucket4j) — default 5 attempts / minute |
| Audit | `@Audited` aspect writes USER_MANAGE / CLIENT_WRITE / AGENT_SECRET_ROTATE / … to `bt_audit_log` |
| Field encryption | `crypto/` — `CRYPTO_MASTER_KEY` + `CRYPTO_SALT` used for sensitive config_json fields |

---

## Build

```bash
./gradlew :monitoring-admin:compileJava
./gradlew :monitoring-admin:bootJar   # → monitoring-admin/build/libs/monitoring-admin-<ver>.jar
```

Dependencies (see `build.gradle`): Spring Boot 3.3 (web, data-jpa, security, actuator, validation, mail), MySQL, JJWT 0.12.5, Firebase Admin SDK, Bucket4j, Micrometer Prometheus, Flyway (via `runtimeOnly project(':shared-schema')`).

---

## Run (local dev)

```bash
# MySQL
mysql> CREATE DATABASE monitoring;
mysql> CREATE USER 'monitor'@'%' IDENTIFIED BY 'monitor';
mysql> GRANT ALL ON monitoring.* TO 'monitor'@'%';

# required env
export DB_HOST=localhost DB_NAME=monitoring DB_USER=monitor DB_PASS=monitor
export JWT_SECRET="$(openssl rand -base64 48)"
export CRYPTO_MASTER_KEY="$(openssl rand -base64 32)"
export CRYPTO_SALT="$(openssl rand -hex 16)"
export AGENT_KEY=<shared-agent-key-for-legacy-agents>
export FCM_CREDENTIALS_PATH=file:/etc/monitoring/firebase.json

# optional seed admin on empty DB
export SEED_ADMIN_USERNAME=admin
export SEED_ADMIN_EMAIL=admin@example.com
export SEED_ADMIN_PASSWORD='change-me'

./gradlew :monitoring-admin:bootRun
```

On startup Flyway runs the migrations packaged in `shared-schema/` against the configured DB.

---

## Deploy

Single systemd unit per environment. See [`deploy/README.md`](../deploy/README.md) for `install-admin.sh`, env file layout, and the service wrapper. Env template at `deploy/env/monitoring-admin.env.sample`.

---

## Cheat sheet for new developers

- **Adding a new entity:** add JPA class in `entity/`, repo in `repository/`, migration file under `shared-schema/src/main/resources/db/migration/V<n>__*.sql`, service + controller.
- **Adding a new permission:** register it in the permission enum, use `@PreAuthorize("hasPermission(...)")` on the controller method, assign to roles in bootstrap/data.
- **Adding a new internal ingest endpoint:** put it under `/api/internal/*` so `AgentKeyFilter` requires `X-Agent-Id` + `X-Agent-Key`.
- **Sending FCM:** call `FcmService.dispatch(...)` — never from the agent. Agents POST to `/api/internal/ingest/alerts`; admin runs subscription fan-out + escalation and emits FCM.
- **Query files** live under `config/admin/queries/` (base) and `config/admin/queries/overrides/<CLIENT>/` — loaded by `AdminQueryService` at startup.

Architecture + flow diagrams: [`docs/tech-document.md`](../docs/tech-document.md), [`docs/flow-diagrams.md`](../docs/flow-diagrams.md).
