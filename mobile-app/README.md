# BoTree Alerta (Flutter)

**Right alert. Right person. Right time.**  
Ops / on-call companion for the `monitoring-admin` backend. Opens straight to the alert feed, receives alerts realtime (SSE + FCM with severity-aware sounds), supports the full alert lifecycle (ack / resolve / dismiss / assign / comment with emoji reactions / attachments), and includes a dashboard + per-project metrics view.

## Folder structure

```
lib/
├── main.dart                         bootstrap + app shell
├── core/
│   ├── api/
│   │   ├── api_client.dart           Dio + token-refresh interceptor
│   │   └── endpoints.dart            every admin path used
│   ├── auth/
│   │   ├── auth_service.dart         login / logout / session
│   │   └── token_storage.dart        Keychain / EncryptedSharedPreferences
│   ├── realtime/
│   │   └── sse_client.dart           /api/v1/stream/alerts SSE reader
│   ├── fcm/
│   │   └── fcm_service.dart          push + per-severity channels
│   ├── theme/
│   │   ├── app_theme.dart            Material-3 light/dark + brand variants
│   │   └── severity_colors.dart      maps CRITICAL/WARNING/INFO → colors + icons
│   ├── router/app_router.dart        go_router (shell + branches)
│   └── scope/scope_notifier.dart     client/project filter state
├── models/                           alert / comment / dashboard / entities
└── features/
    ├── auth/login_screen.dart
    ├── shell/home_shell.dart         bottom-nav + scope-switcher title
    ├── feed/
    │   ├── alerts_feed_screen.dart   cursor-paginated + SSE live updates
    │   └── alert_card.dart           Material-3 card with severity stripe
    ├── alert_detail/
    │   ├── alert_detail_screen.dart
    │   ├── actions_bottom_sheet.dart ack / resolve / dismiss / assign
    │   ├── comment_thread.dart       emoji keyboard + reactions
    │   └── attachments_section.dart  list + download + open
    ├── dashboard/dashboard_screen.dart  totals grid + donut + bars + timeline + MTTR/MTTA
    ├── metrics/project_metrics_screen.dart
    ├── manage/manage_screen.dart     tabbed Clients/Projects/Servers/Users/Escalations
    ├── scope_switcher/scope_switcher_sheet.dart
    └── settings/settings_screen.dart theme, snoozes, devices, sign-out
```

## Features at a glance

| Area | What works |
|---|---|
| Auth | JWT access + refresh (silent refresh via Dio interceptor), reuse-on-401, server URL editable per-install, bcrypt-safe secure storage |
| Alerts feed | Infinite scroll via `before=<cursor>`, pull-to-refresh, scope filter, shimmer skeleton, SSE live updates (new / updated / repeated) |
| Alert detail | Severity-colored header, denormalised client/project/server rows, maintenance chip, status chip, comments, reactions, attachments |
| Conversation | Chat bubbles newest-first, emoji picker + long-press reactions, "load older" pagination |
| Attachments | List, tap to download (temp dir), open with `OpenFilex` |
| Realtime | SSE connection with auto-reconnect + ping heartbeat; events: `alert.new / alert.updated / alert.assigned / alert.comment / alert.mention / alert.repeated` |
| Push | FCM notification + 3 Android channels (critical / warning / info) with distinct sounds; critical bypasses DND where permitted; iOS InterruptionLevel.critical |
| Dashboard | Totals grid, severity donut, module bars, 7-day timeline, MTTA/MTTR, top categories (fl_chart) |
| Metrics | Active / new users this month, usage counters, per-project scope |
| Manage | Tabbed read-only list for Clients / Projects / Servers / Users (edit flows stubbed — plug in as the UX grows) |
| Settings | Theme mode (system/light/dark) + 5 brand accents, snoozes, device list, sign-out (deactivates FCM device on the backend) |
| Scope switcher | Bottom-sheet client + project picker from AppBar title; "All clients" resets scope |

## App icon + branding

- **App name:** BoTree Alerta (`android:label` + `MaterialApp.title`).
- **Slogan:** *Right alert. Right person. Right time.* — shown on the login screen.
- **Logo on login:** pulled live from the Botree CDN
  (`https://csng.botreeunicharm.com/dashboard/assets/layout/images/botree_logo.png`)
  via `CachedNetworkImage`. Replace with a bundled asset for an offline-friendly
  first launch:
  ```bash
  curl -o assets/images/botree_logo.png \
    https://csng.botreeunicharm.com/dashboard/assets/layout/images/botree_logo.png
  ```
  then swap the `CachedNetworkImage` block in `lib/features/auth/login_screen.dart`
  with `Image.asset('assets/images/botree_logo.png', height: 56)`.

