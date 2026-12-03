## 1.4.5 (2026-12-03)

- **Debug logs now include car diagnostics:** Copy debug logs prepends app/device/Android Auto versions, install source, AA connection state, Car API level, host package, last template requested, last template error, last surface size, and counters for car-service binds, sessions and media-browser connects. Car-side events are also persisted to a file so they survive process restarts.
- Root cause notes: Android Auto hides Car App Library (template) apps on real head units unless installed from a Google Play trusted source; "Unknown sources" only covers media/messaging/parked apps. The DHU does not enforce this.

# Changelog

## 1.4.4 (2026-11-30)

- **Car vs DHU:** on the Tiggo 7 PHEV, Android Auto opened the stock media now-playing card (title + artwork) instead of the POI video surface that works on the PC DHU. Two confirmed issues in our own logs/code: (1) `CarPendingIntent.send()` from Play does not start the car-app session — Gearhead logs `CarApp.NBR: Notification intent missing expected extra` because the host only injects the binder when the user taps a `CarAppExtender` notification; (2) a sideloaded APK without Play as the installer is often shown as media-only on a production head unit (DHU is more permissive). Host Car API level on the Chery was not readable this turn (phone adb offline).
- The playback notification now includes a `CarAppExtender` so **tapping it on the car** opens **ipanHub Video**. The media browse list has an **ipanHub Video** item, and a custom **Video** action, both of which try to open the same session.
- The template launcher label is **ipanHub Video** (the media app stays **ipanHub**). `minCarApiLevel` is 2; Car API 7+ still uses `MapWithContentTemplate`, API 5–6 uses `MapTemplate` (surface), older hosts get a message. Session logs `api`, host package, and installer.
- Reinstall with `adb install -r -g -i com.android.vending` so the template app is trusted, and keep **Unknown sources** on in Android Auto developer settings.


## 1.4.3 (2026-11-30)

- **Title card hidden by default.** v1.4.2 tried to auto-hide the top-left `MapWithContentTemplate` message after 4 seconds, but playback and loading events kept calling `revealChrome()` and cancelled the hide timer; when loading ended the timer was never started again, so the song title stayed on screen (confirmed in logcat on DHU, 15:46–15:49). The content template is now a no-title zero-width placeholder from the first frame. Only a playback error shows a message card. Prev/pause/next and map actions are unchanged.


## 1.4.2 (2026-11-30)

- **Hide the top-left title card** on the car video pane. `MapWithContentTemplate` requires a content template (Message, List, Pane, or Grid) and will not build without one, so the card cannot be removed entirely without switching back to a NavigationTemplate (which would risk evicting Waze). After 4 seconds the card is replaced with a zero-width placeholder (no title). Tap the video to show the title again briefly. Errors and loading stay visible. Prev/pause/next and the map action buttons are unchanged.


## 1.4.1 (2026-11-30)

- **Video without taking Waze's nav slot:** declare the car app as **POI** (`androidx.car.app.category.POI`) with `MAP_TEMPLATES` + `MapWithContentTemplate` (Car API 7) and a `SurfaceCallback`. Official Android for Cars docs allow POI/weather apps to draw on a host Surface without being a navigation app.
- Dual entry: keep **`media`** for launcher visibility and the Coolwalk left media card; add **`template`** (not `navigation`) so the POI session can show video beside Waze and full screen. Video uses `SCALE_TO_FIT` and rebinds when the surface size changes.
- On Play (phone or media session), open the POI session with `CarPendingIntent.getCarApp` — not a geo/`NAVIGATE` intent and not `navigationStarted()`.
- Hard limit: the stock media now-playing widget can only show album art, not a live video decoder. Live video needs the POI template Surface (small split pane or full screen).


## 1.4.0 (2026-11-30)

- **Media-only Coolwalk layout:** ipanHub no longer claims the navigation slot, so Waze stays on the right as the navigation app and ipanHub stays on the left as a normal media app (matches the Tiggo 7 PHEV). Removed `androidx.car.app.category.NAVIGATION`, the `NAVIGATE`/geo filters, and `navigation`/`template` from `automotive_app_desc`. Stopped auto `navigationStarted()` and `CarUiLauncher` handoff that replaced Waze on the Desktop Head Unit.
- Kept **`media`** in `automotive_app_desc` and the MediaBrowser root so the Chery/sideload launcher icon stays visible (the v1.3.8 fix). Queue tracks are listed as playable media items.
- Audio still plays in the car through the media session. Android Auto only gives a map/video surface to the active navigation app, so while Waze owns that slot the car shows ipanHub as a media app (album art and controls) rather than taking the map card.
- **Floating queue / mini-player is collapsed by default.** It opens only from the queue FAB and auto-hides after 5 seconds.
- New release signing key (one-time uninstall required to update from 1.3.x).


## 1.3.8 (2026-11-24)

- Chery sideload: restore `media` for launcher + `CarUiLauncher` handoff to NavigationTemplate.
- Auto-open car video UI on phone Play while AA connected; media browse/session triggers handoff.
- See `docs/AA_LAUNCHER_HANDOFF.md`.

## 1.3.7 (2026-11-24)

- AA launcher: drop `media` from `automotive_app_desc`; deny Gearhead MediaBrowser root so the icon opens **NavigationTemplate** / surface (not browse UI).
- Removed misleading media-root subtitle.

## 1.3.6 (2026-11-24)

- Restore **automotive_app_desc `media`** + MediaBrowser root (AA launcher for sideload).
- **minCarApiLevel** 6 (Car App Library 1.7).
- Search suggestions + queue mini-panel **auto-hide**; dismiss + FAB restore.

## 1.3.5 (2026-11-24)

- Fix **NavigationTemplate** crash: map action strip is **icon-only**; status text via `destinationTravelEstimate`.
- Remove **Canvas idle paint** on car `Surface` (fixed MediaCodec `already connected` / VP9 init failures).
- Fix **surface destroy** when host reports `surface=null`.
- Cap playback **recovery attempts** at 3; show **Retry** on car + phone.
- Reduce **navigationStarted/navigationEnded** churn on resume.

## 1.3.4

- Claim Coolwalk map slot via `NavigationManager`; drop media-browse AA entry.

## 1.3.3

- Split-screen surface rebind and visible-area callbacks.