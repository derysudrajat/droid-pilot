# DroidPilot — Design Brief & Visual System Spec

> **Handoff document for a Design Agent / UI Designer.**
> Contains brand direction, exact deliverables, target dimensions, existing color/motion tokens, and strict Android implementation constraints so every asset ships cleanly into `dev.droidpilot.overlay` and GitHub.

---

## 1. Project Overview

- **Product:** **DroidPilot** (`droid-pilot`)
- **Tagline:** *Live visual feedback overlay & zero-dependency MCP server for Android and HarmonyOS.*
- **What it does:** When an AI agent (Antigravity, Claude, Cursor, Codex) taps, swipes, or inspects an Android/HarmonyOS device, DroidPilot renders a subtle, futuristic ambient glow around the screen bezel, a smoothly gliding AI cursor, expanding tap ripples, a swipe trail, and a floating glassmorphic status pill — all without blocking touch input.
- **Target Audience:** AI agent builders, Android/HarmonyOS power users, Termux enthusiasts, and open-source developers.
- **Repository:** `github.com/derysudrajat/droid-pilot`

---

## 2. Aesthetic Direction

- **Mood:** Sleek, dark, developer-first HUD — calm when idle, unmistakably alive when the AI agent takes control.
- **References:** Apple Intelligence screen-edge bloom, Gemini Live luminous border, Linear / Raycast crisp dark control surfaces.
- **Keywords:** Luminous · Translucent · Featherweight · Precision · Spatial · Minimalist.
- **Avoid:** Cluttered dashboards, neon-gaming harshness, heavy drop shadows, noisy gradients behind body text, cartoonish mascots.

---

## 3. Deliverables Required

### Deliverable 1 — Adaptive App Icon (`ic_launcher`)
Replaces the current default Android puzzle-piece placeholder.

- **Concept:** Minimal geometric symbol combining a **spark/AI cursor (`✦` or sleek arrow tip)** with a **subtle glowing screen-frame/rounded border** hinting at "AI piloting a screen".
- **Files needed:**
  1. `ic_launcher_master.png` — `1024×1024` rounded preview / store master (transparent & dark variants).
  2. `ic_launcher_foreground.xml` — Android `VectorDrawable` (`108×108dp` viewport, core glyph inside safe `66×66dp` circle).
  3. `ic_launcher_background.xml` — Android `VectorDrawable` (`108×108dp`, deep dark radial/linear gradient matching `#0D1017` → `#161B29`).
  4. `ic_launcher_monochrome.xml` — Single-color Android 13+ themed icon silhouette.
  5. PNG exports at `48`, `72`, `96`, `144`, `192` px (`mdpi`–`xxxhdpi`) optional if vector is delivered.

### Deliverable 2 — GitHub Social Preview & README Hero Banner
- **Size:** `1280×640` px (2:1 aspect ratio, safe margin `80px` on all sides).
- **Format:** High-res PNG + editable SVG.
- **Content:**
  - Deep obsidian canvas (`#090C12`) with subtle luminous ambient edge glow.
  - DroidPilot glyph + crisp wordmark (`DroidPilot`).
  - Short subtitle: *"AI Agent Controller & Live Visual Overlay for Android / HarmonyOS"*.
  - Optional stylized tablet silhouette showing the glowing border, cursor, ripple, and `"✦ DroidPilot · Tapping target..."` pill.

### Deliverable 3 — Control Panel UI (`MainActivity`) Redesign
Current UI is a functional, plain vertical list built programmatically in Kotlin. Upgrade it into a cohesive, refined dark control panel suitable for both **phones** (portrait) and **tablets** (landscape `2456×1600`, max-width centered container ~`560–640dp`).

- **Sections to design:**
  1. **Header:** App glyph + `DroidPilot` wordmark + version pill (`v0.1.0`).
  2. **Status Hero Card:** Live indicator dot (emerald when running, amber when stopped/needs permission), listening port (`127.0.0.1:8765` or `0.0.0.0:8765`), primary CTA (**Start / Stop Overlay Service**), and secondary action (**Test Demo**).
  3. **Permission Banner** *(shown only when `SYSTEM_ALERT_WINDOW` is missing)*: Clear warning accent + 1-tap **Grant Permission** button.
  4. **Theme Picker:** 3 tactile visual swatch cards instead of plain radio buttons — `Gemini`, `Aurora`, `Emerald` — showing each theme's miniature gradient ring and active state border.
  5. **Overlay Modules Card:** Grouped switches with crisp subtitles & dividers:
     - *Edge Glow* — Rotating luminous screen border
     - *Animated Cursor & Ripple* — Glide pointer, tap rings & swipe trails
     - *Floating Status Pill* — Top action label badge
     - *Allow LAN (`0.0.0.0`)* — Subtle security note ("Restart service to apply")
  6. **Connection / API Footer Card:** Copyable endpoint hint (`http://127.0.0.1:8765/health`) and USB command (`adb forward tcp:8765 tcp:8765`).

