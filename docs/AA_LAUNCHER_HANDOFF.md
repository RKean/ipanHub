# Android Auto launcher — media card + POI video surface

## v1.4.4 — opening video in the real car

The Chery head unit may show only the **media** now-playing card for the same package. That is expected if the APK was sideloaded without Play as the installer, or if Play on the media card does not start the car-app session (`CarPendingIntent.send()` lacks the host binder). 

To get video: enable **Android Auto → Developer settings → Unknown sources**, install with `-i com.android.vending`, then open **ipanHub Video** from the app list, or tap the ipanHub playback notification on the car. Do not stay on the media now-playing card — it cannot draw video.

## v1.4.1 approach

Two entries, by design:

| Entry | How | Role |
|-------|-----|------|
| **Media** (`automotive_app_desc` `media` + MediaBrowser) | Left Coolwalk card, launcher visibility (Chery sideload) | Audio, artwork, queue. **Cannot** draw live video. |
| **POI template** (`template` + `androidx.car.app.category.POI`) | `MapWithContentTemplate` + `SurfaceCallback` | Live video on the host Surface, any size (split or full screen). Does **not** declare `NAVIGATION`, so Waze can keep the map card. |

Play on the phone (while Android Auto is connected) or Play in the media session sends `CarPendingIntent.getCarApp` to start the POI session. We do **not** send a geo/`NAVIGATE` intent and we do **not** call `navigationStarted()`.

`minCarApiLevel` is **7** (required by `MapWithContentTemplate`).

## What will not work

- Painting video frames into the media now-playing artwork. Android Auto throttles metadata and that path is not a video surface.
- Two navigation apps sharing the map card. Android Auto allows one active navigation app.

## Sideload

Unknown sources (or “Add extra app”) must stay on for the template/POI session to start on many hosts.
