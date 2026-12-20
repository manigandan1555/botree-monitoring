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

### Production / staging (env-driven)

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

### Local development (IntelliJ + Flutter)

All three modules can be started from IntelliJ using the shared run
configurations in `.run/` — they ship with the `local` Spring profile
selected as the default. First-time setup:

**1. One-time prerequisites**

```bash
# MySQL (any 8.x), create the shared db + user
mysql> CREATE DATABASE monitoring;
mysql> CREATE USER 'monitor'@'localhost' IDENTIFIED BY 'monitor';
mysql> GRANT ALL ON monitoring.* TO 'monitor'@'localhost';

# Install JDK 21+, Flutter 3.22+ (with an Android emulator or a physical
# device paired via adb). Open the repo root in IntelliJ IDEA Ultimate
# (community does not run Spring Boot configs) with the Flutter plugin
# installed.
```

**2. Per-dev Spring profile files** (gitignored; copy from the samples)

```bash
# admin yml (and i18n bundles) now live under the repo-root config/ tree.
# Edit in place — the IntelliJ run config points Spring at config/admin/.
#   config/admin/application.yml
#   config/admin/application-local.yml
#   config/admin/i18n/messages*.properties

cp monitoring-agent/src/main/resources/application-local.yml.sample \
   monitoring-agent/src/main/resources/application-local.yml
```

Edit the copies to point at your MySQL instance and (for the agent) at any
local SFA/DMS/RNA databases you want to probe. Blank DS URLs = that
module's monitors silently no-op.

**3. Start from IntelliJ**

Three shared configurations appear in the run-config dropdown:

| Config            | What it starts                       | Profile(s)   | Port |
|-------------------|--------------------------------------|--------------|------|
| `Admin (local)`   | `monitoring-admin` (`AdminApplication`) | `local`      | 8081 |
| `Agent (local)`   | `monitoring-agent` (`AgentApplication`) | `agent,local`| 8082 |
| `Mobile (local)`  | Flutter app on paired device/emulator   | –            | –    |

Order: start **Admin** first (it runs Flyway and seeds the bootstrap
admin user `admin / ChangeMe!123`), then the **Agent**, then **Mobile**.

**4. Equivalent CLI (if you are not using IntelliJ)**

```bash
# Admin — picks up application-local.yml via SPRING_PROFILES_ACTIVE
SPRING_PROFILES_ACTIVE=local ./gradlew :monitoring-admin:bootRun

# Agent
SPRING_PROFILES_ACTIVE=agent,local ./gradlew :monitoring-agent:bootRun

# Mobile — point at the local admin. Android emulators reach the host at
# 10.0.2.2; iOS simulators and desktop use localhost.
cd mobile-app
flutter pub get
flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8081     # Android emulator
# flutter run --dart-define=API_BASE_URL=http://localhost:8081  # iOS sim / desktop
```

The mobile app also lets you edit the base URL on the login screen at
runtime (persisted via `TokenStorage.setBaseUrl`), so the `--dart-define`
is only the first-boot default.

**5. Environment variables inside the IntelliJ run configs**

The Spring Boot configs (`application.yml`, `application-agent.yml`) use
`${VAR:default}` placeholders, so you override behaviour with env vars.
There are three places you can set them when running from IntelliJ,
in increasing order of precedence:

| Where                                     | Scope                 | Checked in? |
|-------------------------------------------|-----------------------|-------------|
| `application-local.yml`                   | per-dev file          | No (gitignored) |
| `.run/*.run.xml` → `<envs>`               | shared run config     | **Yes** — the committed defaults |
| Run config dialog → **Environment variables** field | your machine only | No (stored in `.idea/workspace.xml`) |

The shared configs already ship with sensible local defaults in
`<envs>`. To override one just for your machine, open the run config
(**Run → Edit Configurations…**) and either:

- **Environment variables** field — add `KEY=value;KEY2=value2` (semicolon
  separated). This overrides the inline `<envs>` for your workspace only
  and never gets committed.
- **Paste** button in that field — opens a multi-line editor and accepts
  `KEY=value` per line (handy for long secrets).
- Tick **"EnvFile"** (requires the free *EnvFile* plugin) and point at a
  `.env` file outside the repo — useful if you share creds across configs.

The precedence Spring applies, highest first:
1. OS / IntelliJ env vars (e.g. `DB_PASS`)
2. JVM `-D` args in **VM options** (e.g. `-Dserver.port=8099`)
3. `application-local.yml`
4. `application.yml` / `application-agent.yml` defaults

So you can keep the shared `<envs>` for the team baseline and override
just what differs on your box via the dialog's env field.

**6. Troubleshooting**

- `Flyway migration failed` — drop and recreate the `monitoring` DB; local
  profile has `createDatabaseIfNotExist=true` so it will be rebuilt.
- `401` from mobile — the local admin seeds `admin / ChangeMe!123`; change
  it from the mobile Settings → Change password screen.
- Android emulator cannot reach `localhost` — use `10.0.2.2` or pass
  `--dart-define=API_BASE_URL=...` with your LAN IP.
- Agent logs `channel EMAIL/TEAMS not configured` — expected until you
  insert a row in `bt_alert_channel_config` for the DEMO client.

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
