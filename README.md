<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/social-preview-1280x640.png" />
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/banner-light-1280x640.png" />
  <img alt="DroidPilot Banner" src="docs/assets/social-preview-1280x640.png" width="100%" />
</picture>

<br />

**Live visual feedback overlay & zero-dependency MCP server for Android and Huawei HarmonyOS.**

Give any AI agent (Antigravity, Claude, Cursor, Codex) eyes, fingers, and an unmistakable visual presence on your phone or tablet — complete with a rotating luminous edge glow, smoothly interpolated AI cursor, tap ripples, swipe trails, and a floating status pill.

<p>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-blue.svg?style=flat-square" alt="License: MIT" /></a>
  <img src="https://img.shields.io/badge/Android-API%2026%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android API 26+" />
  <img src="https://img.shields.io/badge/HarmonyOS-3.x%20%2F%204.x-CF0A2C?style=flat-square" alt="HarmonyOS 3.x / 4.x" />
  <img src="https://img.shields.io/badge/Kotlin-Pure%20SDK-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin Pure SDK" />
  <img src="https://img.shields.io/badge/Python-3.9%2B%20stdlib-3776AB?style=flat-square&logo=python&logoColor=white" alt="Python 3.9+ stdlib" />
  <img src="https://img.shields.io/badge/MCP-stdio%20JSON--RPC%202.0-111827?style=flat-square" alt="MCP Server" />
</p>

</div>

---

## Screenshots

> Captured live on a **Huawei MatePad (HarmonyOS 4.3, 2456×1600)**.

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/assets/overlay-gemini-tap.png" alt="DroidPilot Gemini theme tap ripple and AI cursor" />
      <br /><sub><b>Gemini Theme</b> — Rotating edge glow, AI cursor &amp; tap ripple</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/assets/overlay-aurora-swipe.png" alt="DroidPilot Aurora theme swipe trail" />
      <br /><sub><b>Aurora Theme</b> — Live swipe gesture trail &amp; floating status pill</sub>
    </td>
  </tr>
</table>

<p align="center">
  <img src="docs/assets/app-control-panel.png" alt="DroidPilot Android control panel" width="72%" />
  <br /><sub><b>Control Panel</b> — Pure Android SDK UI (&lt;1 MB APK, zero third-party UI dependencies)</sub>
</p>

---

## Architecture

```mermaid
flowchart LR
    A["AI Agent<br/>(agy / Claude / Cursor / Codex)"] -- "stdio JSON-RPC 2.0" --> B["droid_pilot_mcp.py<br/>(Python 3 stdlib)"]
    B -- "adb shell / exec-out<br/>(tap, swipe, uiautomator, screencap)" --> C["Android / HarmonyOS<br/>Device"]
    B -- "HTTP POST :8765<br/>(non-blocking, 0.35s timeout)" --> D["DroidPilot OverlayService<br/>(TYPE_APPLICATION_OVERLAY)"]
    D --> E["OverlayView Canvas<br/>(Glow · Cursor · Ripple · Pill)"]
```

## Highlights

- **Zero third-party dependencies** — Pure Kotlin Android SDK views/Canvas (`~822 KB` debug APK) and pure Python 3 stdlib MCP server.
- **Touch-passthrough safe on Android 12+ & HarmonyOS 4.3** — Caps overlay window opacity below `maximumObscuringOpacityForTouch` (`<= 0.78`) and automatically switches to `INVISIBLE` when idle so `InputDispatcher` never drops your touches.
- **3 built-in glow themes** — Switch live between `GEMINI`, `AURORA`, and `EMERALD` via app UI or HTTP API.
- **Dual deployment modes** — Run 100% on-device inside **Termux + `proot-distro` Ubuntu**, or from a **PC / Mac** over USB (`adb forward`).
- **Auto serial resolution** — Prefers `127.0.0.1:5555` over duplicate `emulator-5554` ADB entries automatically.

---

## Repository Structure

```text
droid-pilot/
├── android-app/                  # Kotlin Android overlay app (dev.droidpilot.overlay)
│   └── app/src/main/
│       ├── AndroidManifest.xml
│       └── java/dev/droidpilot/overlay/
│           ├── MainActivity.kt
│           ├── OverlayService.kt
│           └── OverlayView.kt
├── mcp-server/
│   ├── droid_pilot_mcp.py        # Zero-dependency stdio MCP server (12 tools)
│   └── pyproject.toml
├── docs/
│   ├── DESIGN_BRIEF.md           # Visual & UI redesign brief for design agents
│   └── assets/                   # Live device screenshots
├── .github/workflows/release.yml # Auto-build & attach APK on v* tags
├── LICENSE                       # MIT
└── README.md
```

---

## Quickstart

### 1. Build & Install the Android Overlay App

```bash
cd android-app
./gradlew installDebug
```

Grant the **Draw over other apps** permission in the app UI or via ADB:

```bash
adb shell appops set dev.droidpilot.overlay SYSTEM_ALERT_WINDOW allow
```

*(Recommended on Android 12+ / OEMs)* Whitelist battery optimization so the service stays alive:

```bash
adb shell dumpsys deviceidle whitelist +dev.droidpilot.overlay
```

Open **DroidPilot**, tap **Start Overlay Service**, and hit **✨ Test Glow & Cursor Demo**.

Verify the HTTP server:

```bash
curl http://127.0.0.1:8765/health
# {"ok":true,"app":"DroidPilot","version":"0.1.0","width":2456,"height":1600,"theme":"GEMINI"}
```

### 2. Connect the MCP Server

#### Option A: PC / Mac Host Mode (USB)