> **Critical Implementation Constraint:**
> `MainActivity` uses **pure Android SDK views (`View`, `LinearLayout`, `GradientDrawable`, `Canvas`, `StateListDrawable`) with zero third-party UI libraries** (no Jetpack Compose, no Material Components, no AppCompat) so the APK stays **under 1 MB**. Keep designs cleanly realizable with rounded rectangles, solid/gradient fills, 1dp strokes, custom `Canvas` icons/swatches, and system `sans-serif` / `sans-serif-medium` typography.

### Deliverable 4 — Overlay Visual System Refinement (`OverlayView`)
Refine the live HUD drawn via `android.graphics.Canvas`:

1. **Edge Glow Bloom:** Multi-pass rounded-rect stroke curve (stroke widths, opacity falloff, corner radius, rotation speed in °/s). Remember the window itself has **`alpha <= 0.78`** enforced for Android 12+ / HarmonyOS 4.3 touch passthrough — colors must remain vibrant and luminous at `0.78` max window alpha!
2. **AI Cursor Geometry:** Vector arrow coordinates (normalized to `dp`), tip hotspot at `(0, 0)`, fill/stroke weights, and dual-layer glowing halo radii.
3. **Tap Ripple:** Easing curve, start/end radius (`dp`), inner dot + outer ring opacity falloff, duration (`ms`).
4. **Swipe Trail:** Gradient stops (transparent tail → accent head), stroke width, rounded cap, post-swipe fade-out rate.
5. **Floating Status Pill:** Exact height (`dp`), horizontal padding, corner radius, background fill opacity, gradient border stroke (`dp`), icon/separator (`✦ DroidPilot · <label>`), top inset (respecting display cutouts / status bar), and max width truncation behavior.

---

## 4. Current Design Tokens (Baseline)

### Surface & Neutral Palette
| Token | Hex / ARGB | Usage |
| :--- | :--- | :--- |
| `bg.canvas` | `#0D1017` | MainActivity root background |
| `surface.pill` | `#D910131C` | Floating status pill fill (~85% alpha) |
| `text.primary` | `#FFFFFF` | Headings, controls, pill label |
| `text.secondary` | `#94A3B8` | Section labels, subtitles |
| `text.muted` | `#64748B` | API hints, footer metadata |
| `status.running` | `#34D399` | Service active indicator |
| `status.warning` | `#FBBF24` | Stopped / permission required |
| `action.primary` | `#4285F4` | Start/Stop button |
| `action.demo` | `#6D28D9` | Test Glow & Cursor Demo button |
| `action.neutral` | `#334155` | Permission grant button |

### Glow Theme Palettes
| Theme | Gradient Stops (Sweep / Linear) | Accent |
| :--- | :--- | :--- |
| **`GEMINI`** | `#4285F4`, `#9B72CB`, `#D96570`, `#00E5FF`, `#4285F4` | `#60A5FA` |
| **`AURORA`** | `#00F5D4`, `#00BBF9`, `#9B5DE5`, `#F15BB5`, `#00F5D4` | `#00F5D4` |
| **`EMERALD`** | `#00FF87`, `#00D4FF`, `#10B981`, `#34D399`, `#00FF87` | `#10B981` |

### Baseline Motion Timings
| Interaction | Duration / Speed | Interpolator / Curve |
| :--- | :--- | :--- |
| Edge glow rotation | `95° / s` | Linear continuous sweep |
| Glow fade-in / fade-out | `~5.5x dt` in / `~2.4x dt` out | Linear approach |
| Cursor glide (tap) | `160 ms` | `DecelerateInterpolator` |
| Cursor glide (swipe) | `120–2000 ms` (default `320 ms`) | `DecelerateInterpolator` |
| Tap ripple expand | `520 ms` | Ease-out quadratic (`1 - (1 - p)²`) |
| Auto-hide timeout | `5000 ms` default | Resets on every `/glow`, `/tap`, `/swipe` |

### Typography
- System Android fonts only (`sans-serif`, `sans-serif-medium`, `DEFAULT_BOLD`) — zero bundled `.ttf` files.
- Suggested scale: Wordmark `26–28sp` bold · Card title `15–16sp` medium · Body/toggle `14–15sp` · Pill `13sp` medium · Hint/mono API `12sp` (`monospace`).

---

## 5. Expected Output Format from Design Agent

Please deliver:
1. **Design Tokens** (`tokens.json` or Markdown table) with finalized hex/ARGB colors, radii, spacing (`dp`), stroke widths, and motion timings.
2. **Vector Assets** (`ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `ic_launcher_monochrome.xml` + source `.svg` files).
3. **Banner Export** (`social-preview-1280x640.png` + `.svg`).
4. **Annotated UI & Overlay Mockups** (phone portrait + tablet landscape for `MainActivity`, plus close-up specs for `OverlayView` cursor/pill/edge bloom) ready to translate directly into pure Kotlin SDK `View` / `Canvas` code.
