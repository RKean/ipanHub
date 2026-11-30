# Android Auto split screen / Coolwalk / Waze / video

## v1.4.2 title card

`MapWithContentTemplate` **must** include a Message, List, Pane, or Grid content template (`Builder.build()` validates this). That is the dark floating card in the top-left of the video pane. It cannot be omitted without switching to `NavigationTemplate`, which would risk evicting Waze. From 1.4.2 the card auto-hides after 4 seconds (zero-width placeholder, no title). Tap the video to show the title again. Action strips stay visible.

## Desired layout (Tiggo 7 PHEV)

- **Right:** Waze (or another navigation app) keeps the navigation / map card.
- **Left or full screen:** ipanHub shows **video**, scaled to whatever surface size the host gives.

## How v1.4.1 does this

Official [Draw maps](https://developer.android.com/training/cars/apps/library/draw-maps) guidance: **navigation, POI, and weather** apps can get a `Surface` via `MapWithContentTemplate` (permission `androidx.car.app.MAP_TEMPLATES`, no `NAVIGATION` category required for POI/weather).

ipanHub is declared as **POI**, not navigation. Video is drawn on that Surface. When the host resizes the pane (narrow left card vs full screen), `onSurfaceAvailable` / `onVisibleAreaChanged` rebind ExoPlayer with `VIDEO_SCALING_MODE_SCALE_TO_FIT`.

The stock **media now-playing widget** is still artwork + controls only. Open ipanHub from the app list, or press Play on the phone, to start the POI video session beside Waze.

## Options that were rejected or limited

| Option | Why |
|--------|-----|
| `NAVIGATION` category + `navigationStarted()` | Takes the map card and evicts Waze (seen on the DHU in v1.3.6–1.3.8). |
| `NAVIGATION` category *without* `navigationStarted()` | DHU may still treat the app as a navigation app and replace Waze. |
| Media card artwork-as-video | Not a real Surface; host throttles art updates. |
| Parked video apps (`appCategory=video` on AAOS) | Android Auto parked video is a separate, partner-limited path — not a sideload Coolwalk widget. |

## Debugging

Copy debug logs and filter `[car]`, `[surface]`, `[car-launch]`. A working video session shows `onSurfaceAvailable container=WxH` after Play, without `[nav] navigationStarted`.
