# bmindfull

Android app that blocks the phone behind an undismissable overlay when a
configurable **rule** fires, until you write (or record) a **reflection** that an
AI (Gemini, your own key) judges legitimate.

## How it works

- **Rules** combine triggers with nested AND/OR, with a cooldown, a reflection
  prompt, a minimum length and a verification prompt for the judge, per rule.
- **Triggers** (plugins): every X minutes, outside an area, new or rarely used
  app, no internet, notification from chosen apps, low battery, phone moving a lot.
- The block screen says which trigger fired, lets you type or record the
  reflection, and keeps your essential apps reachable.
- Offline: the block lifts, the text is kept and judged when internet returns;
  if it is not legitimate the block comes back.
- Every reflection and verdict is kept in the History screen.

## Layout

- `core/` — pure Kotlin (no Android): rule engine, triggers' logic, Gemini client. Reusable for a future Linux desktop version.
- `app/` — Android app (Compose, minSdk 29, target Android 16): sources for the triggers, monitor service, overlay, storage, UI.

Adding a trigger: implement `TriggerPlugin` in `core` (with `paramSpecs` for its form),
give it its data source from the app, register it in `AppContainer`. The rule editor
builds its form automatically.

## Build

Only Docker is required on the host:

```bash
./build.sh                 # debug APK -> app/build/outputs/apk/debug/
./build.sh test assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Setup on the phone

The setup screen lists what is needed: Gemini key (in-app only), notifications,
display over other apps, microphone, usage access, notification shade guard
(accessibility), and per-trigger permissions (location "all the time", notification access).

Xiaomi (MIUI/HyperOS): enable Autostart, set battery to "No restrictions", allow
"Display pop-up windows while running in background", and pin the app in recents.

## Recovery

A block is restored after reboot. If you lock yourself out: `adb uninstall com.bmindfull.app`
(or boot into safe mode and uninstall).

## Workflow

Atomic commits, one branch + PR per change.
