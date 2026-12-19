# Flow Diagrams

Runtime sequences for every important path. Mermaid sequence syntax — renders on
GitHub / VS Code / IntelliJ. For PDF: `docs/build-pdfs.sh`.

---

## 1. Agent bootstrap

```mermaid
sequenceDiagram
    autonumber
    participant SYSD as systemd
    participant AGENT as monitoring-agent
    participant MONDB as shared monitoring DB
    participant ADMIN as monitoring-admin

    SYSD->>AGENT: start (env file: AGENT_ID, CLIENT_CODE, SERVER_ROLE, ...)
    AGENT->>AGENT: Spring boot — scan com.botree.agent
    AGENT->>AGENT: XmlQueryLoader.load(config/agent/queries, H001)
    AGENT->>MONDB: resolve client_id by CLIENT_CODE
    AGENT->>MONDB: resolve project_id
    AGENT->>MONDB: load enabled modules from bt_app_module
    AGENT->>MONDB: load bt_alert_channel_config for client
    AGENT->>MONDB: load bt_alert_rule for client+project
    AGENT->>MONDB: UPDATE bt_server SET last_heartbeat, role, module_type WHERE agent_id=?
    AGENT->>ADMIN: POST /api/internal/ingest/heartbeat?agentId=...<br/>X-Agent-Id + X-Agent-Key
    ADMIN-->>AGENT: 200 OK
    Note over AGENT: AgentContext populated.<br/>Monitors start on scheduled ticks.<br/>ConfigSync refreshes every 60s.
```

---

## 2. Alert fire-path (end-to-end)

```mermaid
sequenceDiagram
    autonumber
    participant TGT as Client SFA/DMS/RNA DB
    participant MON as Monitor (agent)
    participant DISP as AlertDispatcher (agent)
    participant TC as TeamsChannel
    participant EC as EmailChannel
    participant ADMIN as monitoring-admin
    participant AES as AlertEventService
    participant FAN as NotificationFanOut
    participant ESC as EscalationScheduler
    participant FCM as Firebase FCM
    participant UI as Mobile app

    MON->>TGT: probe (JDBC)
    TGT-->>MON: slow queries detected
    MON->>DISP: dispatch(AlertEvent)
    DISP->>DISP: enrich (clientId, serverRole, dedupKey, idempotencyKey)
    DISP->>DISP: match rule from AgentContext.rules
    par Local channel delivery
        DISP->>TC: send (webhook URL from admin cfg)
        TC-->>DISP: 200
        DISP->>EC: send (SMTP creds from admin cfg)
        EC-->>DISP: ok
    end
    DISP->>ADMIN: POST /api/internal/ingest/alerts
    ADMIN->>AES: accept(event)
    AES->>AES: dedup check (status=OPEN AND dedup_key=)
    AES->>AES: correlation check (INFO + "recovered")
    alt New alert
        AES->>ADMIN: persist bt_alert_event
        par Fan-out
            AES->>FAN: send(saved) @Async
            FAN->>FAN: findMatching subscriptions
            FAN->>FCM: dispatchForUser(uid, title, body)
            FCM->>UI: push notification
        and Escalation armed
            Note over ESC: scheduler tick (every 60s)
            ESC->>ADMIN: find OPEN alerts
            ESC->>ESC: next level if delay_minutes elapsed
            ESC->>FCM: dispatchForUser(level members)
            FCM->>UI: push notification
        end
    else Duplicate within window
        AES-->>ADMIN: return existing event
    end
    ADMIN-->>DISP: {id, status}
```

---

## 3. Login + refresh (JWT)

