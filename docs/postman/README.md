# Postman collections

Two collections cover the full surface area of the platform. Both are variable-driven so you can run them top-to-bottom without hand-editing IDs between calls.

```
docs/postman/
├── monitoring-admin.postman_collection.json   # mobile + admin dashboard (~100 endpoints, folder-grouped)
├── monitoring-agent.postman_collection.json   # per-host ops (health + manual job triggers)
├── monitoring.postman_environment.json        # dev defaults
└── README.md                                  # this file
```

## Import

1. Open Postman → **Import** → drag in all three JSON files.
2. In the top-right environment selector, pick **Monitoring — Local Dev**.
3. Override `baseUrl` / `agentUrl` / `username` / `password` in the environment for your deployment.

## Zero-config flow (admin collection)

Run the requests in folder order — collection variables get populated automatically as you go, so later requests just work.

| # | Folder / request | What it does for you |
|---|---|---|
| 1 | `01 — Auth` → **Login** | Stores `accessToken`, `refreshToken`, `userId` into collection variables. Every other request inherits Bearer auth from the collection root. |
| 2 | `02 — Bootstrap` | Returns roles / permissions / client scope — the mobile app calls this first at startup. |
| 3 | `05 — Alerts: feed & read-state` → **Feed (first page)** | First alert in the response populates `alertId`, `clientId`, `projectId` automatically. The `nextCursor` is also saved, so **Feed (next page via cursor)** works without edits. |
| 4 | `08 — Comments & reactions` → **List comments** or **Post comment** | Stores `commentId` for the reaction / edit / delete calls underneath. |
| 5 | `09 — Attachments` → **List attachments** or **Upload attachment** | Stores `attachmentId` for download / delete. |
| 6 | `13 — Clients` → **List clients** | Stores `clientId` if you want to drive the admin CRUD flows. |
| 7 | `14 — Projects` → **List projects** | Stores `projectId`. |
| 8 | `15 — Servers` → **List servers** | Stores `serverId`. |

All list / create requests include a tiny test script (see any request's **Tests** tab) that extracts the id into a collection variable. Check **Console** in Postman to see what was captured.

## Collection variables reference

The admin collection ships with these variables — most auto-populate, a few you set once per environment:

| variable | source | notes |
|---|---|---|
| `baseUrl` | environment | e.g. `http://localhost:8081` |
| `username` / `password` | environment | login credentials |
| `fcmToken` | manual | paste the handset's FCM token when testing device-register / logout |
| `accessToken` / `refreshToken` | **Login** test script | Bearer header pulls from `accessToken` |
| `userId` | **Login** or **Create user** | current user id |
| `clientId` / `projectId` / `serverId` | first list request in each folder | used by cross-entity endpoints |
| `alertId` | **Feed (first page)** or any create | used by every `/alerts/{id}/*` endpoint |
| `commentId` | **List comments** or **Post comment** | |
| `attachmentId` | **List attachments** or **Upload attachment** | |
| `snoozeId` | **Snoozes — create** | |
| `windowId` | **Create window** | |
| `ruleId` / `channelId` / `subscriptionId` | Alert config flows | |
| `groupId` / `memberId` / `userGroupId` | Escalation / user-group flows | |
| `dlqId` | **DLQ list unresolved** | |
| `roleId` | create role | |

## Multipart notes

The **Upload attachment** request (folder `09 — Attachments`) uses `multipart/form-data`. In Postman:
1. Open the request → **Body** → `form-data`.
2. On the `file` row, select a file from disk via the file picker.
3. Send. The response body contains the new `attachmentId`, which is also stored into the collection variable via the test script.

For the agent-side one-shot `/api/internal/ingest/alert-with-attachment` — that's an internal endpoint; the agent process calls it directly from `AdminIngestClient.sendAlertWithAttachment`. Not exposed here because it requires the `X-Agent-Key` header and is not a user-facing API.

## Streaming (SSE)

Folder `10 — Realtime (SSE)` includes the stream request, but Postman tends to buffer the response rather than stream it. For a true test use curl:

```bash
curl -N \
  -H "Authorization: Bearer <access-token>" \
  -H "Accept: text/event-stream" \
  http://localhost:8081/api/v1/stream/alerts
```

You'll see one frame per server event. Names:

| event | fires when | payload |
|---|---|---|
| `ready` | on connect | `"ok"` |
| `ping` | every 30s | `""` |
| `alert.new` | new alert fan-out | `{alertId, clientId, projectId, title, alertType, status}` |
| `alert.updated` | ack / resolve / dismiss / undismiss / assign | `{alertId, status, ackedBy?, assignedTo?, dismissedBy?}` |
| `alert.assigned` | you were just assigned | `{alertId, title, alertType, assignedBy}` |
| `alert.comment` | new comment on an alert you can view | `{alertId, commentId, userId}` |
| `alert.mention` | someone used `@your-username` in a comment | `{alertId, commentId, by, byName}` |
| `alert.repeated` | existing OPEN alert got a repeat occurrence | `{alertId, occurrenceCount, lastOccurredAt}` |

## Agent collection

Simple ops tool — swap `agentUrl` to point at the host you want to poke.

| folder | endpoints |
|---|---|
| `01 — Health` | `GET /version`, `GET /heap` |
| `02 — Base per-module probes` | `/jobs/{sfa,dms,rna,db-health,ports}` |
| `03 — DMS segregated jobs` | failed-jobs, region-tertiary, region-secondary, processlist |
| `04 — RNA segregated jobs` | failed-jobs |
| `05 — Cross-module reconciliation` | pda-orders, order-compare, salesman-master, salesman-route-customers, salesman-route-customers-missing |

All agent endpoints respect the same module/datasource guards as the scheduled probes — triggering `POST /jobs/dms/processlist` on an SFA-only host just no-ops safely.

## Running with Newman (CI)

```bash
# Smoke test the admin collection against a live dev instance
newman run docs/postman/monitoring-admin.postman_collection.json \
       -e docs/postman/monitoring.postman_environment.json \
       --folder "01 — Auth" \
       --folder "02 — Bootstrap" \
       --folder "05 — Alerts: feed & read-state"
```

Add the folders you want to exercise. Start small — `01 — Auth` followed by any listing folder gives you a "can the mobile app log in and see alerts" smoke test in ~5 seconds.
