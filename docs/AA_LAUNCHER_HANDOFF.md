# Android Auto launcher (sideload) — media visibility

## History (git)

| Version | `automotive_app_desc` | MediaBrowser root | Tiggo / DHU behavior |
|---------|----------------------|-------------------|----------------|
| v1.3.3–1.3.5 | template + navigation ± media | various | Icon visible or hidden; often opened as media browse or claimed the map. |
| v1.3.4 | no media | empty | Hidden on sideload. |
| v1.3.6 | template + navigation + media | browsable row | **Car:** Waze stays on the right, ipanHub on the left as media. **DHU:** often treated ipanHub as navigation and replaced Waze. |
| v1.3.7 | template + navigation only | denied for Gearhead | Icon opens NavigationTemplate (takes the map). |
| v1.3.8 | template + navigation + media | hand off to CarApp | Chery icon visible, but play/browse auto-started a nav session. |
| **v1.4.0** | **media only** | queue / placeholder, **no nav handoff** | Media app on the left; does not claim the navigation slot. |

## v1.4.0 approach

Declare **only `media`**. Do not declare `navigation` or `template`, and do not put `androidx.car.app.category.NAVIGATION` on `CarTubeCarAppService`. That keeps Waze (or any other nav app) on the Coolwalk **map card**, with ipanHub in the **left media pane** — the layout already seen in the Tiggo 7 PHEV.

Playback uses the media session (play / pause / skip, queue items). There is **no auto-handoff** to a NavigationTemplate session, because that evicts the navigation app (reproduced on the Desktop Head Unit).

Android Auto gives the map/video surface to the **single** active navigation app. While Waze owns that slot, ipanHub cannot also draw video on the map card.

Unknown sources still applies for sideloaded discovery.
