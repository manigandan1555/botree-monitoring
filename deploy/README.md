# Deployment (systemd)

Both services run as plain systemd units. No containers.

## Topology

- **monitoring-admin**: one instance per environment. Lives on a central host
  with the shared monitoring MySQL. Holds config, metrics, alerts, users.
  **Never** holds client-DB credentials.
- **monitoring-agent**: deployed on **every** client server you want to monitor
  (one process per host). The agent owns its local SFA/DMS/RNA datasource
  credentials via its env file and pushes alerts/metrics to admin over HTTPS.
  A missing per-module datasource = that module's monitor silently no-ops.
- Each `bt_server` row carries a **role** (`DB_MASTER`, `SFA_DB`, `DMS_APP`,
  `INTEGRATION`, ...) so every alert surfaces exactly which box misbehaved
  — e.g. "RNA_DB on rna-db-01 slow".

## Notification delivery split

| Channel  | Who sends it | Config source |
|----------|--------------|---------------|
| TEAMS    | **agent**    | `bt_alert_channel_config.config_json` for that client, pulled at startup + refreshed every 60s |
| EMAIL    | **agent**    | ditto — full SMTP host/port/username/password lives in `config_json.smtp` |
| WHATSAPP | **agent**    | ditto — Twilio sid/token in `config_json.{accountSid,authToken}` |
| FCM      | **admin**    | admin owns `bt_fcm_device` tokens. After the agent POSTs the alert to admin, admin runs subscription fan-out + escalation and dispatches FCM |

Config shapes are in `docs/dml.sql` (commented seeds). Rotation happens entirely
in the admin DB — no SMTP/Teams secrets live on client hosts.

## What flows from agent → admin

```
agent probes DB         ──► detects slowness / lock / job failure / proc error
   │
   ├─ 1. looks up admin-held channel configs for Teams / Email / WhatsApp
   │      and sends them LOCALLY using admin creds (webhook, SMTP, Twilio)
   │
   └─ 2. POST /api/internal/ingest/alerts  (X-Agent-Id + X-Agent-Key)
             │
             ▼
         admin: dedup + correlate + persist in bt_alert_event
                ├─ run subscription fan-out (bt_notification_subscription) → FCM
                └─ escalation scheduler walks the ladder on its tick → FCM + record
```

If admin is unreachable, the agent writes directly to `bt_alert_event` as a
fallback so no alert is lost; dedup/fan-out/escalation then runs the next time
an ingest succeeds.

```
deploy/
├── systemd/
│   ├── monitoring-admin.service              one unit, central
│   ├── monitoring-agent@.service             template — one instance per client
│   └── monitoring-agent-heapdump@.service    companion, fires on OOM
├── env/
│   ├── monitoring-admin.env.sample
│   └── monitoring-agent.env.sample
└── scripts/
    ├── build.sh                              gradle build jars
    ├── install-admin.sh                      copy jar + unit + env, enable
    ├── install-agent.sh <CLIENT_CODE>        instance install
    ├── service.sh                            start|stop|restart|status|logs wrapper
    ├── rotate-agent-key.sh                   call /api/servers/{id}/agent-secret
    └── uninstall.sh                          remove unit; --purge wipes data
```

## Install the admin (once per environment)

```bash
./deploy/scripts/build.sh --admin-only
sudo ./deploy/scripts/install-admin.sh
sudo vi /etc/botree/monitoring-admin.env    # JWT_SECRET, DB_*, CRYPTO_*, AGENT_KEY, FCM_*
sudo ./deploy/scripts/service.sh admin start
./deploy/scripts/service.sh admin logs
```

Layout on disk:
```
/opt/botree/monitoring-admin/monitoring-admin.jar
/etc/botree/monitoring-admin.env             (0640 root:botree)
/etc/botree/monitoring-admin/application.yml           (externalised Spring config)
/etc/botree/monitoring-admin/application-prod.yml      (profile override — optional)
/etc/botree/monitoring-admin/i18n/messages*.properties (reloadable message bundles)
/var/log/botree/monitoring-admin/stdout.log  (and stderr.log)
/var/lib/botree/monitoring-admin/            (firebase-service-account.json goes here)
/etc/systemd/system/monitoring-admin.service
```

