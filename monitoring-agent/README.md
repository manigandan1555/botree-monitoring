# monitoring-agent

Lightweight Spring Boot process that runs **once per client server**. It probes the apps on that host (SFA / DMS / RNA + their databases), dispatches alerts via Teams / Email / WhatsApp locally, and forwards every alert + metric to `monitoring-admin` over HTTPS.

The agent is designed so that **one jar fits every deployment shape**: a client with all three apps and a client with only DMS run the same binary — missing datasources and disabled modules just cause the matching monitors to no-op silently.

---

## Folder structure

```
src/main/java/com/botree/agent/
├── AgentApplication.java          single @SpringBootApplication main class
├── channel/                       outbound notification
│   ├── AlertDispatcher            matches alert → rule → channels, local fan-out, forwards to admin
│   ├── NotificationChannel        channel SPI
│   ├── TeamsChannel / EmailChannel / WhatsAppChannel / FcmRelayChannel
│   └── TeamsCardBuilder           MessageCard JSON helpers
├── config/                        wiring
│   ├── AgentProperties            @ConfigurationProperties for agent.*
│   ├── AppDataSourceConfig        per-module datasources — conditional on <mod>.datasource.url
│   ├── MonitoringDataSourceConfig shared monitoring DB (always required)
│   ├── DispatcherProperties       default channels CSV
│   ├── TableNames                 bt_* prefix resolver
│   ├── AsyncConfig                RestTemplate bean + alertExecutor thread pool
│   └── SystemdWatchdog            systemd READY=1 / WATCHDOG=1
├── configsync/                    bootstrap + config refresh
│   ├── AgentContext               in-memory view of enabled modules / channels / rules
│   ├── AgentContextConfig         bean wiring
│   ├── ConfigSyncService          @Scheduled refresh from monitoring DB
│   ├── ServerRegistrar            inserts bt_server row on first boot
│   ├── HeartbeatScheduler         ticks bt_server.last_heartbeat
│   └── AgentStartupReporter       logs resolved identity on boot
├── controller/                    REST
│   ├── HealthController           GET /version, /heap
│   └── JobsController             POST /jobs/... — manual trigger for every monitor
├── export/                        XLSX report builders (ExcelGenerator + 2 recon POJOs)
├── ingest/                        outbound HTTP
│   ├── AdminIngestClient          POST /api/internal/ingest/* to admin
│   └── SfaRestClient              calls external SFA /sfaOrderCount endpoints
├── metrics/                       MetricsWriter — direct DB write to bt_metric_sample / bt_usage_stat
├── model/                         AlertEvent, AlertType, MetricSample, ModuleType
├── monitor/
│   ├── common/                    DbHealthMonitor (slow queries + lock waits) + MonitoredTargetsConfig
│   ├── sfa/                       SfaMonitor
│   ├── dms/                       DmsMonitor + 4 segregated DMS jobs (failed jobs / region tertiary|secondary / processlist)
│   ├── rna/                       RnaMonitor + RnaFailedDbJobsMonitor
│   └── recon/                     5 cross-module reconciliation monitors (SFA+DMS, SFA+DMS+RNA)
├── query/                         XML SQL loader + QueryNameConstants
├── repository/                    AgentDaoRepository — JDBC wrapper exposing hasSfa()/hasDms()/hasRna()
└── util/                          Fn (JSON/compress/date), StringConstants, ServiceException
```

```
src/main/resources/
└── application-agent.yml          all runtime knobs (datasources, cron schedules, dispatcher defaults)
```

---

## How enablement works (per-client)

A monitor only fires when **all three** of these are true:

1. **Env var present** — the datasource URL(s) it needs are set, so the matching `*DataSource` bean is created (`AppDataSourceConfig` is `@ConditionalOnProperty`).
2. **Module enabled in admin DB** — `bt_app_module.enabled = 1` for the project; `AgentContext.isModuleEnabled(...)` guards the probe.
3. **Cron / interval configured** — `monitor.<module>.<job>.cron` is set (default `-` = disabled).

A client running only DMS therefore sets only `DMS_DB_URL`, enables `DMS` in `bt_app_module`, sets the DMS cron(s) — SFA/RNA/recon monitors stay compiled but produce no connections, no probes, no alerts.

