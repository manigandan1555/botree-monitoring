# Admin queries

Loaded by `com.botree.admin.query.AdminQueryService`. Reporting /
aggregation / CSV-export SQL that runs against the admin's `bt_*` tables.

- `queries.xml` — base, canonical reports.
- `overrides/<company-code>/*.xml` — rarely needed; use only if a company
  requires a different report shape. Resolved from `admin.default-client-code`.

See `../../README.md` for the full override story.

Agent probe queries DO NOT belong here — they live in `config/agent/queries/`.

## Seeded query names (base)

- `REPORT_OPEN_ALERTS_BY_CLIENT_24H`
- `REPORT_TOP_NOISY_CATEGORIES_7D`
- `REPORT_MTTR_BY_CLIENT_30D`
- `REPORT_ACTIVE_AGENTS_BY_CLIENT`

## Usage

```java
@RequiredArgsConstructor
class SomeService {
    private final AdminQueryService queries;

    List<Map<String, Object>> openByClient() {
        return queries.list("REPORT_OPEN_ALERTS_BY_CLIENT_24H");
    }
}
```