```mermaid
sequenceDiagram
    autonumber
    participant UI as Mobile app
    participant LRL as LoginRateLimitFilter
    participant AUTH as AuthController
    participant AS as AuthService
    participant USERS as AppUserRepo
    participant RTS as RefreshTokenService
    participant JWT as JwtService

    UI->>LRL: POST /api/auth/login {user,pass}
    LRL->>LRL: bucket.tryConsume()
    alt rate exhausted
        LRL-->>UI: 429 Too Many Requests
    else ok
        LRL->>AUTH: forward
        AUTH->>AS: login(user,pass)
        AS->>USERS: findByUsername
        AS->>AS: BCrypt.matches(pass)
        AS->>USERS: load roles + permissions
        AS->>JWT: issueAccess(id, user, tokenVersion, roles, perms)
        AS->>RTS: issue(userId) [bcrypt in DB]
        AS-->>AUTH: {accessToken, refreshToken, user}
        AUTH-->>UI: 200 payload
    end

    Note over UI: 15min later, access token expires

    UI->>AUTH: POST /api/auth/refresh {refreshToken}
    AUTH->>AS: refresh(token)
    AS->>RTS: validate(token)
    AS->>RTS: revoke(token)
    AS->>JWT: issueAccess(... fresh tokenVersion)
    AS->>RTS: issue(userId)
    AS-->>UI: {new accessToken, new refreshToken}
```

---

## 4. Request-time permission check

```mermaid
sequenceDiagram
    autonumber
    participant UI as Mobile app
    participant JF as JwtAuthFilter
    participant TVC as TokenVersionCache
    participant USERS as AppUserRepo
    participant CTRL as Controller method
    participant PERM as @perm.has(...)

    UI->>JF: GET /api/clients  (Bearer <jwt>)
    JF->>JF: parse JWT (sig + exp)
    JF->>TVC: current(userId)
    TVC->>USERS: findById (cache TTL 30s)
    USERS-->>TVC: tokenVersion
    TVC-->>JF: 7
    alt tv mismatch (user revoked)
        JF->>JF: clear context
        CTRL-->>UI: 401 Unauthorized
    else match
        JF->>JF: populate ROLE_* + PERM_* authorities
        CTRL->>PERM: @perm.has('CLIENT_VIEW')
        PERM-->>CTRL: true
        CTRL->>CTRL: scope.filterScope(scope, clientId?, projectId?)
        CTRL-->>UI: 200 payload
    end
```

---

## 5. Multi-level escalation with quiet hours

```mermaid
sequenceDiagram
    autonumber
    participant TICK as @Scheduled 60s
    participant ESC as EscalationScheduler
    participant EVENTS as AlertEventRepo
    participant MEM as EscalationMemberRepo
    participant DEL as AlertDeliveryRepo
    participant GRP as UserGroupMemberRepo
    participant FCM as FcmService
    participant DEV as FcmDeviceRepo

    TICK->>ESC: run()
    ESC->>EVENTS: findByStatus(OPEN)
    loop each OPEN alert
        ESC->>MEM: findByGroupIdOrderByLevelAsc(ruleGroupId)
        ESC->>DEL: findByAlertEventId → max(escalation_level)
        alt next level's delay elapsed
            ESC->>ESC: check inQuietHours(member) in member TZ
            opt quiet hours active
                Note over ESC: skip this member<br/>level still advances
            end
            alt member has user_id
                ESC->>DEV: findByUserIdAndActiveTrue
                ESC->>FCM: dispatchForUser(uid, title, body)
            else member has user_group_id
                ESC->>GRP: findByGroupId(groupId)
                loop each group member
                    ESC->>FCM: dispatchForUser(uid, title, body)
                end
            end
            ESC->>DEL: record delivery (channel=FCM, escalation_level=L)
        else not yet due
            Note over ESC: skip, try again next tick
        end
    end
```

---

## 6. Agent self-registration (first boot of a host)

