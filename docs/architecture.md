# Monitoring Platform — Architecture

> Mermaid diagrams render on GitHub / VS Code / mkdocs. For a PDF, run
> `docs/build-pdfs.sh` (requires `pandoc` + `mermaid-filter`).

---

## 1. Topology

```mermaid
flowchart LR
    subgraph CLIENT_A[Client A infrastructure]
        AGENT_A1[monitoring-agent<br/>SFA_DB host]
        AGENT_A2[monitoring-agent<br/>SFA_APP host]
        AGENT_A3[monitoring-agent<br/>DMS_DB host]
        TARGETDB_A[(Client A<br/>SFA/DMS/RNA<br/>databases)]
        AGENT_A1 -. probe .-> TARGETDB_A
        AGENT_A2 -. probe .-> TARGETDB_A
        AGENT_A3 -. probe .-> TARGETDB_A
    end

    subgraph CLIENT_B[Client B infrastructure]
        AGENT_B1[monitoring-agent<br/>APP host]
        AGENT_B2[monitoring-agent<br/>INTEGRATION host]
        TARGETDB_B[(Client B<br/>databases)]
        AGENT_B1 -. probe .-> TARGETDB_B
        AGENT_B2 -. probe .-> TARGETDB_B
    end

    subgraph CENTRAL[Central (ours)]
        ADMIN[monitoring-admin<br/>Spring Boot API]
        MONDB[(Shared monitoring DB<br/>bt_* tables)]
        FCM[Firebase FCM]
        ADMIN <--> MONDB
        ADMIN --> FCM
    end

    MOBILE[Mobile app<br/>admin console]
    USER_MAIL[Office365 / SMTP]
    USER_TEAMS[MS Teams channels]
    USER_WA[WhatsApp / Twilio]

    AGENT_A1 -- "HTTPS alerts + metrics<br/>X-Agent-Key" --> ADMIN
    AGENT_A2 -- "HTTPS alerts + metrics" --> ADMIN
    AGENT_A3 -- "HTTPS alerts + metrics" --> ADMIN
    AGENT_B1 -- "HTTPS alerts + metrics" --> ADMIN
    AGENT_B2 -- "HTTPS alerts + metrics" --> ADMIN

    AGENT_A1 -- "Email / Teams / WhatsApp<br/>using admin-held configs" --> USER_MAIL
    AGENT_A1 --> USER_TEAMS
    AGENT_A1 --> USER_WA

    FCM --> MOBILE
    MOBILE -- "JWT API calls" --> ADMIN

    classDef agent fill:#def,stroke:#369
    classDef central fill:#fed,stroke:#a73
    classDef targetdb fill:#eee,stroke:#999
    class AGENT_A1,AGENT_A2,AGENT_A3,AGENT_B1,AGENT_B2 agent
    class ADMIN,MONDB,FCM central
    class TARGETDB_A,TARGETDB_B targetdb
```

**Key points**

- One `monitoring-agent` process per client **server** (not per client). Each agent carries its own target-DB credentials in its env file; admin never sees them.
- One `monitoring-admin` process centrally. Single `bt_*` database for config + metrics + alerts + users.
- **Teams / Email / WhatsApp** are sent by the **agent** using configs pulled from the admin DB. **FCM** is sent by the **admin** (it owns device tokens).
- If admin is unreachable, the agent falls back to writing the alert directly to the shared DB so nothing is lost.

---

## 2. Module layout (Gradle multi-module)

```mermaid
flowchart TB
    COMMON[monitoring-common<br/>shared enums, XML query loader]
    SCHEMA[shared-schema<br/>Flyway migrations V1..V8]
    AGENT[monitoring-agent<br/>Spring Boot, per-host]
    ADMIN[monitoring-admin<br/>Spring Boot, central]

    AGENT --> COMMON
    ADMIN --> COMMON
    ADMIN -.packages migrations.-> SCHEMA
    AGENT -.reads migrated schema.-> SCHEMA
```

Each module's responsibility:

| Module | Contains | Deploys as |
|---|---|---|
| `monitoring-common` | `ModuleType`, `AlertType`, `AlertCategories`, `QueriesDTO`, `XmlQueryLoader` | library jar |
| `shared-schema` | `src/main/resources/db/migration/V*.sql` | resource jar consumed by admin's Flyway |
| `monitoring-agent` | monitors, channels, dispatcher, config-sync, admin-ingest client | systemd service per client host |
| `monitoring-admin` | JPA entities, REST controllers, JWT/perm security, FCM, escalation, fan-out | systemd service central |

---

## 3. Agent internals