- **Launcher icon (home-screen app icon):** uses
  [`flutter_launcher_icons`](https://pub.dev/packages/flutter_launcher_icons).
  Drop a square source image at `assets/images/app_icon.png` (1024×1024,
  background included) and a transparent foreground at
  `assets/images/app_icon_foreground.png` (for Android adaptive icons), then:
  ```bash
  flutter pub get
  flutter pub run flutter_launcher_icons
  ```
  Config lives in `pubspec.yaml` under `flutter_launcher_icons:` — adaptive
  background is the brand indigo `#4C4FBF`.

## Build + run

```bash
cd mobile-app
flutter pub get

# Android
flutter run
flutter run -d chrome

# iOS (first time)
cd ios && pod install && cd ..
flutter run -d <device>
```

### First launch

The login screen's **Server URL** field is editable — paste your admin base URL (`http://10.0.2.2:8081` works for the Android emulator against `localhost:8081`; use `http://<lan-ip>:8081` for a physical device). The entered URL is persisted via secure storage, so subsequent launches skip straight to credentials.

### Firebase setup (push notifications)

1. Create a Firebase project.
2. Add Android app: package `com.botree.monitoring` (or whatever `flutter create` scaffolds); drop `google-services.json` into `android/app/`.
3. Add iOS app: bundle id as above; drop `GoogleService-Info.plist` into `ios/Runner/`.
4. Wire Firebase in `android/app/build.gradle` and `ios/Runner/AppDelegate.swift` per the FlutterFire docs.

Both files are gitignored on purpose — the repo's `.gitignore` already blocks them.

### Alert sound files

The FCM service registers three Android channels with distinct sounds. Drop these files into `android/app/src/main/res/raw/`:

| File | Used for |
|---|---|
| `critical.wav` or `.ogg` | Siren tone — on-call paging, bypasses DND |
| `warning.wav` | Standard alert tone |
| `info.wav` | Subtle chime |

On iOS, drop the same filenames into the app bundle (Xcode: drag into `Runner`, "Copy items if needed"). The FCM service name-matches `<channel>.wav`.

### Base URL per environment

`TokenStorage.setBaseUrl` lets you swap between dev / staging / prod without a rebuild — change it on the login screen. For CI / automated test runs, pre-write a value:

```dart
await TokenStorage.instance.setBaseUrl('https://admin.staging.example.com');
```

## State architecture

- **Riverpod** for all state. One `StateNotifier` per cross-cutting concern: `SessionNotifier`, `ThemeController`, `ScopeNotifier`.
- **Dio** as the HTTP client with a `QueuedInterceptorsWrapper` for attach-and-refresh token handling. Login + refresh themselves bypass the interceptor to avoid a loop.
- **go_router** with `StatefulShellRoute.indexedStack` → each bottom-nav tab keeps its own navigator stack.
- **Secure storage** for refresh tokens; `SharedPreferences` for theme settings.

## What's intentionally not built yet

- **Admin edit flows** (create client / assign user to project / add escalation member). The list tabs under `Manage` are read-only — stub the forms as you need them.
- **Snooze creation UI** (listing exists in `/snoozes` route stub). The backend endpoints work via Postman now.
- **Role-based screen visibility**: `Me.hasPerm('X')` is wired; use it to hide tiles / tabs for lesser-permissioned users (e.g. hide Manage tab for VIEWER role).
- **Deep link from FCM tap** → alert detail: the `onNotificationTap` stream is wired in `FcmService`; wire it to `GoRouter.push('/alert/$id')` wherever you handle app lifecycle.
- **Offline cache**: the feed is live-only. For true offline-first add an `isar` / `drift` cache keyed by `alertId`.
- **Localisation**: all strings are English; swap in `flutter_localizations` + ARB files when needed.

## Dependencies worth knowing

| Package | Why |
|---|---|
| `flutter_riverpod` | State + DI; replaces Provider's ecosystem |
| `go_router` | Declarative routing with shell + redirect support |
| `dio` | HTTP + QueuedInterceptors for parallel-safe token refresh |
| `flutter_secure_storage` | Keychain / EncryptedSharedPreferences |
| `shared_preferences` | Non-sensitive prefs (theme) |
| `firebase_messaging` + `firebase_core` | Push |
| `flutter_local_notifications` | Foreground notification rendering + per-severity channels |
| `fl_chart` | Dashboard charts |
| `emoji_picker_flutter` | Emoji keyboard for comments |
| `cached_network_image` | Client / project logos with disk cache |
| `shimmer` | Feed skeleton |
| `open_filex` + `path_provider` | Attachment preview |
| `permission_handler` | POST_NOTIFICATIONS on Android 13+ |

## Known limitations of this starter

- The alert detail screen currently refetches the feed and filters by id (`AlertsFeedScreen.load() → first().where(id==)`). Add a real `GET /api/v1/alerts/{id}` on the backend when you have time.
- `ActionsBottomSheet` uses `showSnackBar` for errors — real app should route through a central error banner that reads `message` from the admin's `ApiErrorResponse`.
- Dark-mode brand switching works but some surfaces (chart backgrounds) will need a pass once you pick final brand colors.