```mermaid
sequenceDiagram
    autonumber
    participant AGENT as monitoring-agent
    participant MONDB as bt_server table
    participant OPS as Operator

    OPS->>MONDB: (one-time) INSERT bt_server with agent_id,<br/>project_id, server_role, module_type
    OPS->>AGENT: rotate-agent-key.sh → ADMIN_AGENT_KEY in env
    AGENT->>AGENT: start
    AGENT->>MONDB: UPDATE bt_server SET hostname, environment,<br/>last_heartbeat=NOW(), status='UP',<br/>server_role = COALESCE(server_role, agent.props.role)<br/>WHERE agent_id = ?
    alt row not found
        AGENT->>AGENT: log WARN "not pre-provisioned"
        Note over AGENT: continues running; probes still work,<br/>alerts carry serverRole from agent.yml
    else row updated
        Note over AGENT: ready. Heartbeats every config-refresh-seconds.
    end
```

---

## 7. Rotate per-agent key

```mermaid
sequenceDiagram
    autonumber
    participant OPS as operator (root)
    participant ADMIN as monitoring-admin
    participant DB as bt_server
    participant ENV as /etc/botree/monitoring-agent/<i>.env
    participant SYSD as systemd

    OPS->>OPS: rotate-agent-key.sh zydus 42
    OPS->>ADMIN: POST /api/servers/42/agent-secret<br/>Authorization: Bearer <admin JWT>
    ADMIN->>ADMIN: SecureRandom 32-byte → base64url
    ADMIN->>DB: UPDATE bt_server SET agent_secret_hash = bcrypt(plain)
    ADMIN-->>OPS: {agentId, agentKey: "<plain once>"}
    OPS->>ENV: cp .env .env.bak
    OPS->>ENV: sed s/ADMIN_AGENT_KEY=.*/ADMIN_AGENT_KEY=<plain>/
    OPS->>SYSD: systemctl restart monitoring-agent@zydus
    Note over SYSD: agent reconnects with new key;<br/>AgentKeyFilter accepts next request
```

---

## 8. Subscription fan-out (per-user notification routing)

```mermaid
sequenceDiagram
    autonumber
    participant AES as AlertEventService
    participant REPO as NotificationSubscriptionRepo
    participant FAN as NotificationFanOut
    participant FCM as FcmService

    AES->>FAN: send(persistedAlert) @Async
    FAN->>REPO: findMatching(clientId, projectId, serverId,<br/>serverRole, moduleType, category, alertType)
    Note over REPO: SQL filters where EACH<br/>non-NULL column matches;<br/>NULL = wildcard
    REPO-->>FAN: [Sub(VP all-CRITICAL), Sub(DBA DB_LOCK), ...]
    loop each match
        FAN->>FAN: inQuietHours(sub) in sub.TZ → skip if yes
        FAN->>FAN: aggregate channels per user
    end
    loop each user → channels
        alt channels include FCM
            FAN->>FCM: dispatchForUser(uid, title, body)
            Note over FCM: Teams/Email are NOT re-sent from admin<br/>— agent already sent them via rule.channels
        end
    end
```

---

## 9. Dashboard aggregation vs. drill-down

```mermaid
sequenceDiagram
    autonumber
    participant UI as Mobile
    participant CTRL as AlertEventController
    participant SCOPE as AccessScopeService
    participant REPO as AlertEventRepo

    Note over UI: App launch
    UI->>CTRL: GET /api/alerts/summary
    CTRL->>SCOPE: currentScope() → clientIds, projectIds
    CTRL->>REPO: findRecentForScope(clientIds, projectIds)
    REPO-->>CTRL: all accessible alerts
    CTRL-->>UI: {total, critical, warning, open, perClient, perProject}

    Note over UI: user picks Client A in dropdown
    UI->>CTRL: GET /api/alerts/summary?clientId=1
    CTRL->>SCOPE: filterScope(scope, clientId=1, null)
    SCOPE->>SCOPE: validate 1 in scope.clientIds
    SCOPE-->>CTRL: narrowed scope (clientIds=[1], projectIds=[all of client 1])
    CTRL->>REPO: findRecentForScope([1], [p1,p2,p3])
    CTRL-->>UI: counts for client A only

    Note over UI: user picks Project P1
    UI->>CTRL: GET /api/alerts/summary?clientId=1&projectId=5
    CTRL->>SCOPE: filterScope(scope, 1, 5)
    alt mismatch (P5 not in client 1)
        SCOPE-->>CTRL: empty scope
        CTRL-->>UI: {total:0, ...}
    else ok
        SCOPE-->>CTRL: clientIds=[1], projectIds=[5]
        CTRL->>REPO: findRecentForScope([1], [5])
        CTRL-->>UI: counts for project 5 only
    end
```