```mermaid
flowchart LR
    SCHED[Spring @Scheduled<br/>cadence from yml]
    SCHED --> MONSFA[SfaMonitor]
    SCHED --> MONDMS[DmsMonitor]
    SCHED --> MONRNA[RnaMonitor]
    SCHED --> MONDB[DbHealthMonitor]

    MONSFA -. if SFA enabled .-> TARGETSFA[(SFA DB)]
    MONDMS -. if DMS enabled .-> TARGETDMS[(DMS DB)]
    MONRNA -. if RNA enabled .-> TARGETRNA[(RNA DB)]
    MONDB --> TARGETSFA
    MONDB --> TARGETDMS
    MONDB --> TARGETRNA

    MONSFA --> DISP[AlertDispatcher]
    MONDMS --> DISP
    MONRNA --> DISP
    MONDB --> DISP

    DISP --> TEAMS[TeamsChannel]
    DISP --> EMAIL[EmailChannel]
    DISP --> WAPP[WhatsAppChannel]
    DISP --> INGEST[AdminIngestClient]

    CFG[ConfigSyncService<br/>60s pull]
    CFG <--> MONDB_SHARED[(admin bt_*)]
    DISP -. reads rules + channel configs .-> CFG

    INGEST -- "HTTPS + X-Agent-Key" --> ADMIN_API[monitoring-admin]
```

- `ConfigSyncService` reads **client → projects → modules → channel configs → alert rules** from the admin DB every 60s, cached in `AgentContext`.
- Each monitor guards on `AgentContext.isModuleEnabled(X)` **and** `ObjectProvider<DataSource>.getIfAvailable()` — a missing module is a silent no-op.
- `AlertDispatcher` sends Teams/Email/WhatsApp **locally** using the cached configs, then POSTs the alert to admin for persistence + FCM + escalation + fan-out.

---

## 4. Admin internals

```mermaid
flowchart TB
    subgraph SEC[Security chain]
        LRL[LoginRateLimitFilter<br/>Bucket4j]
        AKF[AgentKeyFilter<br/>per-agent secret<br/>X-Agent-Id + X-Agent-Key]
        JWT[JwtAuthFilter<br/>+ TokenVersionCache]
        SC[SecurityConfig<br/>deny by default]
    end

    LRL --> AKF --> JWT --> SC

    subgraph CTRL[Controllers]
        AUTH[AuthController]
        ME[MeController /api/me]
        BOOT[BootstrapController /api/bootstrap]
        CLIENTS[Client/Project/Server/User/Role Controllers]
        ALERT[AlertEventController]
        SUBS[SubscriptionController]
        ALCFG[AlertConfigController]
        ESC[EscalationController]
        INGESTAPI[IngestionController<br/>/api/internal/ingest/*]
        WEBHOOK[WebhookController<br/>/api/webhooks/<code>]
        FCMCTRL[FcmController]
    end

    subgraph SVC[Services]
        SCOPE[AccessScopeService]
        AES[AlertEventService<br/>dedup / correlate]
        FAN[NotificationFanOut<br/>FCM only]
        ESCS[EscalationScheduler<br/>every minute]
        RETS[RetentionScheduler<br/>nightly]
        FCMS[FcmService<br/>Firebase Admin SDK]
        AUDIT[AuditAspect<br/>@Audited]
    end

    subgraph REPO[JPA Repositories]
        R[bt_* repos]
    end

    subgraph DB[(shared monitoring DB)]
        TABLES[(bt_* tables)]
    end

    SC --> CTRL
    CTRL --> SVC
    SVC --> REPO --> DB

    INGESTAPI --> AES --> FAN --> FCMS
    ESCS --> FCMS
    FCMS --> FIRE[Firebase FCM]
```

---

## 5. Data model (ER overview)

Only the high-level relationships. Every table has `created_at` / `updated_at` audit timestamps (see `AuditableEntity`).

```mermaid
erDiagram
    bt_client            ||--o{ bt_project             : owns
    bt_project           ||--o{ bt_app_module          : "SFA/DMS/RNA toggles"
    bt_project           ||--o{ bt_server              : hosts
    bt_server            ||--o{ bt_alert_event         : raises
    bt_alert_event       ||--o{ bt_alert_delivery      : "delivery log"
    bt_alert_event       }o--|| bt_alert_rule          : "matched rule"
    bt_alert_rule        }o--|| bt_escalation_group    : "escalates to"
    bt_escalation_group  ||--o{ bt_escalation_member   : "L1..Ln"
    bt_escalation_member }o--|| bt_app_user            : notifies
    bt_escalation_member }o--|| bt_user_group          : "notify-all group"
    bt_user_group        ||--o{ bt_user_group_member   : contains
    bt_user_group_member }o--|| bt_app_user            : member
    bt_app_user          ||--o{ bt_user_role           : "global roles"
    bt_app_user          ||--o{ bt_user_client_access  : "blanket client access"
    bt_app_user          ||--o{ bt_user_project_access : "project-level access"
    bt_app_user          ||--o{ bt_user_client_role    : "per-client role overlay"
    bt_app_user          ||--o{ bt_fcm_device          : "mobile devices"
    bt_app_user          ||--o{ bt_notification_subscription : "per-user fan-out filters"
    bt_role              ||--o{ bt_role_permission     : grants
    bt_role              ||--o{ bt_role_screen         : "visible screens"
    bt_client            ||--o{ bt_alert_channel_config : "TEAMS/EMAIL/WHATSAPP"
    bt_client            ||--o{ bt_alert_rule          : owns
```

