# Monitoring Platform

Multi-client DB/job/application monitoring with configurable channels and escalation.

```
Monitoring/
├── shared-schema/        Flyway migrations for the common monitoring DB
├── monitoring-agent/     Lightweight per-client/per-server probe (SFA/DMS/RNA)
│                         Writes metrics + alerts to the shared DB and sends
│                         notifications via Teams/Email/FCM/WhatsApp
└── monitoring-admin/     Central REST API + mobile backend
                          Manages clients, projects, users, roles, escalation,
                          alert rules, FCM. JWT + refresh. Fans FCM to devices.
```

## Modules

### `shared-schema`
Single source of truth for the monitoring DB. Flyway migrations under
`shared-schema/src/main/resources/db/migration`.

Core tables:
- `client`, `project`, `app_module` (SFA/DMS/RNA toggles), `server`
- `app_user`, `role`, `user_role`, `user_client_access`, `user_screen_access`
- `refresh_token`, `fcm_device`
- `escalation_group`, `escalation_member`
- `alert_channel_config`, `alert_rule`
- `metric_sample`, `usage_stat`, `alert_event`, `alert_delivery`

### `monitoring-agent`
Low-RAM Spring Boot process. One instance per client server.

- `AgentApplication` — single `@SpringBootApplication` under `com.botree.agent`
- `config/` — monitoring DB datasource (`MonitoringDataSourceConfig`), per-module
  app datasources (`AppDataSourceConfig`, conditional on `sfa|dms|rna.datasource.url`),
  `AsyncConfig` (RestTemplate + alert executor), agent identity properties
- `configsync/` — pulls the agent's client/project/modules/channels/rules every N seconds
- `monitor/common/DbHealthMonitor` — slowness + lock-wait probes over whichever DS beans exist
- `monitor/sfa|dms|rna/*Monitor` — module-specific checks (jobs, procedures, usage)
- `monitor/recon/*Monitor` — cross-module reconciliation jobs (PDA orders, order
  count compare, salesman master/route-wise customers); each guards on every
  required module being enabled AND every required DS bean being present
- `channel/` — `TeamsChannel`, `EmailChannel`, `FcmRelayChannel` (POSTs to admin),
  `WhatsAppChannel`; `AlertDispatcher` fans out based on matched `alert_rule`
- `query/QueryService` + `QueryNameConstants` — loads named SQL from
  `config/agent/queries/*.xml` with per-client overrides
- `repository/AgentDaoRepository` — multi-datasource JDBC wrapper (`hasSfa()` /
  `hasDms()` / `hasRna()` so callers no-op gracefully on absent DBs)
- `export/ExcelGenerator` — salesman recon XLSX builder (kept available for
  future attachment delivery; monitors currently emit summary `AlertEvent`s)
- `controller/HealthController` — `/version`, `/heap`
- `health/SystemdWatchdog` — READY/WATCHDOG notifications
- `metrics/MetricsWriter` — direct writes to the shared DB

`application-agent.yml` keys to set per host:
- `agent.client-code`, `agent.project-code`, `agent.agent-id`
- `monitoring.datasource.*` (always required)
- `sfa.datasource.*` / `dms.datasource.*` / `rna.datasource.*` — set only the
  ones this host actually needs; missing URL → bean skipped → monitor no-ops
- `monitor.<module>.<job>.cron` — per-job cron (default `-` = disabled). See
  `application-agent.yml` for the full list

### `monitoring-admin`
Central service + mobile backend.

- `entity/` — JPA entities over the shared schema
- `repository/` — Spring Data repos
- `security/` — JWT access (15m) + refresh tokens (14d), `JwtAuthFilter`, role-based
  `SecurityConfig` with method-security on controllers
- `service/AuthService` — login / refresh / logout
- `service/AccessScopeService` — resolves what the caller can see:
  - `TECH_HEAD` / `ARCHITECT` / `VP` / `ADMIN` → all clients + detailed alerts
  - `DEV` / `MANAGER` → only assigned clients; detailed alerts if `can_view_alerts=1`
  - `VIEWER` → summary-only across assigned clients
- `fcm/` — Firebase Admin SDK init + `FcmService`
- `controller/` — Clients, Projects, Servers, Users, Escalations, AlertConfig,
  AlertEvents, Metrics, FCM (register + internal dispatch)

Public endpoints:
- `POST /api/auth/{login,refresh,logout}`

Mobile/admin endpoints (JWT required):
- `GET|POST|PUT /api/clients` `/api/projects` `/api/servers` `/api/users`
- `GET|POST /api/escalations/groups` `.../members`
- `GET|POST /api/alert-config/channels` `.../rules`
- `GET /api/alerts` (details) `GET /api/alerts/summary` `POST /api/alerts/{id}/ack|resolve`
- `GET /api/metrics?clientId=&from=&to=`
- `POST /api/fcm/register` (mobile device)

Agent-facing:
- `POST /api/internal/fcm/dispatch` (no JWT; secure in prod via network / `X-Agent-Key`)

## Running

```bash
# 1. MySQL — create user and empty db (admin will migrate)
mysql> CREATE DATABASE monitoring; CREATE USER 'monitor'@'%' IDENTIFIED BY 'monitor';
mysql> GRANT ALL ON monitoring.* TO 'monitor'@'%';

# 2. Build everything
./gradlew build

# 3. Start admin (runs Flyway)
DB_HOST=localhost JWT_SECRET=<32-byte secret> \
  FCM_CREDENTIALS_PATH=file:/etc/monitoring/firebase.json \
  ./gradlew :monitoring-admin:bootRun

# 4. Create a client/project/user via POST /api/clients etc.
#    Seed an ADMIN user manually (one row in app_user + user_role).

# 5. Start an agent (one per server)
AGENT_ID=zydus-sfa-01 CLIENT_CODE=ZYDUS PROJECT_CODE=ZYDUS_SFA \
  MON_DB_HOST=monitoring-db.internal \
  ./gradlew :monitoring-agent:bootRun --args='--spring.profiles.active=agent'
```

## Low-RAM deploy notes
The agent is tuned for small footprints (tomcat threads 2–20, JMX off, banner off).
Runs comfortably in ~256 MB. The mobile/admin service is the only heavy process and
runs once centrally — not per client.

## Package layout
All agent code lives under `com.botree.agent.**`. The legacy
`com.botree.alert.**` monolith (`MonitoringApplication`, `MonitoringJobs`,
`EventSchedulerDetailServiceImpl`, `DAORepository`, `ApiController`, legacy
channels and models) has been merged into the agent tree: scheduled jobs are
segregated into per-module monitors under `monitor/{dms,rna,sfa,recon}`;
reusable support (`QueryService`, `AgentDaoRepository`, `Fn`, `ExcelGenerator`,
`TeamsCardBuilder`, `SfaRestClient`, `SystemdWatchdog`, `AsyncConfig`,
`HealthController`) now lives under their topic-specific packages. There is a
single `@SpringBootApplication` main class: `com.botree.agent.AgentApplication`.