---

## Build

Project uses Gradle 8 (wrapper included in repo root).

```bash
# compile only
./gradlew :monitoring-agent:compileJava

# build fat jar → monitoring-agent/build/libs/monitoring-agent-<ver>.jar
./gradlew :monitoring-agent:bootJar
```

Dependencies pinned in `build.gradle`:
- Spring Boot 3.3 (web, jdbc, mail, actuator, validation)
- MySQL connector, POI (Excel), Twilio SDK (WhatsApp)
- `project(':monitoring-common')` for `XmlQueryLoader` + shared constants

Main class: `com.botree.agent.AgentApplication` (pinned in `bootJar.mainClass`).

---

## Run (local dev)

```bash
export AGENT_ID=dev-agent-01
export CLIENT_CODE=DEMO
export PROJECT_CODE=DEMO_SFA
export SERVER_ROLE=SFA_DB

# shared monitoring DB (always)
export MON_DB_HOST=localhost MON_DB_USER=monitor MON_DB_PASS=monitor

# set ONLY the apps this host actually runs
export SFA_DB_URL="jdbc:mysql://localhost:3306/sfa?useSSL=false"
export SFA_DB_USER=root SFA_DB_PASS=root
# export DMS_DB_URL=... DMS_DB_USER=... DMS_DB_PASS=...
# export RNA_DB_URL=... RNA_DB_USER=... RNA_DB_PASS=...

# optional: admin ingest
export ADMIN_BASE_URL=http://localhost:8081
export ADMIN_AGENT_KEY=<per-agent key>

# enable individual jobs (default = disabled)
export DMS_FAILED_JOBS_CRON="0 */5 * * * *"
export DMS_PROCESSLIST_CRON="0 */2 * * * *"

./gradlew :monitoring-agent:bootRun --args='--spring.profiles.active=agent'
```

See `src/main/resources/application-agent.yml` for the full list of properties.

### Manual job triggers (ops)

```bash
curl -X POST http://localhost:8080/jobs/sfa
curl -X POST http://localhost:8080/jobs/dms/failed-jobs
curl -X POST http://localhost:8080/jobs/recon/order-compare
```

Full list of trigger endpoints lives in `controller/JobsController.java`. Guards are identical to the scheduled path, so a trigger on a disabled module is a safe no-op.

Diagnostics:
```bash
curl http://localhost:8080/version
curl http://localhost:8080/heap
```

---

## Deploy

Production deployment is via systemd — one `monitoring-agent@<CLIENT_CODE>.service` instance per host. See the central [`deploy/README.md`](../deploy/README.md) for:

- `install-agent.sh` installer
- env file layout at `/etc/botree/monitoring-agent-<client>.env`
- systemd units including the OOM heapdump companion
- `rotate-agent-key.sh` for admin-driven key rotation

---

## Cheat sheet for new developers

- **Adding a new monitor:** create a `@Component` with `@Scheduled(cron = "${monitor.<x>.<y>.cron:-}")`, inject `AgentContext` + `AgentDaoRepository` + `AlertDispatcher`, guard with `isModuleEnabled` + `hasDms()`/`hasSfa()`/`hasRna()`, dispatch an `AlertEvent`. Mirror any of `monitor/dms/*` for shape.
- **Adding a new SQL query:** add a constant in `query/QueryNameConstants.java` and an entry in `config/agent/queries/queries.xml` (or an override under `overrides/<CLIENT_CODE>/`). The loader (`XmlQueryLoader`) merges base + overrides at startup.
- **Adding a new notification channel:** implement `channel/NotificationChannel`, return a channel name in `LOCAL_CHANNELS`, read config from `AgentContext.getChannels().get("<NAME>")`.
- **Never** hard-code DB creds, SMTP creds, or Teams webhooks in code or yaml — all live in the admin DB (`bt_alert_channel_config.config_json`, `bt_server`) and are pulled by `ConfigSyncService` every 60s.
- **FCM is never sent from the agent** — the agent POSTs the alert to admin, which owns tokens and does the fan-out. `FcmRelayChannel` reflects this.

Full architecture + flow diagrams live in [`docs/tech-document.md`](../docs/tech-document.md) and [`docs/flow-diagrams.md`](../docs/flow-diagrams.md).
