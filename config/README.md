# `config/` — global configuration tree

Every service's externalised config lives here, so operators have ONE place to
edit. Each service has its own subfolder; a `queries/` folder inside holds the
XML queries loaded at startup, with per-company overrides as sibling folders.

```
config/
├── admin/
│   ├── application.yml                  # base Spring config (externalised from src/main/resources)
│   ├── application-local.yml            # per-dev overrides; local profile
│   ├── i18n/
│   │   ├── messages.properties          # default + locale bundles (reload w/o rebuild)
│   │   └── messages_hi.properties
│   └── queries/
│       ├── queries.xml                  # base — applies to every request
│       ├── <any-other>.xml              # also base; files are concatenated
│       └── overrides/
│           └── <company-code>/          # lower-case folder; match on admin.default-client-code
│               └── queries.xml          # replaces base entries of same <name>
└── agent/
    └── queries/
        ├── queries.xml                  # base — applies to every client
        └── overrides/
            └── <company-code>/          # match on agent.client-code
                ├── queries.xml
                └── extras.xml           # any number of XMLs, all loaded
```

## How Spring finds `config/admin/`

| Environment | Mechanism |
|---|---|
| IntelliJ (local) | `.run/Admin (local).run.xml` passes `-Dspring.config.location=file:$PROJECT_DIR$/config/admin/` and `APP_I18N_BASENAME=file:$PROJECT_DIR$/config/admin/i18n/messages`. |
| systemd (prod) | `deploy/env/monitoring-admin.env.sample` sets `JAVA_OPTS=... -Dspring.config.additional-location=file:/etc/botree/monitoring-admin/` and `APP_I18N_BASENAME=file:/etc/botree/monitoring-admin/i18n/messages`. Install script copies yml + i18n on first install. |

`spring.config.location` **replaces** the default search paths (strict —
local). `spring.config.additional-location` **adds** to them (prod, so the
jar's classpath still acts as fallback).

## Override rules (both services)

1. Load every `*.xml` directly in the base folder (ignore the `overrides/`
   subfolder). First pass, all parsed into one map.
2. If `<service>.client-code` is non-blank, look up
   `overrides/<company-code>/` (case-insensitive). Every `*.xml` in that
   folder is parsed; any `<query><name>...</name></query>` **replaces** the
   base entry of the same name. New names are additive.
3. Queries not mentioned in the override folder keep their base version.

## Loaders

| Service | Property | Default |
|---|---|---|
| admin | `admin.query.location` | `config/admin/queries` |
| agent | `agent.query.location` | `config/agent/queries` |

Admin uses it through `AdminQueryService` (JdbcTemplate helpers); agent uses
`com.botree.agent.query.QueryService`. Both delegate to the shared
`com.botree.common.query.XmlQueryLoader`.

## Why folder-per-company (not file-name-per-company)?

- Each company can have **many** override files inside its folder (grouped by
  topic — `queries.xml`, `reports.xml`, `alerts.xml` — all loaded together).
- Clean onboarding: `mkdir config/agent/queries/overrides/newclient` + drop
  files; no renames, no conflicts with other companies' overrides.
- Easier permissions / git ownership (one folder = one `CODEOWNERS` rule).

## Installed layout

The install scripts in `deploy/scripts/` copy this tree to:

```
/etc/botree/monitoring-admin/application.yml              <- from config/admin/application.yml
/etc/botree/monitoring-admin/application-prod.yml         <- from config/admin/application-prod.yml (if present)
/etc/botree/monitoring-admin/i18n/messages*.properties    <- from config/admin/i18n/
/opt/botree/monitoring-admin/config/queries/              <- from config/admin/queries/
/opt/botree/monitoring-agent/config/queries/              <- from config/agent/queries/
```

Including the `overrides/<company>/` subfolders — they are preserved verbatim.
Yml files under `/etc/botree/monitoring-admin/` are **not** clobbered by
`install-admin.sh` on upgrades so operator edits survive.