Full table definitions: [`ddl.sql`](ddl.sql) · Seed data: [`dml.sql`](dml.sql) · Sample tenant: [`sample-data-haleon.sql`](sample-data-haleon.sql).

---

## 6. Permission model

- Endpoints gate on **permission codes**, never role names:
  `@PreAuthorize("@perm.has('CLIENT_MANAGE')")`
- Roles are bundles of permissions (rows in `bt_role_permission`), editable at runtime via `/api/roles/{id}/permissions`.
- Two orthogonal gates per request:
  1. **What can I do?** → permission check (`@perm`)
  2. **Whose data can I see?** → `AccessScopeService.filterScope(clientId, projectId)` (data scope)

| Role | `see_all_clients` | Typical perms |
|---|---|---|
| ADMIN | ✓ | all |
| TECH_HEAD | ✓ | all except `ROLE_MANAGE` |
| ARCHITECT / VP | ✓ | view all + ack/resolve |
| PROJECT_HEAD | ✗ | manage subscriptions, escalations, alert config for own projects |
| MANAGER | ✗ | manage own clients' alert config |
| DEV | ✗ | view + ack own clients' alerts |
| VIEWER | ✗ | summary only |

---

## 7. Notification routing (end-to-end)

```mermaid
flowchart LR
    AGENT[Agent detects problem] --> LOCAL{Rule channels<br/>include TEAMS/EMAIL/<br/>WHATSAPP?}
    LOCAL -- yes --> SENDLOCAL[Agent sends<br/>via admin-held configs]
    LOCAL -- no --> SKIP[skip]
    SENDLOCAL --> FWD[POST /api/internal/ingest/alerts]
    SKIP --> FWD
    FWD --> ADMIN[AlertEventService.accept]
    ADMIN --> DEDUP{Dedup / correlate}
    DEDUP -- "already open same key" --> NOOP[return existing]
    DEDUP -- "new alert" --> PERSIST[persist bt_alert_event]
    PERSIST --> FAN[NotificationFanOut<br/>subscription matches]
    PERSIST --> ESC[EscalationScheduler<br/>every minute]
    FAN -- FCM per user --> FIRE[Firebase FCM]
    ESC -- next level after delay --> FIRE
    FIRE --> MOBILE[Mobile devices]
```

Two independent FCM paths:

- **Fan-out**: everyone whose `bt_notification_subscription` row matches the alert's `(clientId, projectId, serverId, serverRole, moduleType, category, alertType)` — fired once, immediately.
- **Escalation ladder**: steps through `bt_escalation_member` rows by level; each level fires after its `delay_minutes` if the alert is still `OPEN`.

---

## 8. Deployment model

```mermaid
flowchart LR
    REPO[(git repo)]
    REPO --> BUILD["./gradlew build"]
    BUILD --> JAR_ADMIN[monitoring-admin.jar]
    BUILD --> JAR_AGENT[monitoring-agent.jar]

    JAR_ADMIN --> INSTA[install-admin.sh<br/>sudo]
    JAR_AGENT --> INSTB[install-agent.sh zydus<br/>install-agent.sh haleon<br/>...]

    INSTA --> SVCA[systemctl enable --now<br/>monitoring-admin.service]
    INSTB --> SVCB["systemctl enable --now<br/>monitoring-agent@haleon.service"]

    SVCA --> DISK_A[/opt/botree/monitoring-admin<br/>/etc/botree/monitoring-admin.env<br/>/var/log/botree/.../]
    SVCB --> DISK_B[/opt/botree/monitoring-agent<br/>/etc/botree/monitoring-agent/haleon.env<br/>/var/log/.../haleon/]
```

- `monitoring-admin.service` — one per environment.
- `monitoring-agent@<instance>.service` — systemd template, one unit file / many instances. Instance name = client code (or `<client>-<project>`). Spring profile auto-becomes `agent,client-<instance>`.
- All config externalised under `/etc/botree/` env files; per-client query overrides under `/opt/botree/*/config/queries/overrides/<company>/`.

Full ops guide: [`../deploy/README.md`](../deploy/README.md).

---

## 9. Where to go next

| You want to… | See |
|---|---|
| Understand what fires when | [`flow-diagrams.md`](flow-diagrams.md) |
| API reference / endpoints | [`tech-document.md`](tech-document.md) |
| Operate it in production | [`../deploy/README.md`](../deploy/README.md) |
| Schema details | [`ddl.sql`](ddl.sql) + [`dml.sql`](dml.sql) |
| End-to-end tenant example | [`sample-data-haleon.sql`](sample-data-haleon.sql) |