The env file points Spring at `/etc/botree/monitoring-admin/` via
`JAVA_OPTS=... -Dspring.config.additional-location=file:/etc/botree/monitoring-admin/`
and sets `APP_I18N_BASENAME=file:/etc/botree/monitoring-admin/i18n/messages`
so ops can edit yml / translations and restart without a rebuild.
`install-admin.sh` seeds those files on first install but will **not**
overwrite them on upgrade.

## Install an agent instance (per client, per host)

```bash
./deploy/scripts/build.sh --agent-only
sudo ./deploy/scripts/install-agent.sh zydus        # instance name = client code, lower-case
sudo vi /etc/botree/monitoring-agent/zydus.env      # AGENT_ID, PROJECT_CODE, MON_DB_*, ADMIN_BASE_URL, ADMIN_AGENT_KEY
sudo systemctl enable --now monitoring-agent@zydus
./deploy/scripts/service.sh agent zydus logs
```

Multiple instances on the same host (e.g. one host monitors both SFA and DMS
for the same client) just reuse the jar:

```bash
sudo ./deploy/scripts/install-agent.sh zydus-sfa
sudo ./deploy/scripts/install-agent.sh zydus-dms
sudo systemctl enable --now monitoring-agent@zydus-sfa monitoring-agent@zydus-dms
```

The instance name after `@` is appended to the Spring profile as
`client-<instance>`, so you can drop a matching
`application-client-<instance>.yml` under `monitoring-agent/src/main/resources`
for per-client overrides (cadences, modules enabled, etc.).

## SQL query files — global `config/` tree, folder-per-company overrides

All externalised configs live under the repo-root `config/` tree. Each service
has its own queries subfolder; per-company overrides are **folders** (not
file-name suffixes) so one company can own many override XMLs.

| Service | Source in repo | Installed to | Loader | Target DB |
|---|---|---|---|---|
| agent | `config/agent/queries/` | `/opt/botree/monitoring-agent/config/queries/` | `QueryService` | client SFA/DMS/RNA DBs |
| admin | `config/admin/queries/` | `/opt/botree/monitoring-admin/config/queries/` | `AdminQueryService` | shared `bt_*` monitoring DB |

Layout (same on disk after install):

```
config/<service>/queries/
├── queries.xml                       # base — applies to every client
├── <any-other>.xml                   # also base; group by topic if you like
└── overrides/
    ├── zydus/                        # company code, lower-case
    │   ├── queries.xml               # <name>s here replace base entries for ZYDUS
    │   └── extras.xml                # any number of XMLs — all loaded
    └── sunpharma/
        └── queries.xml
```

Resolution:
1. load every `*.xml` directly in the base folder
2. if `agent.client-code` / `admin.default-client-code` is non-blank, look up
   `overrides/<company-code>/` (case-insensitive) and load every `*.xml` inside
3. an override's `<query><name>…</name></query>` **replaces** the base entry of
   the same name; new names are additive; unmentioned base queries remain

Full doc: `config/README.md`. Service-specific examples: the `README.md` inside
each queries folder.

Resolution logs appear at startup:
```
XmlQueryLoader [config/agent/queries]: 1 base file(s), 2 override file(s) for client='ZYDUS' (41 queries)
  override 'SELECT_FAILED_DB_JOBS' from queries.xml
  override 'SELECT_DMS_SUMMARY_ORDERS_COUNT' from extras.xml
```

## Rotate an agent's key

```bash
ADMIN_URL=https://admin.monitoring.internal \
ADMIN_TOKEN=$(get-admin-jwt)                \
  sudo ./deploy/scripts/rotate-agent-key.sh zydus 42
```
(where `42` is the `bt_server.id` for this agent). The script calls admin,
writes the returned plaintext into `ADMIN_AGENT_KEY` in the env file, and
restarts the unit.

## Service wrapper

```bash
./deploy/scripts/service.sh admin status
./deploy/scripts/service.sh admin logs
./deploy/scripts/service.sh agent zydus restart
./deploy/scripts/service.sh list              # show every unit this installs
```

## Uninstall

```bash
sudo ./deploy/scripts/uninstall.sh admin             # keeps env + logs + data
sudo ./deploy/scripts/uninstall.sh admin --purge     # also wipes them
sudo ./deploy/scripts/uninstall.sh agent zydus --purge
```

## Pre-requisites on the target host

- Java 17 (`java` on PATH — `/usr/bin/java`)
- MySQL 8+ reachable for admin
- `jq` (only if you use `rotate-agent-key.sh`)
- Systemd (any modern Linux)

That's it — no Docker, no compose, no container runtime required.