---

## 10. Webhook ingestion (3rd-party → platform)

```mermaid
sequenceDiagram
    autonumber
    participant EXT as Grafana / Alertmanager / custom
    participant WH as WebhookController
    participant AES as AlertEventService
    participant NAE as NotificationFanOut
    participant ESC as EscalationScheduler

    EXT->>WH: POST /api/webhooks/H001<br/>X-Signature: hmac(body, webhook.secret)
    WH->>WH: verify HMAC-SHA256
    alt bad signature
        WH-->>EXT: 401
    else ok
        WH->>AES: accept(AlertEvent)
        AES->>AES: dedup/correlate as usual
        AES->>NAE: send @Async
        Note over ESC: picks up on next tick
        WH-->>EXT: 200 {status: ACCEPTED}
    end
```

---

## 11. Retention sweep (nightly)

```mermaid
sequenceDiagram
    autonumber
    participant CRON as @Scheduled 03:15
    participant RET as RetentionScheduler
    participant DB as shared DB

    CRON->>RET: prune()
    par parallel sweeps
        RET->>DB: DELETE bt_metric_sample WHERE ts   < NOW() - metric-days
        RET->>DB: DELETE bt_usage_stat   WHERE window_end < NOW() - usage-days
        RET->>DB: DELETE bt_alert_event  WHERE created_at < NOW() - alert-days
        RET->>DB: DELETE bt_alert_delivery WHERE sent_at < NOW() - delivery-days
        RET->>DB: DELETE bt_audit_log    WHERE created_at < NOW() - audit-days
        RET->>DB: DELETE bt_refresh_token WHERE expires_at < NOW() - 7d
        RET->>DB: UPDATE bt_fcm_device SET active=0 WHERE last_seen < NOW() - 60d
    end
    RET->>RET: log counts per table
```

All windows are configurable in `application.yml` under `retention.*`.

---

## 12. Query override resolution

```mermaid
flowchart LR
    START([agent / admin start])
    START --> BASE[Load every *.xml in<br/>config/&lt;service&gt;/queries/]
    BASE --> HAVECODE{client-code set?}
    HAVECODE -- no --> DONE([done — base only])
    HAVECODE -- yes --> LOOKUP[Case-insensitive lookup<br/>overrides/&lt;code&gt;/]
    LOOKUP --> EXISTS{folder exists?}
    EXISTS -- no --> DONE
    EXISTS -- yes --> ALLXML[Load every *.xml inside]
    ALLXML --> REPLACE{query &lt;name&gt; in base?}
    REPLACE -- yes --> OVERRIDE[Replace base entry<br/>log 'override X from Y']
    REPLACE -- no --> ADD[Add as new entry]
    OVERRIDE --> DONE
    ADD --> DONE
```

---

## Index

| # | Flow |
|---|---|
| 1 | Agent bootstrap |
| 2 | Alert fire-path (end-to-end) |
| 3 | Login + refresh (JWT) |
| 4 | Request-time permission check |
| 5 | Multi-level escalation with quiet hours |
| 6 | Agent self-registration |
| 7 | Rotate per-agent key |
| 8 | Subscription fan-out |
| 9 | Dashboard aggregation vs. drill-down |
| 10 | Webhook ingestion |
| 11 | Retention sweep |
| 12 | Query override resolution |