Forward the overlay port from your device:

```bash
adb forward tcp:8765 tcp:8765
```

Register `droid-pilot` in your MCP client config (Antigravity, Claude, Cursor, Codex):

```json
{
  "mcpServers": {
    "droid-pilot": {
      "command": "python3",
      "args": ["/path/to/droid-pilot/mcp-server/droid_pilot_mcp.py"]
    }
  }
}
```

#### Option B: On-Device Mode (Termux + `proot-distro` Ubuntu)

Push the server script from your computer:

```bash
adb push mcp-server/droid_pilot_mcp.py /sdcard/Download/
```

Inside Termux Ubuntu (`proot-distro login ubuntu`):

```bash
cp /sdcard/Download/droid_pilot_mcp.py /root/droid_pilot_mcp.py
chmod +x /root/droid_pilot_mcp.py
agy mcp add droid-pilot python3 /root/droid_pilot_mcp.py
```

---

## MCP Tools (12)

| Tool | Description |
| :--- | :--- |
| `screen_info` | Get physical screen resolution and current foreground app/window |
| `get_ui_tree` | Dump UI hierarchy elements with tap center `[x,y]`, `text`, `desc`, and `id` |
| `tap` | Tap `(x, y)` with smooth animated AI cursor & expanding ripple |
| `swipe` | Swipe `(x1, y1) → (x2, y2)` with fading cursor trail |
| `type_text` | Type text into the currently focused field (optional `press_enter`) |
| `press_key` | Press `home`, `back`, `recents`, `enter`, `backspace`, volume, power, or raw keycode |
| `list_apps` | List installed packages with optional case-insensitive keyword filter |
| `launch_app` | Launch an app by package name |
| `open_url` | Open a URL or deep link on the device |
| `take_screenshot` | Capture PNG screenshot via `screencap -p` (default `/tmp/droidpilot_screen.png`) |
| `adb_shell` | Execute a raw `adb shell` command |
| `overlay_hide` | Smoothly fade out the edge glow, cursor, and status pill |

### Environment Variables

| Variable | Default | Description |
| :--- | :--- | :--- |
| `DROID_PILOT_SERIAL` | *(auto)* | Override target ADB device serial (prefers `127.0.0.1:5555` if present) |
| `DROID_PILOT_OVERLAY_URL` | `http://127.0.0.1:8765` | Base URL of the DroidPilot HTTP overlay server |
| `DROID_PILOT_OVERLAY` | `1` | Set to `0` to disable overlay HTTP requests |

---

## Local HTTP Overlay API

- **Default bind:** `http://127.0.0.1:8765` (toggle *"Allow LAN"* in-app to bind `0.0.0.0:8765`; requires service restart)
- **Request formats:** Supports both `GET` query params and `POST` JSON bodies

| Endpoint | Methods | Parameters / JSON Payload | Behavior |
| :--- | :--- | :--- | :--- |
| `/health` | `GET` | *(none)* | Returns `ok`, `app`, `version`, `width`, `height`, and active `theme` |
| `/glow` *(alias `/status`)* | `GET`, `POST` | `active` (bool), `label` / `text` (string), `timeout_ms` (int), `theme` (`GEMINI` \| `AURORA` \| `EMERALD`) | Fades in rotating border glow & status pill, optionally switches theme, resets auto-hide timer (default `5000ms`) |
| `/tap` | `GET`, `POST` | `x` (float), `y` (float), `label` (string) | Animates cursor to `(x, y)` over 160ms, spawns expanding ripple, keeps glow active |
| `/swipe` | `GET`, `POST` | `x1`, `y1`, `x2`, `y2` (float), `duration_ms` (int), `label` (string) | Spawns ripple at start point, glides cursor with fading gradient trail (`120..2000ms`) |
| `/hide` | `GET`, `POST` | *(none)* | Cancels auto-hide timer and fades out glow, cursor, and status pill |

---

## Compatibility & OEM Quirks

**Supported:** Android 8.0+ (API 26+) phones/tablets and Huawei HarmonyOS 3.x / 4.x (AOSP-based).
**Not supported:** HarmonyOS NEXT / 5+ (non-AOSP). Android Go blocks `SYSTEM_ALERT_WINDOW` (ADB MCP control still works without overlay).

| OEM / OS | Setup Notes |
| :--- | :--- |
| **Samsung / Pixel / Motorola** | Works out of the box with Wireless Debugging. |
| **Huawei (HarmonyOS 3–4)** | Enable *"Allow ADB debugging in charge only mode"* + one-time `adb tcpip 5555` via PC. In *Settings → Battery → App launch*, switch **DroidPilot** & **Termux** to **Manage manually** with all 3 toggles **ON**. |
| **Xiaomi (MIUI / HyperOS)** | Enable *"USB debugging (Security settings)"* so `input tap` is permitted. |
| **Oppo / Realme / OnePlus (ColorOS)** | Enable *"Disable permission monitoring"* in Developer Options. |

---

## Roadmap

- [ ] Custom adaptive launcher icon & polished Control Panel UI (see [docs/DESIGN_BRIEF.md](docs/DESIGN_BRIEF.md))
- [ ] PyPI package (`uvx droid-pilot-mcp`)
- [ ] Optional headless auto-start trigger for Termux launcher scripts (`goagy`)
- [ ] Cable-free `AccessibilityService` companion backend
- [ ] Full Unicode / emoji text input support
- [ ] Custom hex glow colors configurable via UI & `/glow`

## License

[MIT](LICENSE) © 2026 [Dery Sudrajat](https://github.com/derysudrajat)
