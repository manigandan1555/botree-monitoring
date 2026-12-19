# monitoring-common

Shared Java library consumed by both `monitoring-agent` and `monitoring-admin`. Holds types and helpers that must stay identical across the two processes.

Built as a plain library JAR (no Spring Boot). Zero runtime side effects — pure classes.

---

## Folder structure

```
src/main/java/com/botree/common/
├── AlertCategories.java   constants — DB_SLOWNESS, DB_LOCK, JOB_FAILURE, PROC_ERROR, REPORT_ERROR, USAGE, WEBHOOK, ...
├── AlertType.java         enum — CRITICAL, WARNING, INFO
├── ModuleType.java        enum — SFA, DMS, RNA
└── query/
    ├── XmlQueryLoader.java   loads named SQL from <loc>/*.xml + overrides/<clientCode>/*.xml
    ├── QueriesDTO.java       JAXB <queries> root
    └── QueryDTO.java         JAXB <query name="..." sql="..."/>
```

---

## What's exported

| Type | Used by |
|---|---|
| `XmlQueryLoader.load(location, clientCode)` | `com.botree.agent.query.QueryService` and `com.botree.admin.query.AdminQueryService` — base files merged with per-client override files |
| `AlertCategories`, `AlertType`, `ModuleType` | agent monitors (emit `AlertEvent`) + admin entities + rule matching |
| `QueriesDTO` / `QueryDTO` | JAXB binding target for the XML format — kept here so both sides deserialize identically |

Query XML format:

```xml
<queries>
  <query name="SELECT_FAILED_DB_JOBS" sql="SELECT ... FROM ... WHERE status = 'FAILED'"/>
</queries>
```

---

## Dependency wiring

Both app modules include it via:

```gradle
implementation project(':monitoring-common')
```

(see `monitoring-agent/build.gradle` and `monitoring-admin/build.gradle`).

---

## Build

```bash
./gradlew :monitoring-common:build       # runs tests if any
./gradlew :monitoring-common:jar         # → build/libs/monitoring-common-<ver>.jar
```

No bootRun — it's a library.

---

## Cheat sheet

- **Adding a new alert category** → add the constant here first, then reference it from agent monitors and admin rule config. Keeps the catalog in one place.
- **Changing the query XML schema** → update `QueriesDTO` / `QueryDTO`, bump a migration doc, and regression-test both `QueryService` (agent) and `AdminQueryService` (admin).
- **Keep this module Spring-free.** Anything requiring `@Component`, `@Service`, or a `DataSource` belongs in the consuming module, not here.
