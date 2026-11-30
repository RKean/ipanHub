# Android Auto split screen / Coolwalk / Waze

## Desired layout (Tiggo 7 PHEV)

Waze (or another navigation app) stays on the **right** as the navigation / map app. ipanHub stays on the **left** as a **normal media app**.

## What went wrong on the Desktop Head Unit

Through v1.3.8 ipanHub was also a Car App **navigation** app: `androidx.car.app.category.NAVIGATION`, `automotive_app_desc` `navigation` + `template`, `NavigationManager.navigationStarted()`, and (in v1.3.8) `CarUiLauncher` handoff from media browse / phone Play. On the Chery this often still left Waze in the map card and ipanHub as media. On the DHU, ipanHub took the navigation slot and replaced Waze.

## v1.4.0

ipanHub is **media-only**:

- `automotive_app_desc` declares only `media`
- no `androidx.car.app.category.NAVIGATION` or `NAVIGATE` / geo filters
- no automatic `navigationStarted()` or launcher handoff to a template session

The host can keep Waze as the active navigation app. ipanHub appears in the media pane with session controls.

**Video on the map card:** Android Auto allows **one** active navigation app. While Waze owns the map, ipanHub cannot also take that surface. Audio still plays in the car via the media session.

## Debugging

Phone menu → **Copy debug logs** → filter `[media]`, `[car]`, `[nav]`.

A successful media session does **not** need `[nav] navigationStarted`. That line meant ipanHub had claimed the map slot.
