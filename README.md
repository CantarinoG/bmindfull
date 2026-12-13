# bmindfull

Android app that blocks the phone behind an undismissable overlay when a
configurable trigger fires, until you write a reflection that an AI (Gemini,
your own key) judges legitimate.

## Layout

- `core/` — pure Kotlin (no Android): rules engine, Gemini client. Reusable for a future Linux desktop version.
- `app/` — Android app (Compose, minSdk 29, target Android 16).

## Build

Only Docker is required on the host:

```bash
./build.sh                 # debug APK -> app/build/outputs/apk/debug/
./build.sh test assembleDebug
```

## Xiaomi (MIUI/HyperOS) setup

Once installed: enable Autostart, set battery to "No restrictions", allow
"Display pop-up windows while running in background", and pin the app in recents.

## Workflow

Atomic commits, one branch + PR per change.
